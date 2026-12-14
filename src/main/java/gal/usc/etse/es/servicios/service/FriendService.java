package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.*;
import gal.usc.etse.es.servicios.model.dto.FriendRequestResponse;
import gal.usc.etse.es.servicios.model.dto.FriendResponse;
import gal.usc.etse.es.servicios.model.dto.PageResponse;
import gal.usc.etse.es.servicios.model.entity.FriendRequest;
import gal.usc.etse.es.servicios.model.entity.Friendship;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.repository.FriendRequestRepository;
import gal.usc.etse.es.servicios.repository.FriendshipRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.data.domain.Page;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Pageable;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Transactional(readOnly = true) // DIFERENCIA ENTRE PONERLO Y NO PONERLO??
@Service
public class FriendService {

    private final FriendRequestRepository requestRepository;
    private final FriendshipRepository friendshipRepository;
    private final TrainerRepository trainerRepository;
    private final Duration requestTtl;
    private final String baseAvatarUrl;
    private static final Logger log = LoggerFactory.getLogger(FriendService.class);

    private static final int MAX_PENDING_SENT = 50;

    public FriendService(FriendRequestRepository requestRepository,
                         FriendshipRepository friendshipRepository,
                         TrainerRepository trainerRepository,
                         @Value("${duelmon.friends.request-ttl:7d}") Duration requestTtl,
                         @Value("${duelmon.app.base-url}${duelmon.avatars.base-url}") String baseAvatarUrl) {
        this.requestRepository = requestRepository;
        this.friendshipRepository = friendshipRepository;
        this.trainerRepository = trainerRepository;
        this.requestTtl = requestTtl;
        this.baseAvatarUrl = baseAvatarUrl;
    }

    @Transactional
    public FriendRequestResponse sendRequest(UUID me, UUID other) {

        // Que no sean el mismo
        if (me.equals(other)) {
            throw new InvalidInputException("No puedes enviarte una solicitud a ti mismo");
        }

        // Obtiene ambos
        Trainer sender = trainerRepository.findByIdAndDeletedAtIsNull(me)
                .orElseThrow(() -> new TrainerNotFoundException(me));
        Trainer receiver = trainerRepository.findByIdAndDeletedAtIsNull(other)
                .orElseThrow(() -> new TrainerNotFoundException(other));

        // Borra expiradas entre ellos
        requestRepository.deleteExpiredBetween(me, other, Instant.now());

        // Si ya son amigos
        if (friendshipRepository.findBetween(me, other).isPresent()) {
            throw new FriendRequestConflictException("Ya sois amigos");
        }

        // Si ya ha mandado una que está pendiente
        if (requestRepository.existsBySenderIdAndReceiverId(me, other)) {
            throw new FriendRequestConflictException("Ya tienes una solicitud pendiente");
        }

        if (requestRepository.existsBySenderIdAndReceiverId(other, me)) {
            throw new FriendRequestConflictException("Esa persona ya te ha enviado una solicitud, acéptala");
        }

        // Nos aseguramos que no tieene más de 50 solicitudes pendientes enviadas
        if (requestRepository.countBySenderIdAndExpiresAtAfter(me, Instant.now()) >= MAX_PENDING_SENT) {
            throw new FriendRequestConflictException("Has alcanzado el máximo de solicitudes pendientes, cancela alguna para enviar más");
        }

        FriendRequest saved = requestRepository.save(new FriendRequest(sender, receiver, requestTtl));
        return FriendRequestResponse.from(saved, baseAvatarUrl);
    }

    public PageResponse<FriendRequestResponse> listRequests(UUID me, InboxDirection direction, Pageable pageable) {
        Instant now = Instant.now();

        Page<FriendRequest> found;
        if (direction == InboxDirection.IN) {
            found = requestRepository.findByReceiverIdAndExpiresAtAfter(me, now, pageable);
        } else {
            found = requestRepository.findBySenderIdAndExpiresAtAfter(me, now, pageable);
        }

        return PageResponse.of(found, r -> FriendRequestResponse.from(r, baseAvatarUrl));
    }

    @Transactional
    public FriendResponse acceptRequest(UUID me, UUID requestId) {
        FriendRequest request = requestRepository.findWithTrainersById(requestId)
                .filter(r -> !r.isExpired())
                .orElseThrow(() -> new FriendRequestNotFoundException(requestId));

        // Si el receptor no es el usuario, error -> NO PONEMOS 403 para que nadie sepa que hay esa solicitud
        if (!request.getReceiver().getId().equals(me)) {
            throw new FriendRequestNotFoundException(requestId);
        }

        Friendship friendship = friendshipRepository.save(new Friendship(request));

        request.accept(); // Cambiamos a accepted (no se usa)

        // Borra requests en ambos sentidos
        requestRepository.deleteBetween(request.getSender().getId(), request.getReceiver().getId());

        return FriendResponse.from(request.getSender(), friendship.getCreatedAt(), baseAvatarUrl);
    }

    @Transactional
    public void deleteRequest(UUID me, UUID requestId) {
            FriendRequest request = requestRepository.findWithTrainersById(requestId)
                    .orElseThrow(() -> new FriendRequestNotFoundException(requestId));

        boolean involved = request.getSender().getId().equals(me)
                || request.getReceiver().getId().equals(me);

        if (!involved) {
            throw new FriendRequestNotFoundException(requestId);
        }

        // Si era el receptor, pasa a rechazada (no se usa)
        if (request.getReceiver().getId().equals(me)) {
            request.reject();
        }

        requestRepository.delete(request);

        }

    public PageResponse<FriendResponse> listFriends(UUID me, Pageable pageable) {

        Page<Friendship> friendships = friendshipRepository.findAllOf(me, pageable);

        // Para cada amistad, el amigo es el que su id no es el del usuario actual
        return PageResponse.of(friendships, f -> FriendResponse.from(
                f.getTrainer1().getId().equals(me) ? f.getTrainer2() : f.getTrainer1(),
                f.getCreatedAt(), baseAvatarUrl));
    }

    @Transactional
    public void removeFriend(UUID me, UUID friendId) {
        Friendship f = friendshipRepository.findBetween(me, friendId)
                .orElseThrow(() -> new FriendshipNotFoundException(friendId));
        friendshipRepository.delete(f);
    }

    // Para derse de baja, borra todos
    @Transactional
    public void removeAllOf(UUID trainerId) {
        requestRepository.deleteAllOf(trainerId);
        friendshipRepository.deleteAllOf(trainerId);
    }

    @EventListener
    @Retryable(
            includes = { ConcurrencyFailureException.class },
            maxRetries = 3,
            delay = 50,
            multiplier = 2.0,
            maxDelay = 500,
            jitter = 20
    )
    @Transactional
    public void onBattleFinished(BattleFinishedEvent event) {
        UUID winner = event.winnerId();
        if (winner == null) return;                       // empate: no suma nadie
        try {
            UUID loser = winner.equals(event.player1()) ? event.player2() : event.player1();
            friendshipRepository.findBetween(winner, loser)
                    .ifPresent(friendship -> friendship.recordWin(winner, event.mode()));
        } catch (RuntimeException e) {
            log.error("No se pudo registrar el resultado cara a cara del combate {}", event.battleId(), e);
        }
    }




}
