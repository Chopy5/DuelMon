package gal.usc.etse.es.servicios.controller;

import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_PROFILE;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.ratelimit.RateLimited;
import gal.usc.etse.es.servicios.service.TrainerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = TAG_PROFILE)
public class MeController {

  private final TrainerService trainerService;

  @Autowired
  public MeController(TrainerService trainerService) {
    this.trainerService = trainerService;
  }

  // Ver datos propios completos
  @Operation(
      summary = "Obtener mi perfil privado",
      description =
          "Datos completos del entrenador autenticado: incluye correo y monedas (que no salen en el"
              + " perfil público). Las estadísticas van ordenadas por modo.")
  @ApiResponse(responseCode = "200", description = "Perfil obtenido correctamente")
  @GetMapping(path = "/me", version = "1.0+")
  public ResponseEntity<MyTrainerResponse> getMyProfile(Authentication authentication) {

    // Coge el UUID de los datos de autenticación
    UUID currentId = UUID.fromString(authentication.getName());
    return ResponseEntity.ok(trainerService.getMyProfile(currentId));
  }

  // Modificar datos propios (PATCH)
  // No usamos json-patch, porque para cambiar email o contraseña hay que comprobar la contraseña
  // antes
  // Además al cambiar cobtraseña hay que borrar los tokens, complicado si usamos json patch
  @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
  @Operation(
      summary = "Actualizar mi perfil",
      description =
          "Cambio parcial: solo se modifican los campos presentes (`null` o ausente = no tocar)."
              + " Cambiar `mail` o `newPassword` exige `currentPassword`. Cambiar la contraseña"
              + " cierra todas las sesiones (revoca los refresh tokens). No es JSON Patch.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Perfil actualizado correctamente"),
    @ApiResponse(
        responseCode = "400",
        description =
            "`currentPassword` ausente o incorrecta al cambiar correo o contraseña"
                + " (`wrong-password`), contraseña nueva de más de 72 bytes (`bad-request`) o JSON"
                + " ilegible"),
    @ApiResponse(responseCode = "404", description = "El avatar indicado no existe (`not-found`)"),
    @ApiResponse(
        responseCode = "409",
        description =
            "Nombre de usuario (sin distinguir mayúsculas) o correo ya en uso"
                + " (`duplicate-resource`)")
  })
  @PatchMapping(path = "/me", version = "1.0+")
  public ResponseEntity<MyTrainerResponse> updateMyProfile(
      Authentication authentication, @RequestBody @Valid UpdateTrainerRequest request) {

    // Coge el UUID de los datos de autenticación
    UUID currentId = UUID.fromString(authentication.getName());

    // Actualiza perfil
    return ResponseEntity.ok(trainerService.updateProfile(currentId, request));
  }

  // Baja de cuenta propia (anonimiza)
  @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
  @Operation(
      summary = "Dar de baja mi cuenta",
      description =
          "Requiere la contraseña. No borra la fila: **anonimiza** la cuenta (en lo público pasa a"
              + " llamarse \"Usuario eliminado\" y se conservan combates y estadísticas), borra"
              + " amistades, solicitudes y equipos, revoca los refresh tokens y cancela las"
              + " invitaciones pendientes. El nombre de usuario y el correo quedan libres. Es"
              + " `POST` y no `DELETE` porque lleva cuerpo.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Cuenta dada de baja correctamente"),
    @ApiResponse(
        responseCode = "400",
        description = "Contraseña incorrecta (`wrong-password`) o JSON ilegible"),
    @ApiResponse(
        responseCode = "409",
        description =
            "Tiene un combate en curso: debe terminarlo o rendirse antes (`battle-conflict`)")
  })
  @PostMapping(path = "/me/delete", version = "1.0+")
  public ResponseEntity<Void> deleteMyAccount(
      Authentication authentication, @RequestBody @Valid DeleteAccountRequest request) {

    // Coge el UUID de los datos de autenticación
    UUID currentId = UUID.fromString(authentication.getName());

    // Borra la cuenta y devuelve 204
    trainerService.deleteTrainer(currentId, request);
    return ResponseEntity.noContent().build();
  }
}
