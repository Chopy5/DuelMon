package gal.usc.etse.es.servicios.model.battle;

import org.jspecify.annotations.Nullable;

// Un evento dentro del registro del combate.
//  - seq: número correlativo desde 1 (es lo que usa el cliente para pedir "lo nuevo": ?after=seq,
//    y mañana será el Last-Event-ID de SSE)
//  - visibleTo: null = público; si no, solo lo ve ese jugador
public record BattleLogEntry(int seq, int turn, @Nullable PlayerSlot visibleTo, BattleEvent event) {

    public boolean isVisibleTo(PlayerSlot slot) {
        return visibleTo == null || visibleTo == slot;
    }
}
