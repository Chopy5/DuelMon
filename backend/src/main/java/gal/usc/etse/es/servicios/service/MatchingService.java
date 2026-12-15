package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exception.BattleConflictException;
import gal.usc.etse.es.servicios.exception.BattleInviteNotFoundException;
import gal.usc.etse.es.servicios.exception.DuplicateResourceException;
import gal.usc.etse.es.servicios.exception.InvalidInputException;
import gal.usc.etse.es.servicios.exception.InvalidPokemonTeamException;
import gal.usc.etse.es.servicios.exception.TeamNotFoundException;
import gal.usc.etse.es.servicios.exception.TrainerNotFoundException;
import gal.usc.etse.es.servicios.model.battle.BattleInvite;
import gal.usc.etse.es.servicios.model.dto.BattleInviteAcceptRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteResponse;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.model.enums.InviteStatus;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import gal.usc.etse.es.servicios.repository.memory.BattleInviteRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

// Invitaciones de combate entre entrenadores (combates "concertados"; sin emparejamiento aleatorio).
// Cualquier entrenador puede invitar a otro por su id; la amistad no es requisito.
//
// Sin @Transactional a propósito: las invitaciones viven en memoria. Las lecturas de equipos las hace
// TeamBuilderService, cada una en su propia transacción de solo lectura.
@Service
public class MatchingService {

    // Máximo de invitaciones enviadas que pueden estar pendientes a la vez por entrenador (anti-spam)
    static final int MAX_PENDING_SENT = 10;

    // Cuánto se conserva una invitación después de caducar (para que el retador pueda consultar el resultado)
    static final Duration RETENTION = Duration.ofHours(1);

    private final BattleInviteRegistry registry;
    private final TrainerRepository trainerRepository;
    private final TeamBuilderService teamBuilderService;
    private final BattleService battleService;
    private final Duration inviteTtl;
    private final Clock clock;

    // Crear invitaciones comprueba duplicados y límites: se serializa (es una operación poco frecuente)
    private final Object sendLock = new Object();

    @Autowired
    public MatchingService(BattleInviteRegistry registry,
                           TrainerRepository trainerRepository,
                           TeamBuilderService teamBuilderService,
                           BattleService battleService,
                           @Value("${duelmon.matching.invite-ttl:5m}") Duration inviteTtl) {
        this(registry, trainerRepository, teamBuilderService, battleService, inviteTtl, Clock.systemUTC());
    }

    // Para tests: reloj controlable
    MatchingService(BattleInviteRegistry registry, TrainerRepository trainerRepository,
                    TeamBuilderService teamBuilderService, BattleService battleService,
                    Duration inviteTtl, Clock clock) {
        this.registry = registry;
        this.trainerRepository = trainerRepository;
        this.teamBuilderService = teamBuilderService;
        this.battleService = battleService;
        this.inviteTtl = inviteTtl;
        this.clock = clock;
    }

    // ---------------------------------------------------------------------
    //  Enviar
    // ---------------------------------------------------------------------

    public BattleInviteResponse send(UUID senderId, BattleInviteRequest request) {

        Instant now = clock.instant();

        // No se puede invitarse a uno mismo (se comprueba antes de ir a la base de datos)
        if (request.trainerId().equals(senderId)) {
            throw new InvalidInputException("No puedes invitarte a ti mismo");
        }

        // Si el retador ya está en un combate, no puede lanzar más retos (A7)
        if (battleService.hasActiveBattle(senderId)) {
            throw new BattleConflictException("Tienes un combate en curso: termínalo antes de invitar a alguien");
        }

        // Aquí solo hacen falta id y nombre, así que no cargamos las estadísticas
        Trainer sender = trainerRepository.findByIdAndDeletedAtIsNull(senderId)
                .orElseThrow(() -> new TrainerNotFoundException(senderId));

        Trainer target = trainerRepository.findByIdAndDeletedAtIsNull(request.trainerId())
                .orElseThrow(() -> new TrainerNotFoundException(request.trainerId()));

        // El equipo tiene que ser del retador (TeamNotFoundException = 404 si no lo es o no existe)
        teamBuilderService.getTeam(senderId, request.teamId());

        synchronized (sendLock) {
            registry.purge(now.minus(RETENTION));

            int pendingSent = 0;
            for (BattleInvite other : registry.all()) {
                if (!other.isPendingAt(now)) continue;
                if (other.getSenderId().equals(senderId)) {
                    pendingSent++;
                    if (other.getTargetId().equals(target.getId())) {
                        throw new DuplicateResourceException("Ya tienes una invitación pendiente para ese entrenador");
                    }
                }
                if (other.getSenderId().equals(target.getId()) && other.getTargetId().equals(senderId)) {
                    throw new DuplicateResourceException("Ese entrenador ya te ha invitado: acepta su invitación");
                }
            }
            if (pendingSent >= MAX_PENDING_SENT) {
                throw new BattleConflictException("Tienes demasiadas invitaciones pendientes (máximo " + MAX_PENDING_SENT + ")");
            }

            BattleInvite invite = new BattleInvite(UUID.randomUUID(), senderId, sender.getUsername(),
                    target.getId(), target.getUsername(), request.teamId(), now, now.plus(inviteTtl));
            registry.put(invite);
            return BattleInviteResponse.from(invite);
        }
    }

