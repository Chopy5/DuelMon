package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exception.BattleConflictException;
import gal.usc.etse.es.servicios.exception.InvalidInputException;
import gal.usc.etse.es.servicios.model.battle.BattleAction;
import gal.usc.etse.es.servicios.model.battle.BattleEvent;
import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattleSession;
import gal.usc.etse.es.servicios.model.battle.BattleSide;
import gal.usc.etse.es.servicios.model.battle.BattleUpdate;
import gal.usc.etse.es.servicios.model.battle.PlayerSlot;
import gal.usc.etse.es.servicios.model.dto.BattleView;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import gal.usc.etse.es.servicios.model.event.BattleFinishedEvent;
import gal.usc.etse.es.servicios.model.event.BattleUpdatedEvent;
import gal.usc.etse.es.servicios.repository.memory.BattleRegistry;
import gal.usc.etse.es.servicios.security.ActiveTrainerChecker;
import gal.usc.etse.es.servicios.service.battle.BattleEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

// Orquestación: localiza el combate, lo bloquea, valida, guarda la acción, llama al motor
// mientras haya algo que resolver y avisa de que hay eventos nuevos.
// No contiene reglas de Pokémon (eso es BattleEngine) ni sabe de HTTP (eso es el controlador).
@Service
public class BattleService {

    private final BattleRegistry registry;
    private final BattleEngine engine;
    private final ApplicationEventPublisher publisher;
    private final TeamBuilderService teamBuilderService;
    private final ActiveTrainerChecker activeTrainerChecker;
    private static final Logger log = LoggerFactory.getLogger(BattleService.class);
    static final Duration FINISHED_RETENTION = Duration.ofMinutes(10);   // tiempo para que el rival lea los últimos eventos
    static final Duration INACTIVITY_LIMIT = Duration.ofMinutes(30);
    private final Object createLock = new Object();

    public BattleService(BattleRegistry registry, BattleEngine engine, ApplicationEventPublisher publisher,
                         TeamBuilderService teamBuilderService, ActiveTrainerChecker activeTrainerChecker) {
        this.registry = registry;
        this.engine = engine;
        this.publisher = publisher;
        this.teamBuilderService = teamBuilderService;
        this.activeTrainerChecker = activeTrainerChecker;
    }

    // Crea un combate entre dos jugadores a partir de los IDs de sus equipos guardados.
    public UUID createBattle(BattleMode mode, UUID player1, UUID team1Id, UUID player2, UUID team2Id) {
        if (player1.equals(player2)) {
            throw new InvalidInputException("Un jugador no puede combatir contra sí mismo");
        }
        PokemonTeam team1 = teamBuilderService.getTeamForBattle(player1, team1Id);
        PokemonTeam team2 = teamBuilderService.getTeamForBattle(player2, team2Id);
        return createBattle(mode, player1, team1, player2, team2);
    }

    // Crea un combate entre dos jugadores con equipos ya construidos.
    // De momento lo llamaréis desde tests; luego lo enganchan las invitaciones de combate.
    public UUID createBattle(BattleMode mode, UUID player1, PokemonTeam team1, UUID player2, PokemonTeam team2) {
        if (player1.equals(player2)) {
            throw new InvalidInputException("Un jugador no puede combatir contra sí mismo");
        }
        team1.validate();   // lanza InvalidPokemonTeamException si el equipo no es legal
        team2.validate();

        // Que no se hayan borrado las cuentas
        if (!activeTrainerChecker.isActive(player1) || !activeTrainerChecker.isActive(player2)) {
            throw new BattleConflictException("Uno de los jugadores ya no está disponible");
        }

        BattleSession session = new BattleSession(UUID.randomUUID(), mode,
                player1, team1, player2, team2, ThreadLocalRandom.current().nextLong());
        engine.start(session);          // aún no está compartida con nadie: no hace falta bloquear

        // que no están en otro combate a la vez
        synchronized (createLock) {
            if (hasActiveBattle(player1) || hasActiveBattle(player2)) {
                throw new BattleConflictException("Uno de los jugadores ya está en otro combate");
            }
            registry.register(session);
        }

        registry.register(session);
        publishUpdate(session);
        return session.getId();
    }

