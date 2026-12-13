package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.DuplicateResourceException;
import gal.usc.etse.es.servicios.exceptions.FriendRequestNotFoundException;
import gal.usc.etse.es.servicios.exceptions.FriendshipNotFoundException;
import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.exceptions.TrainerNotFoundException;
import gal.usc.etse.es.servicios.model.dto.FriendInviteRequest;
import gal.usc.etse.es.servicios.model.dto.FriendRequestResponse;
import gal.usc.etse.es.servicios.model.dto.FriendResponse;
import gal.usc.etse.es.servicios.model.entity.FriendRequest;
import gal.usc.etse.es.servicios.model.entity.Friendship;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.enums.InviteBox;
import gal.usc.etse.es.servicios.repository.FriendRequestRepository;
import gal.usc.etse.es.servicios.repository.FriendshipRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

// Amistades: solicitudes por nombre de usuario, aceptar/rechazar/cancelar, lista de amigos y marcador cara a cara.
// Es independiente de matchmaking: MatchingService podrá preguntar areFriends(...) si algún día queréis
// "solo amigos pueden retarme".
@Service
public class FriendshipService {

    private static final Logger log = LoggerFactory.getLogger(FriendshipService.class);

    private final FriendRequestRepository requestRepository;
    private final FriendshipRepository friendshipRepository;
    private final TrainerRepository trainerRepository;
    private final Duration requestTtl;
    private final Clock clock;

    @Autowired
    public FriendshipService(FriendRequestRepository requestRepository,
                             FriendshipRepository friendshipRepository,
                             TrainerRepository trainerRepository,
                             @Value("${duelmon.friends.request-ttl:7d}") Duration requestTtl) {
        this(requestRepository, friendshipRepository, trainerRepository, requestTtl, Clock.systemUTC());
    }

    // Para tests: reloj controlable
    FriendshipService(FriendRequestRepository requestRepository, FriendshipRepository friendshipRepository,
                      TrainerRepository trainerRepository, Duration requestTtl, Clock clock) {
        this.requestRepository = requestRepository;
        this.friendshipRepository = friendshipRepository;
        this.trainerRepository = trainerRepository;
        this.requestTtl = requestTtl;
        this.clock = clock;
    }

    // ---------------------------------------------------------------------
    //  Solicitudes
    // ---------------------------------------------------------------------

    @Transactional
    public FriendRequestResponse sendRequest(UUID senderId, FriendInviteRequest request) {
        requestRepository.deleteExpired(cutoff());   // si no, una solicitud caducada seguiría bloqueando el reenvío

        Trainer sender = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(senderId)
                .orElseThrow(() -> new TrainerNotFoundException(senderId.toString()));
        String targetName = request.username().trim();
        Trainer target = trainerRepository
                .findWithStatsByUsernameLowerAndDeletedAtIsNull(targetName.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new TrainerNotFoundException(targetName));

        if (target.getId().equals(senderId)) {
            throw new InvalidInputException("No puedes enviarte una solicitud a ti mismo");
        }
        if (areFriends(senderId, target.getId())) {
            throw new DuplicateResourceException("Ya sois amigos");
        }
        if (requestRepository.existsBySenderIdAndReceiverId(senderId, target.getId())) {
            throw new DuplicateResourceException("Ya has enviado una solicitud a ese entrenador");
        }
        if (requestRepository.existsBySenderIdAndReceiverId(target.getId(), senderId)) {
            throw new DuplicateResourceException("Ese entrenador ya te ha enviado una solicitud: acéptala");
        }

        return toResponse(requestRepository.save(new FriendRequest(sender, target)));
    }

    // Pendientes (no caducadas) recibidas o enviadas
    @Transactional(readOnly = true)
    public List<FriendRequestResponse> listRequests(UUID trainerId, InviteBox box) {
        List<FriendRequest> requests = box == InviteBox.SENT
                ? requestRepository.findBySenderIdAndCreatedAtAfterOrderByCreatedAtDesc(trainerId, cutoff())
                : requestRepository.findByReceiverIdAndCreatedAtAfterOrderByCreatedAtDesc(trainerId, cutoff());
        return requests.stream().map(this::toResponse).toList();
    }

