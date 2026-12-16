package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.battle.BattleAction;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// Cuerpo del POST de acciones. Ejemplos:
//   { "type": "move",   "index": 2, "turn": 5 }   -> usar el movimiento 2 del Pokémon activo
//   { "type": "switch", "index": 4, "turn": 5 }   -> cambiar al Pokémon 4 del equipo
// "turn" evita acciones duplicadas o tardías (si no coincide con el turno actual -> 409).
@Schema(description = "Acción enviada por un jugador para el turno actual de combate")
public record BattleActionRequest(
    @Schema(
            description = "Tipo de acción: `move` para atacar o `switch` para cambiar de Pokémon",
            example = "move")
        @NotNull(message = "El tipo de acción es obligatorio")
        Type type,
    @Schema(
            description =
                "Índice base 0 del movimiento del Pokémon activo (0..3) o del Pokémon en el equipo"
                    + " (0..5)",
            example = "0",
            minimum = "0")
        @Min(value = 0, message = "El índice no puede ser negativo")
        int index,
    @Schema(
            description =
                "Número del turno al que corresponde la acción (evita acciones duplicadas o"
                    + " tardías)",
            example = "1",
            minimum = "1")
        @Min(value = 1, message = "El turno debe ser al menos 1")
        int turn) {
  @Schema(description = "Tipo de acción en combate")
  public enum Type {
    MOVE,
    SWITCH
  }

  public BattleAction toAction() {
    return switch (type) {
      case MOVE -> new BattleAction.UseMove(index);
      case SWITCH -> new BattleAction.Switch(index);
    };
  }
}
