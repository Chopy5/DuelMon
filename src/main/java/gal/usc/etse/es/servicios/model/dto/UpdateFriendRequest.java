package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.enums.FriendRequestStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

// Pasar request a cierto status
@Schema(description = "Actualización del estado de una solicitud de amistad")
public record UpdateFriendRequest(
        @Schema(description = "Nuevo estado (actualmente solo se admite `accepted`)", example = "accepted")
        @NotNull FriendRequestStatus status
) {
}
