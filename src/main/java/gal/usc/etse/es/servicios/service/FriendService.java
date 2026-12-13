package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.*;
import gal.usc.etse.es.servicios.model.dto.FriendRequestResponse;
import gal.usc.etse.es.servicios.model.dto.FriendResponse;
import gal.usc.etse.es.servicios.model.entity.FriendRequest;
import gal.usc.etse.es.servicios.model.entity.Friendship;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.enums.FriendRequestDirection;
import gal.usc.etse.es.servicios.repository.FriendRequestRepository;
import gal.usc.etse.es.servicios.repository.FriendshipRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Transactional(readOnly = true) // DIFERENCIA ENTRE PONERLO Y NO PONERLO??
@Service
public class FriendService {

    private final FriendRequestRepository requestRepository;
    private final FriendshipRepository friendshipRepository;
    private final TrainerRepository trainerRepository;
    private final Duration requestTtl;
    private final String baseAvatarUrl;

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
                .orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado"));
        Trainer receiver = trainerRepository.findByIdAndDeletedAtIsNull(other)
                .orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado"));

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
            throw new FriendRequestConflictException("Esa persona ya te ha enviado una solicitud: acéptala");
        }

        FriendRequest saved = requestRepository.save(new FriendRequest(sender, receiver, requestTtl));
        return FriendRequestResponse.from(saved, baseAvatarUrl);
    }

    public List<FriendRequestResponse> listRequests(UUID me, FriendRequestDirection direction) {
        Instant now = Instant.now();

        List<FriendRequest> found;
        if (direction == FriendRequestDirection.IN) {
            found = requestRepository.findByReceiverIdAndExpiresAtAfter(me, now);
        } else {
            found = requestRepository.findBySenderIdAndExpiresAtAfter(me, now);
        }

        return found.stream().map(r -> FriendRequestResponse.from(r, baseAvatarUrl)).toList();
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
        requestRepository.delete(request);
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

        requestRepository.delete(request);

        }

    public List<FriendResponse> listFriends(UUID me) {
        return friendshipRepository.findAllOf(me).stream()
                .map(f -> FriendResponse.from(
                        f.getTrainer1().getId().equals(me) ? f.getTrainer2() : f.getTrainer1(),
                        f.getCreatedAt(), baseAvatarUrl))
                .toList();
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




    }
