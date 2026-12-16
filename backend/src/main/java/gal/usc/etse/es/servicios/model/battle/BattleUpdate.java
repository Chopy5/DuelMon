package gal.usc.etse.es.servicios.model.battle;

import java.util.List;
import org.jspecify.annotations.Nullable;

// "Lo nuevo" desde la perspectiva de un jugador. Es el resultado neutro que consume cualquier
// transporte:
// el polling lo devuelve tal cual, y SSE lo empujaría igual.
public record BattleUpdate(
    List<BattleLogEntry> entries,
    int lastSeq,
    BattlePhase phase,
    int turn,
    boolean actionRequired,
    @Nullable PlayerSlot winner) {}
