package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.BattleActionRequest;
import gal.usc.etse.es.servicios.model.dto.BattleEventsResponse;
import gal.usc.etse.es.servicios.model.dto.BattleView;
import gal.usc.etse.es.servicios.service.BattleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_BATTLES;

// Transporte HTTP del combate (versión polling). Solo traduce HTTP <-> BattleService.
// Migrar a SSE = añadir otro controlador con SseEmitter; este puede quedarse como respaldo.
// El jugador es el usuario autenticado (el sujeto del JWT es el UUID del entrenador).
@RestController
@RequestMapping("/battles")
@Tag(name = TAG_BATTLES)
public class BattleController {

    private final BattleService battleService;

    public BattleController(BattleService battleService) {
        this.battleService = battleService;
    }

    @Operation(
            summary = "Obtener vista del combate",
            description = "Foto completa del combate **desde mi punto de vista**: mi equipo entero con PS exactos y PP; del rival solo lo público (Pokémon activo con PS en porcentaje). Un combate terminado se conserva 10 minutos."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Vista del combate obtenida"),
            @ApiResponse(responseCode = "404", description = "No existe, ya se purgó o no participas en él (`not-found`)")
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
            description = "Polling: devuelve solo los eventos con `seq > after`. El cliente guarda el `lastSeq` de la respuesta y lo manda como `after` en la siguiente consulta. Tras recargar la página, usar el `lastSeq` de `BattleView` para no releer el historial."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Eventos obtenidos correctamente"),
            @ApiResponse(responseCode = "404", description = "No existe, ya se purgó o no participas en él (`not-found`)"),
            @ApiResponse(responseCode = "422", description = "`after` negativo (`query-validation-error`)")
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
            description = "Registra un movimiento (`move`) o un cambio (`switch`) para el turno `turn`. Devuelve 202 sin cuerpo: el resultado llega por los eventos. Cuando los dos bandos han actuado se resuelve el turno. Si un Pokémon se debilita, solo su dueño manda un `switch` en la fase `waiting-switch`."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Acción registrada (sin cuerpo)"),
            @ApiResponse(responseCode = "400", description = "Acción ilegal (`bad-request`): movimiento inexistente o sin PP (si todos están a 0 se usa Struggle), cambio a un Pokémon inexistente, ya en combate o debilitado, o mover en fase de cambio; o JSON ilegible"),
            @ApiResponse(responseCode = "404", description = "No existe, ya se purgó o no participas en él (`not-found`)"),
            @ApiResponse(responseCode = "409", description = "El combate terminó, `turn` no es el actual, ahora no se espera acción tuya o ya enviaste la tuya (`battle-conflict`)")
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
            description = "Termina el combate y gana el rival (`battle-ended` con `reason=forfeit`)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Rendición procesada"),
            @ApiResponse(responseCode = "404", description = "No existe, ya se purgó o no participas en él (`not-found`)"),
            @ApiResponse(responseCode = "409", description = "El combate ya había terminado (`battle-conflict`)")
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
            description = "Mi combate en curso (como mucho hay uno), para recuperar la pantalla al recargar. Un combate ya terminado no sale aquí."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Combate en curso"),
            @ApiResponse(responseCode = "204", description = "No tienes ningún combate en curso (sin cuerpo)")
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
