package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.BattleActionRequest;
import gal.usc.etse.es.servicios.model.dto.BattleEventsResponse;
import gal.usc.etse.es.servicios.model.dto.BattleView;
import gal.usc.etse.es.servicios.service.BattleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

// Transporte HTTP del combate (versión polling). Solo traduce HTTP <-> BattleService.
// Migrar a SSE = añadir otro controlador con SseEmitter; este puede quedarse como respaldo.
// El jugador es el usuario autenticado (el sujeto del JWT es el UUID del entrenador).
@RestController
@RequestMapping("/battles")
@Tag(name = "Combates")
@SecurityRequirement(name = "bearerAuth")
public class BattleController {

    private final BattleService battleService;

    public BattleController(BattleService battleService) {
        this.battleService = battleService;
    }

    @Operation(
            summary = "Obtener vista del combate",
            description = "Devuelve la foto completa del combate desde la perspectiva del jugador autenticado (datos completos propios y solo datos públicos del rival)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Vista del combate obtenida"),
            @ApiResponse(responseCode = "400", description = "UUID de combate inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Combate no encontrado o el jugador no participa en él",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/{battleId}", version = "1.0+")
    public ResponseEntity<BattleView> getBattle(
            @Parameter(description = "UUID del combate", example = "f1e2d3c4-b5a6-4789-9012-3456789abcde")
            @PathVariable UUID battleId,
            Authentication authentication) {
        return ResponseEntity.ok(battleService.getView(battleId, playerId(authentication)));
    }

    @Operation(
            summary = "Obtener eventos del combate (polling)",
            description = "Devuelve los eventos ocurridos con secuencia mayor que `after`, junto con la fase, turno actual y si se requiere acción."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Eventos obtenidos correctamente"),
            @ApiResponse(responseCode = "400", description = "UUID o parámetro `after` con formato inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Combate no encontrado o sin acceso",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Parámetro `after` negativo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/{battleId}/events", version = "1.0+")
    public ResponseEntity<BattleEventsResponse> getEvents(
            @Parameter(description = "UUID del combate", example = "f1e2d3c4-b5a6-4789-9012-3456789abcde")
            @PathVariable UUID battleId,
            Authentication authentication,
            @Parameter(description = "Última secuencia recibida (devuelve eventos con seq > after)", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int after) {
        return ResponseEntity.ok(BattleEventsResponse.from(
                battleService.poll(battleId, playerId(authentication), after)));
    }

    // 202: la acción se ha registrado; el resultado se ve por los eventos
    @Operation(
            summary = "Enviar acción de turno",
            description = "Registra un movimiento o cambio de Pokémon para el turno indicado. Devuelve 202 Accepted; la resolución se consulta por eventos."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Acción registrada correctamente"),
            @ApiResponse(responseCode = "400", description = "Acción inválida (movimiento sin PP, índice fuera de rango o JSON malformado)",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Combate no encontrado o sin acceso",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Turno incorrecto, acción ya enviada o fase de combate incompatible",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en el cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/{battleId}/actions", version = "1.0+")
    public ResponseEntity<Void> submitAction(
            @Parameter(description = "UUID del combate", example = "f1e2d3c4-b5a6-4789-9012-3456789abcde")
            @PathVariable UUID battleId,
            Authentication authentication,
            @Valid @RequestBody BattleActionRequest request) {
        battleService.submitAction(battleId, playerId(authentication), request.turn(), request.toAction());
        return ResponseEntity.accepted().build();
    }

    // 204: te has rendido
    @Operation(
            summary = "Rendirse en el combate",
            description = "Finaliza el combate otorgando la victoria al oponente."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Rendición procesada"),
            @ApiResponse(responseCode = "400", description = "UUID de combate inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Combate no encontrado o sin acceso",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "El combate ya ha finalizado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/{battleId}/forfeit", version = "1.0+")
    public ResponseEntity<Void> forfeit(
            @Parameter(description = "UUID del combate", example = "f1e2d3c4-b5a6-4789-9012-3456789abcde")
            @PathVariable UUID battleId,
            Authentication authentication) {
        battleService.forfeit(battleId, playerId(authentication));
        return ResponseEntity.noContent().build();
    }

    // Mi combate en curso: 200 con la vista completa, o 204 si no tengo ninguno
    @Operation(
            summary = "Obtener combate activo actual",
            description = "Devuelve la vista del combate en curso del entrenador autenticado, o 204 No Content si no tiene ninguno activo."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Combate activo encontrado"),
            @ApiResponse(responseCode = "204", description = "El entrenador no tiene ningún combate en curso"),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/active", version = "1.0+")
    public ResponseEntity<BattleView> getActiveBattle(Authentication authentication) {
        return battleService.getActiveView(playerId(authentication))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private static UUID playerId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
