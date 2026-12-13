package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.enums.FriendRequestStatus;
import jakarta.validation.constraints.NotNull;

// Pasar request a cierto status
public record UpdateFriendRequest(@NotNull FriendRequestStatus status) {
}
