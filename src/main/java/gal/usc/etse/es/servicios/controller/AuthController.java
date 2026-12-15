package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.config.RateLimited;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.temporal.ChronoUnit;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.API;
import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

@RestController
@RequestMapping("/auth")
@Tag(name = "Autenticación")
public class AuthController {

    private final AuthService authService;

    @Autowired
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Registrar un nuevo entrenador",
            description = "Crea una nueva cuenta de entrenador y devuelve su perfil privado junto con la cabecera `Location`. No emite tokens; tras registrarse debe hacerse login."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Entrenador registrado correctamente",
                    headers = @Header(name = "Location", description = "URI del perfil público del entrenador creado", schema = @Schema(type = "string", format = "uri"))),
            @ApiResponse(responseCode = "400", description = "JSON malformado o contraseña demasiado larga para BCrypt",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "El nombre de usuario o el correo ya están registrados",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en los campos del cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/register", version = "1.0+")
    public ResponseEntity<MyTrainerResponse> register(@RequestBody @Valid RegisterRequest request) {
        MyTrainerResponse created = authService.register(request);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(V1 + "/trainers/{id}")    // Cuando tocase pasar a V2 creariamos un nuevo metodo con V2 (un poco feo pero bueno)
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);  // Devuelve 201 con location del nuevo creado
    }

    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Iniciar sesión",
            description = "Autentica al entrenador mediante nombre de usuario o correo electrónico y contraseña, devolviendo un access token JWT y un refresh token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Autenticación correcta"),
            @ApiResponse(responseCode = "400", description = "Cuerpo JSON malformado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Credenciales incorrectas",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en los campos del cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/login", version = "1.0+")
    public ResponseEntity<TokenResponse> login(@RequestBody @Valid LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @RateLimited(capacity = 30, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Renovar tokens de sesión",
            description = "Intercambia un refresh token válido por un nuevo par de access token JWT y refresh token (rotación de refresh tokens)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tokens renovados correctamente"),
            @ApiResponse(responseCode = "400", description = "Cuerpo JSON malformado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Refresh token inválido, revocado o caducado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en los campos del cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/refresh", version = "1.0+")
    public ResponseEntity<TokenResponse> refresh(@RequestBody @Valid RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken()));
    }
    @RateLimited(capacity = 30, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Cerrar sesión",
            description = "Revoca el refresh token proporcionado para cerrar la sesión actual."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Sesión cerrada correctamente"),
            @ApiResponse(responseCode = "400", description = "Cuerpo JSON malformado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en los campos del cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/logout", version = "1.0+")
    public ResponseEntity<Void> logout(@RequestBody @Valid RefreshRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }
}