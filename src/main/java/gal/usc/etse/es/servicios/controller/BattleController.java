package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.BattleActionRequest;
import gal.usc.etse.es.servicios.model.dto.BattleEventsResponse;
import gal.usc.etse.es.servicios.model.dto.BattleView;
import gal.usc.etse.es.servicios.service.BattleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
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

    // Foto completa desde mi perspectiva (para pintar la pantalla o reconectar)
    @GetMapping(path = "/{battleId}", version = "1.0+")
    public BattleView getBattle(@PathVariable UUID battleId, Authentication authentication) {
        return battleService.getView(battleId, playerId(authentication));
    }

    // POLLING: eventos posteriores a "after". Primera llamada: after=0
    @GetMapping(path = "/{battleId}/events", version = "1.0+")
    public BattleEventsResponse getEvents(@PathVariable UUID battleId,
                                          Authentication authentication,
                                          @RequestParam(defaultValue = "0") @Min(0) int after) {
        return BattleEventsResponse.from(battleService.poll(battleId, playerId(authentication), after));
    }

    // 202: la acción se ha registrado; el resultado se ve por los eventos
    @PostMapping(path = "/{battleId}/actions", version = "1.0+")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void submitAction(@PathVariable UUID battleId,
                             Authentication authentication,
                             @Valid @RequestBody BattleActionRequest request) {
        battleService.submitAction(battleId, playerId(authentication), request.turn(), request.toAction());
    }

    @PostMapping(path = "/{battleId}/forfeit", version = "1.0+")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forfeit(@PathVariable UUID battleId, Authentication authentication) {
        battleService.forfeit(battleId, playerId(authentication));
    }

    private static UUID playerId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
