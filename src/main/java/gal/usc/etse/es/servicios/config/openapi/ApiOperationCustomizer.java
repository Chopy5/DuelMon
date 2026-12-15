package gal.usc.etse.es.servicios.config.openapi;

import gal.usc.etse.es.servicios.ratelimit.RateLimited;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.method.HandlerMethod;

import java.lang.annotation.Annotation;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/*
    * Añade a cada operación las respuestas de error comunes, para no repetirlas a mano en cada controlador
    * Se decide mirando el propio método del controlador:
    *   - 400 si recibe cuerpo o parámetros (JSON ilegible, tipo o enum inválido, regla de negocio simple)
    *   - 401 si no es público (no tiene @SecurityRequirements vacío)
    *   - 404 si tiene variables de ruta (no existe o no es tuyo)
    *   - 422 si valida el cuerpo (@Valid) o los parámetros (@Min, @Size...)
    *   - 429 y cabecera X-Rate-Limit-Remaining si lleva @RateLimited
    *   - 500 siempre
    * Si el controlador ya documenta ese código con una descripción propia, se respeta la suya
    * El contenido (application/problem+json) de todos los errores lo pone ApiDocumentCustomizer
 */
@Component
public class ApiOperationCustomizer implements OperationCustomizer {

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            responses = new ApiResponses();
            operation.setResponses(responses);
        }

        MethodParameter[] params = handlerMethod.getMethodParameters();
        boolean hasInput = Arrays.stream(params).anyMatch(p ->
                p.hasParameterAnnotation(RequestBody.class)
                        || p.hasParameterAnnotation(RequestParam.class)
                        || p.hasParameterAnnotation(PathVariable.class));
        boolean hasPathVariable = Arrays.stream(params).anyMatch(p -> p.hasParameterAnnotation(PathVariable.class));
        boolean validates = Arrays.stream(params).anyMatch(ApiOperationCustomizer::isValidated);

        if (hasInput) {
            addIfAbsent(responses, "400", "Petición mal formada: JSON ilegible (`malformed-body`), parámetro con tipo o valor de enum "
                    + "no válido (`type-mismatch`), parámetro obligatorio ausente (`http-error`) o regla de negocio simple "
                    + "incumplida (`bad-request`).");
        }
        if (!isPublic(handlerMethod)) {
            addIfAbsent(responses, "401", "Falta el access token, no es válido, ha caducado o la cuenta ya no existe (`unauthenticated`).");
        }
        if (hasPathVariable) {
            addIfAbsent(responses, "404", "No existe o no pertenece al usuario autenticado (`not-found`). Nunca se devuelve 403.");
        }
        if (validates) {
            addIfAbsent(responses, "422", "Validación fallida: del cuerpo (`request-body-validation-error`, detalle por campo en "
                    + "`invalidFields`) o de los parámetros de ruta/consulta (`query-validation-error`, detalle en `invalidParams`).");
        }

        RateLimited rateLimited = rateLimitOf(handlerMethod);
        if (rateLimited != null) {
            documentRateLimit(operation, responses, rateLimited);
        }

        addIfAbsent(responses, "500", "Error interno no controlado (`internal-server-error`).");

        // Los parámetros enum con valor por defecto (direction=IN) se documentan con el slug (in)
        if (operation.getParameters() != null) {
            operation.getParameters().forEach(ApiOperationCustomizer::slugDefault);
        }
        return operation;
    }

    // Público = el método o su controlador anulan la seguridad global con @SecurityRequirements vacío
    private static boolean isPublic(HandlerMethod handlerMethod) {
        SecurityRequirements onMethod = handlerMethod.getMethodAnnotation(SecurityRequirements.class);
        if (onMethod != null) {
            return onMethod.value().length == 0;
        }
        SecurityRequirements onClass = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), SecurityRequirements.class);
        return onClass != null && onClass.value().length == 0;
    }

    // Un parámetro se valida si lleva @Valid o alguna restricción de jakarta.validation (@Min, @Size, @NotBlank...)
    private static boolean isValidated(MethodParameter parameter) {
        for (Annotation annotation : parameter.getParameterAnnotations()) {
            if (annotation instanceof Valid
                    || annotation.annotationType().getPackageName().equals("jakarta.validation.constraints")) {
                return true;
            }
        }
        return false;
    }

    // Igual que RateLimitingInterceptor: primero el método, si no la clase
    private static RateLimited rateLimitOf(HandlerMethod handlerMethod) {
        RateLimited found = handlerMethod.getMethodAnnotation(RateLimited.class);
        return found != null ? found : handlerMethod.getBeanType().getAnnotation(RateLimited.class);
    }

    private static void documentRateLimit(Operation operation, ApiResponses responses, RateLimited limit) {
        String window = limit.duration() + " " + unitName(limit.unit(), limit.duration());
        String text = "Límite: " + limit.capacity() + " peticiones cada " + window + " por IP.";

        // Lo dejamos también en la descripción, que es lo que se ve sin desplegar nada
        String description = operation.getDescription();
        operation.setDescription(description == null || description.isBlank() ? text : description + "\n\n" + text);

        // En las respuestas correctas el servidor dice cuántas peticiones quedan
        responses.forEach((code, response) -> {
            if (code.startsWith("2")) {
                response.addHeaderObject("X-Rate-Limit-Remaining", new Header()
                        .description("Peticiones que quedan en la ventana actual")
                        .schema(new IntegerSchema()));
            }
        });

        ApiResponse tooMany = addIfAbsent(responses, "429", "Límite de peticiones superado (`rate-limit`). " + text);
        tooMany.addHeaderObject("Retry-After", new Header()
                .description("Segundos que hay que esperar antes de reintentar")
                .schema(new IntegerSchema()));
    }

    private static String unitName(ChronoUnit unit, long amount) {
        return switch (unit) {
            case SECONDS -> amount == 1 ? "segundo" : "segundos";
            case MINUTES -> amount == 1 ? "minuto" : "minutos";
            case HOURS -> amount == 1 ? "hora" : "horas";
            case DAYS -> amount == 1 ? "día" : "días";
            default -> unit.toString().toLowerCase(Locale.ROOT);
        };
    }

    // Si el valor por defecto de un parámetro enum está en mayúsculas (IN), lo pasamos a su slug (in)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void slugDefault(Parameter parameter) {
        Schema schema = parameter.getSchema();
        if (schema == null || schema.getEnum() == null || schema.getDefault() == null) {
            return;
        }
        String value = schema.getDefault().toString().toLowerCase(Locale.ROOT).replace('_', '-');
        List<?> allowed = schema.getEnum();
        if (allowed.contains(value)) {
            schema.setDefault(value);
        }
    }

    private static ApiResponse addIfAbsent(ApiResponses responses, String code, String description) {
        ApiResponse existing = responses.get(code);
        if (existing != null) {
            return existing;
        }
        ApiResponse created = new ApiResponse().description(description);
        responses.addApiResponse(code, created);
        return created;
    }
}
