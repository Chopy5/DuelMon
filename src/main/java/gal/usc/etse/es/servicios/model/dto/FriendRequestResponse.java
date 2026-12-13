package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.FriendRequest;

import java.time.Instant;
import java.util.UUID;

public record FriendRequestResponse(UUID id, TrainerSummary sender, TrainerSummary receiver,
                                    Instant createdAt, Instant expiresAt) {
    public static FriendRequestResponse from(FriendRequest request, String baseAvatarUrl) {
        return new FriendRequestResponse(request.getId(),
                TrainerSummary.from(request.getSender(), baseAvatarUrl),
                TrainerSummary.from(request.getReceiver(), baseAvatarUrl),
                request.getCreatedAt(), request.getExpiresAt());
    }
}