    // El receptor acepta: se crea la amistad y se borra la solicitud
    @Transactional
    public FriendResponse acceptRequest(UUID trainerId, Long requestId) {
        FriendRequest request = activeRequest(requestId);
        if (!request.getReceiver().getId().equals(trainerId)) throw new FriendRequestNotFoundException(requestId);

        Trainer sender = request.getSender();
        UUID[] pair = ordered(sender.getId(), trainerId);
        // Si ya fuesen amigos (no debería) no se duplica: se reutiliza
        Friendship friendship = friendshipRepository.findByPair(pair[0], pair[1])
                .orElseGet(() -> friendshipRepository.save(new Friendship(request)));
        requestRepository.delete(request);
        return new FriendResponse(sender.getId(), sender.getUsername(), friendship.getCreatedAt());
    }

    @Transactional
    public void declineRequest(UUID trainerId, Long requestId) {
        FriendRequest request = activeRequest(requestId);
        if (!request.getReceiver().getId().equals(trainerId)) throw new FriendRequestNotFoundException(requestId);
        requestRepository.delete(request);
    }

    // El emisor retira su solicitud
    @Transactional
    public void cancelRequest(UUID trainerId, Long requestId) {
        FriendRequest request = activeRequest(requestId);
        if (!request.getSender().getId().equals(trainerId)) throw new FriendRequestNotFoundException(requestId);
        requestRepository.delete(request);
    }

    // ---------------------------------------------------------------------
    //  Amigos
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<FriendResponse> listFriends(UUID trainerId) {
        return friendshipRepository.findAllOf(trainerId).stream()
                .map(f -> {
                    Trainer friend = f.getTrainer1().getId().equals(trainerId) ? f.getTrainer2() : f.getTrainer1();
                    return new FriendResponse(friend.getId(), friend.getUsername(), f.getCreatedAt());
                })
                .toList();
    }

    @Transactional
    public void removeFriend(UUID trainerId, UUID friendId) {
        UUID[] pair = ordered(trainerId, friendId);
        Friendship friendship = friendshipRepository.findByPair(pair[0], pair[1])
                .orElseThrow(() -> new FriendshipNotFoundException(friendId));
        friendshipRepository.delete(friendship);
    }

    // Para que otros servicios (p. ej. matchmaking) sepan si dos entrenadores son amigos
    @Transactional(readOnly = true)
    public boolean areFriends(UUID a, UUID b) {
        UUID[] pair = ordered(a, b);
        return friendshipRepository.existsByTrainer1IdAndTrainer2Id(pair[0], pair[1]);
    }

    // ---------------------------------------------------------------------
    //  Marcador cara a cara: al terminar un combate entre amigos
    // ---------------------------------------------------------------------

    // Un fallo aquí NUNCA debe romper el combate (se ejecuta dentro de la acción que lo termina): se registra y listo
    @EventListener
    @Transactional
    public void onBattleFinished(BattleFinishedEvent event) {
        UUID winner = event.winnerId();
        if (winner == null) return;                       // empate: no suma nadie
        try {
            UUID loser = winner.equals(event.player1()) ? event.player2() : event.player1();
            UUID[] pair = ordered(winner, loser);
            friendshipRepository.findByPair(pair[0], pair[1])
                    .ifPresent(friendship -> friendship.recordWin(winner, event.mode()));
        } catch (RuntimeException e) {
            log.error("No se pudo registrar el resultado cara a cara del combate {}", event.battleId(), e);
        }
    }

    // ---------------------------------------------------------------------
    //  internos
    // ---------------------------------------------------------------------

    private Instant cutoff() {
        return clock.instant().minus(requestTtl);
    }

    // La solicitud, si existe y no ha caducado (una caducada es como si no existiera)
    private FriendRequest activeRequest(Long requestId) {
        FriendRequest request = requestRepository.findWithTrainersById(requestId)
                .orElseThrow(() -> new FriendRequestNotFoundException(requestId));
        if (request.getCreatedAt().isBefore(cutoff())) throw new FriendRequestNotFoundException(requestId);
        return request;
    }

    private FriendRequestResponse toResponse(FriendRequest r) {
        return new FriendRequestResponse(r.getId(),
                new FriendRequestResponse.TrainerRef(r.getSender().getId(), r.getSender().getUsername()),
                new FriendRequestResponse.TrainerRef(r.getReceiver().getId(), r.getReceiver().getUsername()),
                r.getCreatedAt(), r.getCreatedAt().plus(requestTtl));
    }

    // Misma ordenación que el constructor de Friendship (comparación del UUID como texto): [menor, mayor]
    private static UUID[] ordered(UUID a, UUID b) {
        return a.toString().compareTo(b.toString()) < 0 ? new UUID[]{a, b} : new UUID[]{b, a};
    }
}
