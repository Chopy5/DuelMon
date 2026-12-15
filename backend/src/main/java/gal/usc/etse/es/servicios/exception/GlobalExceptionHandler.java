package gal.usc.etse.es.servicios.exception;

import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.slf4j.Logger;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {


    // Logs para errores internos
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Prefijo para todos los errores de la API
    private static final String TYPE_BASE = "urn:duelmon:error:";


    // Metodo para crear un problem detail con los datos completos
    private static ProblemDetail createProblem(HttpStatus status, String title, String type, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create(TYPE_BASE + type));
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }


    /*
        Clase manejadora de excepciones:
            -Spring crea inicialmente un diccionario de manejadores de excepciones en base al @RestControllerAdvice
            -Spring captuta las excepciones que salgan del controller, y las manda a su manejador asignado en el diccionario
     */


    // Para que todo ProblemDetail que genere Spring salga con nuestro type y con el timestamp
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
                                                          HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            // Spring puede dejar el type sin poner (null) o como "about:blank": en ambos casos ponemos el nuestro
            if (problem.getType() == null || URI.create("about:blank").equals(problem.getType())) {
                problem.setType(URI.create(TYPE_BASE + "http-error"));
            }
            problem.setProperty("timestamp", Instant.now());
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    // Manejador genérico -> para lo que no entre en ninguna clase específica
    // SPRING por defecto elige el manejador más específico, si hay otro más específico la excepción va a ese antes que a este
    // Se registra la traza completa en el servidor, y al cliente solo se le da un mensaje neutro
    // Si no capturamos nada nosotros, el error lo generaría el contenedor con otro formato
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneralException(Exception ex) {

        // Registramos el error y la traza completa para depuración en el servidor
        log.error("Excepción no controlada en el servidor: ", ex);
        return createProblem(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor",
                "internal-server-error", "Ha ocurrido un error inesperado en el servidor");
    }

    // ---PARÁMETROS EN LA URL---
    // Manejador para fallos en la conversión de tipos de los parámetros de la URL
    // Debe sacar un 400, fallos sintácticos
    // SOLO PARA API PUBLICA, PARA OCULTAR DETALLES
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {

        // Cogemos la excepción máx específica capturada
        Throwable cause = ex.getMostSpecificCause();

        // Comprobamos si es concretamente un enum, en cuyo caso cogemos el mensaje que traía
        String detail = (cause instanceof InvalidEnumValueException) ? cause.getMessage() : String.format("Formato no válido para el parámetro '%s'", ex.getName());

        return createProblem(HttpStatus.BAD_REQUEST, "Parámetro no válido", "type-mismatch", detail);
    }

    // Fallos de validacion en los parámetros tomados de la URL
    // Debe sacar un 422, es un fallo de validación, aunque sea del query
    // El por defecto de Spring saca 400, y no explicita lo suficiente
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        // Crea mapa con errores para cada parametro -> linked para que mantenga el orden
        Map<String, List<String>> errors = new LinkedHashMap<>();

        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            // Si el nombre del parámetro es null, ponemos "desconocido" para que no falle
            String paramName = result.getMethodParameter().getParameterName();
            String field = (paramName != null) ? paramName : "desconocido";

            for (MessageSourceResolvable error : result.getResolvableErrors()) {

                // Cgemos mensaje default, si no hay metemos uno genérico
                String message = error.getDefaultMessage() != null ? error.getDefaultMessage() : "valor no válido";

                if(errors.get(field) == null) {
                    errors.put(field, new ArrayList<>());
                }

                errors.get(field).add(message);
            }
        }

        ProblemDetail problem = createProblem(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "Parámetros de petición no válidos",
                "query-validation-error",
                "La validación de los parámetros de la URL ha fallado"
        );
        problem.setProperty("invalidParams", errors);

        return ResponseEntity.unprocessableContent().body(problem);
    }

    // ---CUERPO JSON---

    // Manejador para fallos de JSON del cuerpo malformado
    // Devuelve 400, JSON malformado
    // No rayarse son HttpMessageNotReadableException -> ya la hace bien Spring
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        Throwable cause = ex.getMostSpecificCause();

        // Comprobamos si es concretamente un enum, en cuyo caso cogemos el mensaje que traía
        String detail = (cause instanceof InvalidEnumValueException) ? cause.getMessage() : "El cuerpo de la petición no tiene un formato JSON válido o contiene datos ilegibles";


        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "Cuerpo de petición mal formado",
                "malformed-body",
                detail
        );

        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    // Manejador para excepciones de validación en el cuerpo -> si tienen restricciones como @Size...
    // Debe sacar un 422, fallos semánticos
    // El por defecto de Spring saca 400, y no explicita los campos concretos que fallan y por qué
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        // Crea una lista de errores, con los errores de cada campo
        Map<String,List<String>> errors = new LinkedHashMap<>();

        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {

            String field = fieldError.getField();
            // Cgemos mensaje default, si no hay metemos uno genérico
            String message = fieldError.getDefaultMessage() != null ? fieldError.getDefaultMessage() : "valor no válido";

            // Si no está el campo todavía en el Mapa, se crea su lista
            if(errors.get(field) == null) {
                errors.put(field, new ArrayList<>());
            }

            // se añade el error a la lista
            errors.get(field).add(message);
        }

        ProblemDetail problem = createProblem(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "Cuerpo de petición no válido",
                "request-body-validation-error",
                "Uno o más campos del cuerpo de la petición no cumplen las restricciones"
        );
        problem.setProperty("invalidFields", errors);

        return ResponseEntity.status(problem.getStatus()).body(problem);
    }


    // ---REGLAS DE NEGOCIO Y DOMINIO---

    // Manejador para excepciones de validación en las entidades JPA -> cuando una entrada es sintácticamente correcta para el controlador, pero viola una regla lógica del sistema
    // Devuelve 400
    // Son excepciones personalizadas, que Spring no maneja
    @ExceptionHandler(InvalidInputException.class)
    public ProblemDetail handleInvalidInput(InvalidInputException ex) {
        return createProblem(HttpStatus.BAD_REQUEST, "Petición incorrecta", "bad-request", ex.getMessage());
    }

    @ExceptionHandler(InvalidPokemonTeamException.class)
    public ProblemDetail handleInvalidPokemonTeam(InvalidPokemonTeamException ex) {
        ProblemDetail problem = createProblem(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "Equipo Pokémon no válido",
                "invalid-pokemon-team",
                ex.getMessage()
        );
        problem.setProperty("errors", ex.getErrors());
        return problem;
    }

    // Manejador para excepciones de recursos no encontrados
    // Devuelve 404
    // Spring por defecto no tiene manejador para nuestras excepciones personalizadas
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFound(ResourceNotFoundException ex) {
        return createProblem(HttpStatus.NOT_FOUND, "Recurso no encontrado", "not-found", ex.getMessage());
    }

    @ExceptionHandler(BattleConflictException.class)
    public ProblemDetail handleBattleConflict(BattleConflictException ex) {
        return createProblem(HttpStatus.CONFLICT, "Conflicto con el estado del combate",
                "battle-conflict", ex.getMessage());
    }

    // Metemos un manejador para las excepciones de conflicto
    // Pueden ser de tipo DuplicateResourceException (nuestra) o DataIntegrityViolationException (de Spring Data)
    @ExceptionHandler({DuplicateResourceException.class, DataIntegrityViolationException.class})
    public ProblemDetail conflict(RuntimeException ex) {

        // Si es nuestra excepción, usamos el mensaje que le pasamos al constructor, si es de Spring Data, ponemos un mensaje genérico
        String detail = ex instanceof DuplicateResourceException ? ex.getMessage() : "Ya existe un recurso con esos datos unicos";
        return createProblem(HttpStatus.CONFLICT, "Conflicto", "duplicate-resource", detail);
    }

    // Credenciales inválidas: 401
    @ExceptionHandler(InvalidCredentialsException.class)
    public ProblemDetail handleInvalidCredentials(InvalidCredentialsException ex) {
        return createProblem(HttpStatus.UNAUTHORIZED, "Credenciales no válidas", "invalid-credentials", ex.getMessage());
    }

    // Contraseña incorrecta
    @ExceptionHandler(WrongPasswordException.class)
    public ProblemDetail handleWrongPassword(WrongPasswordException ex) {
        return createProblem(HttpStatus.BAD_REQUEST, "Contraseña incorrecta", "wrong-password", ex.getMessage());
    }

    // Cogemos el 401 de spring y lo devolvemos con un problem detail
    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex) {
        return createProblem(HttpStatus.UNAUTHORIZED, "No autenticado", "unauthenticated",
                "Falta el token de acceso, no es válido o ha caducado");
    }

    // Fallos de concurrencia de hibernate
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleConcurrentUpdate(ObjectOptimisticLockingFailureException ex) {
        return createProblem(HttpStatus.CONFLICT, "Conflicto de concurrencia", "concurrent-update",
                "Otra petición ha modificado este recurso a la vez, inténtalo de nuevo");
    }

    // Límites de concurrencia -> 503
    @ExceptionHandler(InvocationRejectedException.class)
    public ResponseEntity<ProblemDetail> handleConcurrencyLimit(InvocationRejectedException ex) {
        ProblemDetail problem = createProblem(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Servidor ocupado",
                "too-busy",
                "Servidor ocupado, inténtalo de nuevo en unos segundos"
        );
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "2")
                .body(problem);
    }

    // Rate limit superado
    @ExceptionHandler(RateLimitExceededException.class)
    public ProblemDetail handleRateLimit(RateLimitExceededException ex) {
        return createProblem(HttpStatus.TOO_MANY_REQUESTS, "Demasiadas peticiones", "rate-limit", ex.getMessage());
    }

    // NO TENEMOS FORBIDDEN (403) -> no hay roles, solo usuarios normales, al menos por ahora


}
