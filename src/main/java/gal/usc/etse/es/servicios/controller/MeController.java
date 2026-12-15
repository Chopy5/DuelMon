package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.config.RateLimited;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.service.TrainerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.ChronoUnit;
import java.util.UUID;

@RestController
@Tag(name = "Entrenadores")
@SecurityRequirement(name = "bearerAuth")
public class MeController {

    private final TrainerService trainerService;

    @Autowired
    public MeController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    // Ver datos propios completos
    @Operation(
            summary = "Obtener mi perfil privado",
            description = "Devuelve los datos completos del entrenador autenticado, incluyendo correo electrónico, monedas, estadísticas y avatar."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil obtenido correctamente"),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Entrenador no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/me", version = "1.0+")
    public ResponseEntity<MyTrainerResponse> getMyProfile(Authentication authentication) {

        // Coge el UUID de los datos de autenticación
        UUID currentId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(trainerService.getMyProfile(currentId));
    }

    // Modificar datos propios (PATCH)
    // No usamos json-patch, porque para cambiar email o contraseña hay que comprobar la contraseña antes
    // Además al cambiar cobtraseña hay que borrar los tokens, complicado si usamos json patch
    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Actualizar mi perfil",
            description = "Modifica parcialmente los datos del entrenador autenticado (nombre de usuario, correo, contraseña o avatar). Cambiar correo o contraseña requiere `currentPassword`."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil actualizado correctamente"),
            @ApiResponse(responseCode = "400", description = "JSON malformado o contraseña actual incorrecta",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Entrenador o avatar no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Nombre de usuario o correo ya en uso",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en los campos del cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PatchMapping(path = "/me", version = "1.0+")
    public ResponseEntity<MyTrainerResponse> updateMyProfile(
            Authentication authentication,
            @RequestBody @Valid UpdateTrainerRequest request) {

        // Coge el UUID de los datos de autenticación
        UUID currentId = UUID.fromString(authentication.getName());

        // Actualiza perfil
        return ResponseEntity.ok(trainerService.updateProfile(currentId, request));
    }

    // Baja de cuenta propia (anonimiza)
    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Dar de baja mi cuenta",
            description = "Anonimiza los datos personales de la cuenta propia, revoca tokens, elimina equipos y amistades y cancela las invitaciones pendientes. Requiere confirmar la contraseña."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Cuenta dada de baja correctamente"),
            @ApiResponse(responseCode = "400", description = "JSON malformado o contraseña incorrecta",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Entrenador no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Hay un combate activo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en el cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/me/delete", version = "1.0+")
    public ResponseEntity<Void> deleteMyAccount(
            Authentication authentication,
            @RequestBody @Valid DeleteAccountRequest request) {

        // Coge el UUID de los datos de autenticación
        UUID currentId = UUID.fromString(authentication.getName());

        // Borra la cuenta y devuelve 204
        trainerService.deleteTrainer(currentId, request);
        return ResponseEntity.noContent().build();
    }
}