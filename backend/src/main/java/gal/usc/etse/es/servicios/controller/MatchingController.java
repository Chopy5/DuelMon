package gal.usc.etse.es.servicios.controller;

import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_INVITES;

import gal.usc.etse.es.servicios.model.dto.BattleInviteAcceptRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteResponse;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.service.MatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

// Invitaciones de combate. El que consulta el resultado de su invitación (ACCEPTED + battleId) hace
// polling
// sobre GET /{id}, igual que en los combates.
@RestController
@RequestMapping("/me/battle-invites")
@Tag(name = TAG_INVITES)
public class MatchingController {

  private final MatchingService matchingService;

  public MatchingController(MatchingService matchingService) {
    this.matchingService = matchingService;
  }

  @Operation(
      summary = "Enviar invitación de combate",
      description =
          "Reta a `trainerId` con un equipo propio (`teamId`), que el rival no ve hasta que empieza"
              + " el combate. La invitación vive en memoria y caduca a los 5 minutos (`expiresAt`)."
              + " El retador hace polling de `GET /me/battle-invites/{inviteId}` hasta ver"
              + " `status=accepted` y el `battleId`. Ojo: solo se comprueba que el **retador** no"
              + " esté en combate; si el retado lo está, la invitación se crea y falla al"
              + " aceptarla.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Invitación creada correctamente",
        headers =
            @Header(
                name = "Location",
                description =
                    "URI de la invitación (`/api/v1/me/battle-invites/{inviteId}`), para hacer"
                        + " polling",
                schema = @Schema(type = "string", format = "uri"))),
    @ApiResponse(
        responseCode = "400",
        description = "Te invitas a ti mismo (`bad-request`) o JSON ilegible"),
    @ApiResponse(
        responseCode = "404",
        description =
            "El rival no existe o está borrado, o el equipo no existe o no es tuyo (`not-found`)"),
    @ApiResponse(
        responseCode = "409",
        description =
            "Tienes un combate en curso o ya tienes 10 invitaciones enviadas pendientes"
                + " (`battle-conflict`); o ya hay una pendiente tuya a ese entrenador o él ya te ha"
                + " invitado: acepta la suya (`duplicate-resource`)")
  })
  @PostMapping(version = "1.0+")
  public ResponseEntity<BattleInviteResponse> send(
      Authentication authentication, @Valid @RequestBody BattleInviteRequest request) {
    UUID trainerId = UUID.fromString(authentication.getName());
    BattleInviteResponse created = matchingService.send(trainerId, request);
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{inviteId}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  // Pendientes recibidas (por defecto) o enviadas: ?direction=IN | ?direction=OUT
  @Operation(
      summary = "Listar invitaciones de combate",
      description =
          "Invitaciones **pendientes** recibidas (`in`, por defecto) o enviadas (`out`), de la más"
              + " nueva a la más vieja.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Invitaciones obtenidas correctamente"),
    @ApiResponse(
        responseCode = "400",
        description = "`direction` no es `in` ni `out` (`type-mismatch`)")
  })
  @GetMapping(version = "1.0+")
  public ResponseEntity<List<BattleInviteResponse>> list(
      Authentication authentication,
      @Parameter(
              description = "Bandeja a consultar (`in` recibidas, `out` enviadas)",
              example = "in")
          @RequestParam(defaultValue = "IN")
          InboxDirection direction) {
    UUID trainerId = UUID.fromString(authentication.getName());
    return ResponseEntity.ok(matchingService.list(trainerId, direction));
  }

  @Operation(
      summary = "Consultar una invitación de combate",
      description =
          "Estado de una invitación en **cualquier** estado (se conserva hasta 1 hora después de"
              + " caducar). El retador hace polling aquí hasta ver `status=accepted` y el"
              + " `battleId`.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Invitación encontrada"),
    @ApiResponse(responseCode = "400", description = "UUID de invitación inválido"),
    @ApiResponse(
        responseCode = "404",
        description = "No existe, ya se purgó o no participas en ella (`not-found`)")
  })
  @GetMapping(path = "/{inviteId}", version = "1.0+")
  public ResponseEntity<BattleInviteResponse> get(
      @Parameter(
              description = "UUID de la invitación",
              example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
          @PathVariable
          UUID inviteId,
      Authentication authentication) {
    UUID trainerId = UUID.fromString(authentication.getName());
    return ResponseEntity.ok(matchingService.get(trainerId, inviteId));
  }

  @Operation(
      summary = "Aceptar invitación de combate",
      description =
          "Solo el retado, con un equipo propio (`teamId`). Crea el combate (modo `user-teams`; el"
              + " retador es `p1`) y devuelve la invitación con `status=accepted` y el `battleId`."
              + " Devuelve 200 y no 201 porque no crea un recurso nuevo en esta ruta.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Invitación aceptada y combate creado (incluye `battleId`)"),
    @ApiResponse(
        responseCode = "404",
        description =
            "La invitación no existe o no eres el retado; o el equipo no existe o no es tuyo, y"
                + " entonces la invitación sigue pendiente (`not-found`)"),
    @ApiResponse(
        responseCode = "409",
        description =
            "La invitación ya no está pendiente (caducada, aceptada, rechazada o cancelada), alguno"
                + " de los dos ya está en un combate, o el equipo del retador ya no existe o no es"
                + " válido, y entonces la invitación se cancela (`battle-conflict`)")
  })
  @PostMapping(path = "/{inviteId}/accept", version = "1.0+")
  public ResponseEntity<BattleInviteResponse> accept(
      @Parameter(
              description = "UUID de la invitación",
              example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
          @PathVariable
          UUID inviteId,
      Authentication authentication,
      @Valid @RequestBody BattleInviteAcceptRequest request) {
    UUID trainerId = UUID.fromString(authentication.getName());
    return ResponseEntity.ok(matchingService.accept(trainerId, inviteId, request));
  }

  @Operation(
      summary = "Rechazar invitación de combate",
      description = "Solo el retado, y solo si sigue pendiente.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Invitación rechazada"),
    @ApiResponse(responseCode = "404", description = "No existe o no eres el retado (`not-found`)"),
    @ApiResponse(responseCode = "409", description = "Ya no está pendiente (`battle-conflict`)")
  })
  @PostMapping(path = "/{inviteId}/decline", version = "1.0+")
  public ResponseEntity<Void> decline(
      @Parameter(
              description = "UUID de la invitación",
              example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
          @PathVariable
          UUID inviteId,
      Authentication authentication) {
    UUID trainerId = UUID.fromString(authentication.getName());
    matchingService.decline(trainerId, inviteId);
    return ResponseEntity.noContent().build();
  }

  @Operation(
      summary = "Cancelar invitación de combate enviada",
      description = "Solo el retador, y solo si sigue pendiente.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Invitación cancelada"),
    @ApiResponse(
        responseCode = "404",
        description = "No existe o no eres el retador (`not-found`)"),
    @ApiResponse(responseCode = "409", description = "Ya no está pendiente (`battle-conflict`)")
  })
  @DeleteMapping(path = "/{inviteId}", version = "1.0+")
  public ResponseEntity<Void> cancel(
      @Parameter(
              description = "UUID de la invitación",
              example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
          @PathVariable
          UUID inviteId,
      Authentication authentication) {
    UUID trainerId = UUID.fromString(authentication.getName());
    matchingService.cancel(trainerId, inviteId);
    return ResponseEntity.noContent().build();
  }
}
