package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Información de una amistad consolidada")
public record FriendResponse(
        @Schema(description = "Resumen del entrenador amigo")
        TrainerSummary trainer,
        @Schema(description = "Fecha y hora desde la que son amigos (UTC)", example = "2026-04-02T14:30:00Z")
        Instant since
) {
    public static FriendResponse from(Trainer friend, Instant since, String baseAvatarUrl) {
        return new FriendResponse(TrainerSummary.from(friend, baseAvatarUrl), since);
    }
}
