package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.BattleInviteAcceptRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteResponse;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.service.MatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

// Invitaciones de combate. El que consulta el resultado de su invitación (ACCEPTED + battleId) hace polling
// sobre GET /{id}, igual que en los combates.
@RestController
@RequestMapping("/me/battle-invites")
@Tag(name = "Emparejamiento")
@SecurityRequirement(name = "bearerAuth")
public class MatchingController {

    private final MatchingService matchingService;

    public MatchingController(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @Operation(
            summary = "Enviar invitación de combate",
            description = "Crea una invitación de combate hacia otro entrenador indicando el equipo propio elegido (no se revela al rival hasta que empiece el combate)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Invitación creada correctamente",
                    headers = @Header(name = "Location", description = "URI de la invitación para hacer polling", schema = @Schema(type = "string", format = "uri"))),
            @ApiResponse(responseCode = "400", description = "Invitación a uno mismo, límite de pendientes o JSON malformado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Entrenador rival o equipo no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Ya existe una invitación pendiente entre ambos o el retador ya está en combate",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en el cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(version = "1.0+")
    public ResponseEntity<BattleInviteResponse> send(Authentication authentication,
                                                     @Valid @RequestBody BattleInviteRequest request) {
        UUID trainerId = UUID.fromString(authentication.getName());
        BattleInviteResponse created = matchingService.send(trainerId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{inviteId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // Pendientes recibidas (por defecto) o enviadas: ?direction=IN | ?direction=OUT
    @Operation(
            summary = "Listar invitaciones de combate",
            description = "Lista las invitaciones pendientes recibidas (`IN`, por defecto) o enviadas (`OUT`)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invitaciones obtenidas correctamente"),
            @ApiResponse(responseCode = "400", description = "Parámetro `direction` inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<BattleInviteResponse>> list(Authentication authentication,
                                                           @Parameter(description = "Bandeja a consultar (`in` recibidas, `out` enviadas)", example = "in")
                                                           @RequestParam(defaultValue = "IN") InboxDirection direction) {
        UUID trainerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(matchingService.list(trainerId, direction));
    }

    @Operation(
            summary = "Consultar una invitación de combate",
            description = "Obtiene el estado actual de una invitación (usado mediante polling por el retador para obtener el `battleId` al ser aceptada)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invitación encontrada"),
            @ApiResponse(responseCode = "400", description = "UUID de invitación inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Invitación no encontrada o sin acceso",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/{inviteId}", version = "1.0+")
    public ResponseEntity<BattleInviteResponse> get(
            @Parameter(description = "UUID de la invitación", example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
            @PathVariable UUID inviteId,
            Authentication authentication) {
        UUID trainerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(matchingService.get(trainerId, inviteId));
    }

    @Operation(
            summary = "Aceptar invitación de combate",
            description = "Acepta una invitación recibida eligiendo un equipo propio y crea automáticamente la sesión de combate."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invitación aceptada y combate creado (incluye `battleId`)"),
            @ApiResponse(responseCode = "400", description = "UUID inválido o JSON malformado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Invitación o equipo no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "La invitación ya no está pendiente o alguno de los jugadores ya está en combate",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Equipo no válido para combatir",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/{inviteId}/accept", version = "1.0+")
    public ResponseEntity<BattleInviteResponse> accept(
            @Parameter(description = "UUID de la invitación", example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
            @PathVariable UUID inviteId,
            Authentication authentication,
            @Valid @RequestBody BattleInviteAcceptRequest request) {
        UUID trainerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(matchingService.accept(trainerId, inviteId, request));
    }

    @Operation(
            summary = "Rechazar invitación de combate",
            description = "Rechaza una invitación recibida que siga en estado pendiente."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Invitación rechazada"),
            @ApiResponse(responseCode = "400", description = "UUID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Invitación no encontrada",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "La invitación ya no está pendiente",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/{inviteId}/decline", version = "1.0+")
    public ResponseEntity<Void> decline(
            @Parameter(description = "UUID de la invitación", example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
            @PathVariable UUID inviteId,
            Authentication authentication) {
        UUID trainerId = UUID.fromString(authentication.getName());
        matchingService.decline(trainerId, inviteId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Cancelar invitación de combate enviada",
            description = "Cancela una invitación pendiente enviada por el entrenador autenticado."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Invitación cancelada"),
            @ApiResponse(responseCode = "400", description = "UUID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Invitación no encontrada",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "La invitación ya no puede cancelarse",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping(path = "/{inviteId}", version = "1.0+")
    public ResponseEntity<Void> cancel(
            @Parameter(description = "UUID de la invitación", example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
            @PathVariable UUID inviteId,
            Authentication authentication) {
        UUID trainerId = UUID.fromString(authentication.getName());
        matchingService.cancel(trainerId, inviteId);
        return ResponseEntity.noContent().build();
    }

}
