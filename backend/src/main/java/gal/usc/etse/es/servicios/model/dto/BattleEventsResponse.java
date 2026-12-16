package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.battle.BattleEvent;
import gal.usc.etse.es.servicios.model.battle.BattleLogEntry;
import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattleUpdate;
import gal.usc.etse.es.servicios.model.battle.PlayerSlot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

// Respuesta del polling: GET /battles/{id}/events?after=N
// El cliente guarda lastSeq y lo manda como "after" en la siguiente petición.
@Schema(description = "Respuesta incremental del polling de eventos de combate")
public record BattleEventsResponse(
    @Schema(
            description =
                "Último número de secuencia devuelto (útil como parámetro `after` en la siguiente"
                    + " consulta)",
            example = "14")
        int lastSeq,
    @Schema(description = "Fase actual del combate", example = "waiting-actions") BattlePhase phase,
    @Schema(description = "Número del turno actual", example = "2") int turn,
    @Schema(
            description = "Indica si el jugador autenticado debe enviar una acción ahora",
            example = "true")
        boolean actionRequired,
    @Schema(
            description =
                "Ganador del combate si ha finalizado (`p1`, `p2` o null si empate o en curso)",
            nullable = true)
        @Nullable PlayerSlot winner,
    @Schema(description = "Lista ordenada de eventos ocurridos desde `after`") List<Entry> events) {
  @Schema(name = "BattleEventEntry", description = "Entrada individual del registro de combate")
  public record Entry(
      @Schema(description = "Número de secuencia único del evento", example = "12") int seq,
      @Schema(description = "Turno al que pertenece el evento", example = "1") int turn,
      @Schema(description = "Detalle polimórfico del evento ocurrido") BattleEvent event) {}

  public static BattleEventsResponse from(BattleUpdate update) {
    List<Entry> entries =
        update.entries().stream()
            .map((BattleLogEntry e) -> new Entry(e.seq(), e.turn(), e.event()))
            .toList();
    return new BattleEventsResponse(
        update.lastSeq(),
        update.phase(),
        update.turn(),
        update.actionRequired(),
        update.winner(),
        entries);
  }
}
