package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.battle.BattleAction;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// Cuerpo del POST de acciones. Ejemplos:
//   { "type": "move",   "index": 2, "turn": 5 }   -> usar el movimiento 2 del Pokémon activo
//   { "type": "switch", "index": 4, "turn": 5 }   -> cambiar al Pokémon 4 del equipo
// "turn" evita acciones duplicadas o tardías (si no coincide con el turno actual -> 409).
public record BattleActionRequest(
        @NotNull(message = "El tipo de acción es obligatorio") Type type,
        @Min(value = 0, message = "El índice no puede ser negativo") int index,
        @Min(value = 1, message = "El turno debe ser al menos 1") int turn
) {
    public enum Type { MOVE, SWITCH }

    public BattleAction toAction() {
        return switch (type) {
            case MOVE -> new BattleAction.UseMove(index);
            case SWITCH -> new BattleAction.Switch(index);
        };
    }
}
