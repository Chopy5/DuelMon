package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.BattleActionRequest;
import gal.usc.etse.es.servicios.model.dto.BattleEventsResponse;
import gal.usc.etse.es.servicios.model.dto.BattleView;
import gal.usc.etse.es.servicios.service.BattleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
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
public class BattleController {

    private final BattleService battleService;

    public BattleController(BattleService battleService) {
        this.battleService = battleService;
    }

    @GetMapping(path = "/{battleId}", version = "1.0+")
    public ResponseEntity<BattleView> getBattle(@PathVariable UUID battleId, Authentication authentication) {
        return ResponseEntity.ok(battleService.getView(battleId, playerId(authentication)));
    }

    @GetMapping(path = "/{battleId}/events", version = "1.0+")
    public ResponseEntity<BattleEventsResponse> getEvents(@PathVariable UUID battleId,
                                                          Authentication authentication,
                                                          @RequestParam(defaultValue = "0") @Min(0) int after) {
        return ResponseEntity.ok(BattleEventsResponse.from(
                battleService.poll(battleId, playerId(authentication), after)));
    }

    // 202: la acción se ha registrado; el resultado se ve por los eventos
    @PostMapping(path = "/{battleId}/actions", version = "1.0+")
    public ResponseEntity<Void> submitAction(@PathVariable UUID battleId,
                                             Authentication authentication,
                                             @Valid @RequestBody BattleActionRequest request) {
        battleService.submitAction(battleId, playerId(authentication), request.turn(), request.toAction());
        return ResponseEntity.accepted().build();
    }

    // 204: te has rendido
    @PostMapping(path = "/{battleId}/forfeit", version = "1.0+")
    public ResponseEntity<Void> forfeit(@PathVariable UUID battleId, Authentication authentication) {
        battleService.forfeit(battleId, playerId(authentication));
        return ResponseEntity.noContent().build();
    }

    // Mi combate en curso: 200 con la vista completa, o 204 si no tengo ninguno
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
