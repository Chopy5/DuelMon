package gal.usc.etse.es.servicios.model.dto;

import java.time.Instant;
import java.util.UUID;

public record FriendRequestResponse(Long id, TrainerRef from, TrainerRef to, Instant createdAt, Instant expiresAt) {
    public record TrainerRef(UUID id, String username) {}
}