    // El jugador envía su acción para el turno actual
    public void submitAction(UUID battleId, UUID playerId, int turn, BattleAction action) {
        BattleSession session = registry.get(battleId);
        synchronized (session) {
            PlayerSlot slot = session.slotOf(playerId);
            BattleSide side = session.side(slot);

            if (session.getPhase() == BattlePhase.FINISHED) {
                throw new BattleConflictException("El combate ha terminado");
            }
            if (turn != session.getTurn()) {
                throw new BattleConflictException("Turno desfasado: el turno actual es el " + session.getTurn());
            }
            if (!session.needsAction(slot)) {
                throw new BattleConflictException("Ahora mismo no se espera ninguna acción tuya");
            }
            if (side.getPendingAction() != null) {
                throw new BattleConflictException("Ya has enviado tu acción en este turno");
            }

            engine.validateAction(session, slot, action);   // 400 si es ilegal
            side.setPendingAction(action);

            session.touch();

            resolveWhileReady(session);
        }
    }

    // Rendición. Útil además como único "final alternativo" mientras no haya timeouts.
    public void forfeit(UUID battleId, UUID playerId) {
        BattleSession session = registry.get(battleId);
        synchronized (session) {
            PlayerSlot slot = session.slotOf(playerId);
            if (session.getPhase() == BattlePhase.FINISHED) {
                throw new BattleConflictException("El combate ya ha terminado");
            }
            int before = session.lastSeq();
            session.finish(slot.opposite(), BattleEvent.EndReason.FORFEIT);
            publishIfChanged(session, before);
            publishFinished(session);
        }
    }

    // POLLING: lo nuevo para este jugador desde afterSeq. SSE reutilizará exactamente esto.
    public BattleUpdate poll(UUID battleId, UUID playerId, int afterSeq) {
        BattleSession session = registry.get(battleId);
        synchronized (session) {
            return session.updateFor(session.slotOf(playerId), afterSeq);
        }
    }

    // Foto completa del combate desde la perspectiva del jugador (para pintar la pantalla / reconectar)
    public BattleView getView(UUID battleId, UUID playerId) {
        BattleSession session = registry.get(battleId);
        synchronized (session) {
            return BattleView.from(session, session.slotOf(playerId));
        }
    }

    // ---- internos ----

    // Bucle: si tras resolver ya no falta nadie (p. ej. ambos recargando) hay que resolver otra vez.
    // Cada resolve avanza el turno o termina el combate, así que el bucle termina.
    private void resolveWhileReady(BattleSession session) {
        int before = session.lastSeq();
        while (session.readyToResolve()) {
            engine.resolve(session);
        }
        publishIfChanged(session, before);
        if (session.getPhase() == BattlePhase.FINISHED) publishFinished(session);
    }

    private void publishIfChanged(BattleSession session, int seqBefore) {
        if (session.lastSeq() > seqBefore) publishUpdate(session);
    }

    // Se llama una sola vez por combate (solo se puede terminar desde un estado no terminado).
    // Lo escuchan FriendshipService (cara a cara) y, mañana, el historial de combates.
    private void publishFinished(BattleSession session) {
        PlayerSlot winner = session.getWinner();
        try {
            publisher.publishEvent(new BattleFinishedEvent(session.getId(), session.getMode(),
                    session.side(PlayerSlot.P1).getPlayerId(), session.side(PlayerSlot.P2).getPlayerId(),
                    winner == null ? null : session.side(winner).getPlayerId()));
        } catch (RuntimeException e) {
            // Los marcadores y las estadísticas son secundarios, si falla algo hay que capturar la excepción
            log.error("Fallo al procesar el fin del combate {}", session.getId(), e);
        }
    }

    private void publishUpdate(BattleSession session) {
        publisher.publishEvent(new BattleUpdatedEvent(session.getId(), session.lastSeq()));
    }

    // Devuelve si usuario con un id tiene alguna batalla activa
    public boolean hasActiveBattle(UUID playerId) {
        return !registry.activeOf(playerId).isEmpty();
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void cleanup() {
        Instant now = Instant.now();
        for (BattleSession session : registry.all()) {
            synchronized (session) {
                if (session.getPhase() == BattlePhase.FINISHED) {
                    Instant ended = session.getEndedAt();
                    if (ended != null && ended.isBefore(now.minus(FINISHED_RETENTION))) {
                        registry.remove(session.getId());
                    }
                } else if (session.getLastActivityAt().isBefore(now.minus(INACTIVITY_LIMIT))) {
                    int before = session.lastSeq();
                    session.finish(null, BattleEvent.EndReason.TIMEOUT);   // empate: nadie gana
                    publishIfChanged(session, before);
                    publishFinished(session);
                }
            }
        }
    }

    // Mi combate en curso, si lo hay (para recuperar la pantalla tras recargar la página)
    // Un jugador solo puede tener uno activo: createBattle lo comprueba
    public Optional<BattleView> getActiveView(UUID playerId) {
        return registry.activeOf(playerId).stream().findFirst().map(session -> {
            synchronized (session) {
                return BattleView.from(session, session.slotOf(playerId));
            }
        });
    }

}
