package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.FriendRequest;

import java.time.Instant;
import java.util.UUID;

public record FriendRequestResponse(UUID id, TrainerSummary sender, TrainerSummary receiver,
                                    Instant createdAt, Instant expiresAt) {
    public static FriendRequestResponse from(FriendRequest r, String baseAvatarUrl) {
        return new FriendRequestResponse(r.getId(),
                TrainerSummary.from(r.getSender(), baseAvatarUrl),
                TrainerSummary.from(r.getReceiver(), baseAvatarUrl),
                r.getCreatedAt(), r.getExpiresAt());
    }
}
