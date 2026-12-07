package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.battle.BattleEvent;
import gal.usc.etse.es.servicios.model.battle.BattleLogEntry;
import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattleUpdate;
import gal.usc.etse.es.servicios.model.battle.PlayerSlot;
import org.jspecify.annotations.Nullable;

import java.util.List;

// Respuesta del polling: GET /battles/{id}/events?after=N
// El cliente guarda lastSeq y lo manda como "after" en la siguiente petición.
public record BattleEventsResponse(
        int lastSeq,
        BattlePhase phase,
        int turn,
        boolean actionRequired,
        @Nullable PlayerSlot winner,
        List<Entry> events
) {
    public record Entry(int seq, int turn, BattleEvent event) {}

    public static BattleEventsResponse from(BattleUpdate update) {
        List<Entry> entries = update.entries().stream()
                .map((BattleLogEntry e) -> new Entry(e.seq(), e.turn(), e.event()))
                .toList();
        return new BattleEventsResponse(update.lastSeq(), update.phase(), update.turn(),
                update.actionRequired(), update.winner(), entries);
    }
}
