package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.FriendRequest;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Solicitud de amistad pendiente entre dos entrenadores")
public record FriendRequestResponse(
        @Schema(description = "Identificador UUID de la solicitud", example = "a3f1c8e2-4b5d-4c9a-8e21-123456789abc")
        UUID id,
        @Schema(description = "Entrenador que envió la solicitud")
        TrainerSummary sender,
        @Schema(description = "Entrenador destinatario de la solicitud")
        TrainerSummary receiver,
        @Schema(description = "Fecha y hora de creación (UTC)", example = "2026-04-02T14:00:00Z")
        Instant createdAt,
        @Schema(description = "Fecha y hora de expiración automática (UTC)", example = "2026-04-09T14:00:00Z")
        Instant expiresAt
) {
    public static FriendRequestResponse from(FriendRequest request, String baseAvatarUrl) {
        return new FriendRequestResponse(request.getId(),
                TrainerSummary.from(request.getSender(), baseAvatarUrl),
                TrainerSummary.from(request.getReceiver(), baseAvatarUrl),
                request.getCreatedAt(), request.getExpiresAt());
    }
}