    // ---------------------------------------------------------------------
    //  Consultar
    // ---------------------------------------------------------------------

    // Invitaciones pendientes (no caducadas) de la bandeja pedida, las más recientes primero
    public List<BattleInviteResponse> list(UUID trainerId, InboxDirection direction) {
        Instant now = clock.instant();
        List<BattleInvite> mine = new ArrayList<>();
        for (BattleInvite invite : registry.all()) {
            UUID owner = direction == InboxDirection.OUT ? invite.getSenderId() : invite.getTargetId();
            if (owner.equals(trainerId) && invite.isPendingAt(now)) mine.add(invite);
        }
        mine.sort(Comparator.comparing(BattleInvite::getCreatedAt).reversed());
        return mine.stream().map(BattleInviteResponse::from).toList();
    }

    // Una invitación concreta, en cualquier estado (así el retador ve ACCEPTED + battleId). Solo sus participantes.
    public BattleInviteResponse get(UUID trainerId, UUID inviteId) {
        BattleInvite invite = participantInvite(trainerId, inviteId);
        synchronized (invite) {
            invite.statusAt(clock.instant());   // aplica la caducidad si toca
            return BattleInviteResponse.from(invite);
        }
    }

    // ---------------------------------------------------------------------
    //  Responder
    // ---------------------------------------------------------------------

    // El invitado acepta con uno de sus equipos: se crea el combate (el retador es P1)
    public BattleInviteResponse accept(UUID trainerId, UUID inviteId, BattleInviteAcceptRequest request) {
        BattleInvite invite = registry.get(inviteId);
        if (!invite.getTargetId().equals(trainerId)) throw new BattleInviteNotFoundException(inviteId);

        synchronized (invite) {
            Instant now = clock.instant();
            requirePending(invite, now);

            // Equipo del invitado: si no es suyo -> 404, y la invitación sigue pendiente (puede reintentar)
            PokemonTeam myTeam = teamBuilderService.getTeamForBattle(trainerId, request.teamId());

            // Equipo del retador: pudo borrarlo o dejarlo inválido desde que envió la invitación
            PokemonTeam senderTeam;
            try {
                senderTeam = teamBuilderService.getTeamForBattle(invite.getSenderId(), invite.getSenderTeamId());
            } catch (TeamNotFoundException | InvalidPokemonTeamException e) {
                invite.cancel(now);
                throw new BattleConflictException(
                        "El equipo del retador ya no está disponible: la invitación se ha cancelado");
            }

            UUID battleId = battleService.createBattle(BattleMode.USER_TEAMS,
                    invite.getSenderId(), senderTeam, trainerId, myTeam);
            invite.accept(battleId, now);
            return BattleInviteResponse.from(invite);
        }
    }

    public void decline(UUID trainerId, UUID inviteId) {
        BattleInvite invite = registry.get(inviteId);
        if (!invite.getTargetId().equals(trainerId)) throw new BattleInviteNotFoundException(inviteId);

        synchronized (invite) {
            Instant now = clock.instant();
            requirePending(invite, now);
            invite.decline(now);
        }
    }

    // El retador retira su invitación
    public void cancel(UUID trainerId, UUID inviteId) {
        BattleInvite invite = registry.get(inviteId);
        if (!invite.getSenderId().equals(trainerId)) throw new BattleInviteNotFoundException(inviteId);

        synchronized (invite) {
            Instant now = clock.instant();
            requirePending(invite, now);
            invite.cancel(now);
        }
    }

    // ---------------------------------------------------------------------
    //  internos
    // ---------------------------------------------------------------------

    // Solo quien participa puede verla; para el resto "no existe" (404)
    private BattleInvite participantInvite(UUID trainerId, UUID inviteId) {
        BattleInvite invite = registry.get(inviteId);
        if (!invite.involves(trainerId)) throw new BattleInviteNotFoundException(inviteId);
        return invite;
    }

    private static void requirePending(BattleInvite invite, Instant now) {
        InviteStatus status = invite.statusAt(now);
        if (status == InviteStatus.PENDING) return;
        throw new BattleConflictException(switch (status) {
            case EXPIRED -> "La invitación ha caducado";
            case ACCEPTED -> "La invitación ya se aceptó";
            case DECLINED -> "La invitación ya se rechazó";
            case CANCELLED -> "La invitación se canceló";
            case PENDING -> throw new IllegalStateException();
        });
    }

    // Cancela las invitaciones pendientes de un usuario (al borrar la cuenta)
    public void cancelAllOf(UUID trainerId) {
        registry.cancelAllOf(trainerId, clock.instant());
    }

    // Cada 10 minutos retira las invitaciones terminadas hace más de RETENTION
    @Scheduled(fixedDelayString = "PT10M")
    public void purgeInvites() {
        registry.purge(clock.instant().minus(RETENTION));
    }
}
