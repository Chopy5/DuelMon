package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Cuerpo de POST /friends/requests  ->  { "username": "misty" }
public record FriendInviteRequest(@NotBlank @Size(max = Trainer.USERNAME_MAX) String username) {}
