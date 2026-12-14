package gal.usc.etse.es.servicios.model.battle;

import gal.usc.etse.es.servicios.exceptions.BattleNotFoundException;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

// Estado COMPLETO de un combate en curso. Es un objeto de dominio puro: sin Spring, sin HTTP, sin colas.
//
// NO es thread-safe por sí mismo: BattleService sincroniza (synchronized sobre la sesión)
// todas las lecturas y escrituras. El motor siempre se llama ya dentro de ese bloqueo.
public class BattleSession {

    private final UUID id;
    private final BattleMode mode;
    private final Map<PlayerSlot, BattleSide> sides = new EnumMap<>(PlayerSlot.class);
    private final long seed;
    private final Random rng;                       // determinista a partir de la semilla (reproducible en tests)
    private final List<BattleLogEntry> log = new ArrayList<>();
    private final Instant startedAt = Instant.now();
    private volatile Instant lastActivityAt = Instant.now();

    private BattlePhase phase = BattlePhase.WAITING_ACTIONS;
    private int turn = 1;
    private @Nullable PlayerSlot winner;
    private @Nullable Instant endedAt;

    public BattleSession(UUID id, BattleMode mode,
                         UUID player1, PokemonTeam team1,
                         UUID player2, PokemonTeam team2,
                         long seed) {
        this.id = id;
        this.mode = mode;
        this.seed = seed;
        this.rng = new Random(seed);
        this.sides.put(PlayerSlot.P1, BattleSide.from(player1, team1));
        this.sides.put(PlayerSlot.P2, BattleSide.from(player2, team2));
    }

    // ---- Datos básicos ----
    public UUID getId() { return id; }
    public BattleMode getMode() { return mode; }
    public long getSeed() { return seed; }
    public Random getRng() { return rng; }
    public Instant getStartedAt() { return startedAt; }
    public @Nullable Instant getEndedAt() { return endedAt; }
    public BattlePhase getPhase() { return phase; }
    public void setPhase(BattlePhase phase) { this.phase = phase; }
    public int getTurn() { return turn; }
    public void nextTurn() { this.turn++; }
    public @Nullable PlayerSlot getWinner() { return winner; }

    public BattleSide side(PlayerSlot slot) { return sides.get(slot); }

    // Traduce usuario -> slot. Si no participa, 404 (no revelamos que el combate existe)
    public PlayerSlot slotOf(UUID playerId) {
        for (PlayerSlot slot : PlayerSlot.values()) {
            if (sides.get(slot).getPlayerId().equals(playerId)) return slot;
        }
        throw new BattleNotFoundException(id);
    }

    // ---- Registro de eventos ----
    // El motor llama a emit(...) y listo: el número de secuencia lo asigna la sesión.
    public void emit(BattleEvent event) {
        log.add(new BattleLogEntry(log.size() + 1, turn, null, event));
    }

    // Evento que solo debe ver un jugador (hoy el motor casi no lo necesita, pero el filtro ya está montado)
    public void emitPrivate(PlayerSlot to, BattleEvent event) {
        log.add(new BattleLogEntry(log.size() + 1, turn, to, event));
    }

    public int lastSeq() { return log.size(); }

    // ---- Qué se espera de cada jugador ----

    // ¿La fase actual exige una acción de este bando? (la haya enviado ya o no)
    public boolean needsAction(PlayerSlot slot) {
        BattleSide side = side(slot);
        return switch (phase) {
            case WAITING_ACTIONS -> !side.isActionLocked();
            case WAITING_SWITCH -> side.getActive().isFainted() && side.hasAliveBench();
            case FINISHED -> false;
        };
    }

    // ¿Falta que este bando envíe su acción?
    public boolean isWaitingFor(PlayerSlot slot) {
        return needsAction(slot) && side(slot).getPendingAction() == null;
    }

    // Nadie falta por enviar -> toca resolver (incluye el caso de que ambos estén bloqueados cargando/recargando)
    public boolean readyToResolve() {
        return phase != BattlePhase.FINISHED
                && !isWaitingFor(PlayerSlot.P1)
                && !isWaitingFor(PlayerSlot.P2);
    }

    // ---- Fin de combate ----
    public void finish(@Nullable PlayerSlot winner, BattleEvent.EndReason reason) {
        this.winner = winner;
        this.phase = BattlePhase.FINISHED;
        this.endedAt = Instant.now();
        sides.values().forEach(BattleSide::clearPendingAction);
        emit(new BattleEvent.BattleEnded(winner, reason));
    }

    // ---- Lo que ve un jugador ----
    // Eventos posteriores a afterSeq que ese jugador puede ver + metadatos de estado.
    // Es lo que devuelve el polling y lo que empujará SSE.
    public BattleUpdate updateFor(PlayerSlot slot, int afterSeq) {
        int from = Math.min(Math.max(afterSeq, 0), log.size());  // seq == índice + 1
        List<BattleLogEntry> visible = new ArrayList<>();
        for (BattleLogEntry entry : log.subList(from, log.size())) {
            if (entry.isVisibleTo(slot)) visible.add(entry);
        }
        return new BattleUpdate(List.copyOf(visible), log.size(), phase, turn, isWaitingFor(slot), winner);
    }

    // Para saber si está involucrado un jugador
    public boolean involves(UUID playerId) {
        return side(PlayerSlot.P1).getPlayerId().equals(playerId)
                || side(PlayerSlot.P2).getPlayerId().equals(playerId);
    }

    public Instant getLastActivityAt(){
        return lastActivityAt;
    }

    public void touch(){
        this.lastActivityAt = Instant.now();
    }

    // Dentro de BattleSession.java (adapta 'log' al nombre de tu lista de BattleLogEntry)
    public int getLastSeq() {
        return log.isEmpty() ? 0 : log.getLast().seq();
    }
}
