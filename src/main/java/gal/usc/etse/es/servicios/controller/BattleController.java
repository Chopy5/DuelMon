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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

// Transporte HTTP del combate (versión polling). Solo traduce HTTP <-> BattleService.
// Migrar a SSE = añadir otro controlador con SseEmitter; este puede quedarse como respaldo.
@RestController
@RequestMapping( V1+ "/battles")
public class BattleController {

    private final BattleService battleService;

    public BattleController(BattleService battleService) {
        this.battleService = battleService;
    }

    // Foto completa desde mi perspectiva (para pintar la pantalla o reconectar)
    @GetMapping("/{battleId}")
    public BattleView getBattle(@PathVariable UUID battleId,
                                Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        return battleService.getView(battleId, playerId);
    }

    // POLLING: eventos posteriores a "after". Primera llamada: after=0
    @GetMapping("/{battleId}/events")
    public BattleEventsResponse getEvents(@PathVariable UUID battleId,
                                          Authentication authentication,
                                          @RequestParam(defaultValue = "0") @Min(0) int after) {
        UUID playerId = UUID.fromString(authentication.getName());
        return BattleEventsResponse.from(battleService.poll(battleId, playerId, after));
    }

    // 202: la acción se ha registrado; el resultado se ve por los eventos
    @PostMapping("/{battleId}/actions")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void submitAction(@PathVariable UUID battleId,
                             Authentication authentication,
                             @Valid @RequestBody BattleActionRequest request) {
        UUID playerId = UUID.fromString(authentication.getName());
        battleService.submitAction(battleId, playerId, request.turn(), request.toAction());
    }

    @PostMapping("/{battleId}/forfeit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forfeit(@PathVariable UUID battleId,
                        Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        battleService.forfeit(battleId, playerId);
    }
}
