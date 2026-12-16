package gal.usc.etse.es.servicios.controller;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;
import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_AUTH;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.ratelimit.RateLimited;
import gal.usc.etse.es.servicios.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/auth")
@Tag(name = TAG_AUTH)
@SecurityRequirements // Público: sin candado en la documentación (permitAll en SecurityConfig)
public class AuthController {

  private final AuthService authService;

  @Autowired
  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
  @Operation(
      summary = "Registrar un nuevo entrenador",
      description =
          "Crea una cuenta y devuelve su perfil privado. **No devuelve tokens**: después hay que"
              + " hacer login. Se le asigna el avatar por defecto. El nombre de usuario y el correo"
              + " no distinguen mayúsculas a la hora de comprobar duplicados.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Entrenador registrado correctamente",
        headers =
            @Header(
                name = "Location",
                description =
                    "URI del perfil público creado (`GET /api/v1/trainers/{id}`, que exige token)",
                schema = @Schema(type = "string", format = "uri"))),
    @ApiResponse(
        responseCode = "400",
        description =
            "JSON ilegible o contraseña de más de 72 bytes en UTF-8 (`bad-request`; límite de"
                + " BCrypt)"),
    @ApiResponse(
        responseCode = "409",
        description =
            "El nombre de usuario o el correo ya están registrados (`duplicate-resource`)")
  })
  @PostMapping(path = "/register", version = "1.0+")
  public ResponseEntity<MyTrainerResponse> register(@RequestBody @Valid RegisterRequest request) {
    MyTrainerResponse created = authService.register(request);

    URI location =
        ServletUriComponentsBuilder.fromCurrentContextPath()
            .path(
                V1
                    + "/trainers/{id}") // Cuando tocase pasar a V2 creariamos un nuevo metodo con
                                        // V2 (un poco feo pero bueno)
            .buildAndExpand(created.id())
            .toUri();

    return ResponseEntity.created(location)
        .body(created); // Devuelve 201 con location del nuevo creado
  }

  @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
  @Operation(
      summary = "Iniciar sesión",
      description =
          "`identifier` puede ser el correo o el nombre de usuario. Devuelve un access token JWT"
              + " (15 min) y un refresh token (7 días). Se permiten varias sesiones a la vez.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Autenticación correcta"),
    @ApiResponse(
        responseCode = "401",
        description =
            "Credenciales incorrectas (`invalid-credentials`). El error es genérico: no dice si la"
                + " cuenta existe")
  })
  @PostMapping(path = "/login", version = "1.0+")
  public ResponseEntity<TokenResponse> login(@RequestBody @Valid LoginRequest request) {
    return ResponseEntity.ok(authService.login(request));
  }

  @RateLimited(capacity = 30, duration = 1, unit = ChronoUnit.MINUTES)
  @Operation(
      summary = "Renovar tokens de sesión",
      description =
          "Intercambia un refresh token por un par nuevo. **Rotación**: el refresh token usado deja"
              + " de valer, hay que guardar siempre el nuevo.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Tokens renovados correctamente"),
    @ApiResponse(
        responseCode = "401",
        description =
            "Refresh token inválido, ya usado, revocado, caducado o de una cuenta borrada"
                + " (`invalid-credentials`)")
  })
  @PostMapping(path = "/refresh", version = "1.0+")
  public ResponseEntity<TokenResponse> refresh(@RequestBody @Valid RefreshRequest request) {
    return ResponseEntity.ok(authService.refresh(request.refreshToken()));
  }

  @RateLimited(capacity = 30, duration = 1, unit = ChronoUnit.MINUTES)
  @Operation(
      summary = "Cerrar sesión",
      description =
          "Borra el refresh token indicado (solo cierra esa sesión). Es idempotente: responde 204"
              + " aunque el token no exista. El access token sigue valiendo hasta que caduque.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Sesión cerrada (o el token ya no existía)")
  })
  @PostMapping(path = "/logout", version = "1.0+")
  public ResponseEntity<Void> logout(@RequestBody @Valid RefreshRequest request) {
    authService.logout(request.refreshToken());
    return ResponseEntity.noContent().build();
  }
}
