package gal.usc.etse.es.servicios.model.battle;

import org.jspecify.annotations.Nullable;

import java.util.List;

// "Lo nuevo" desde la perspectiva de un jugador. Es el resultado neutro que consume cualquier transporte:
// el polling lo devuelve tal cual, y SSE lo empujaría igual.
public record BattleUpdate(
        List<BattleLogEntry> entries,
        int lastSeq,
        BattlePhase phase,
        int turn,
        boolean actionRequired,
        @Nullable PlayerSlot winner
) {}
