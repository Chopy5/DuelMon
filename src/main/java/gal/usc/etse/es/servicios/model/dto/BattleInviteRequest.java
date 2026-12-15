package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

// Cuerpo de POST /battle-invites
//   { "username": "ash", "teamId": "..." }
// teamId: equipo con el que el retador quiere combatir (tiene que ser suyo).
public record BattleInviteRequest(
        @NotBlank(message = "El nombre del entrenador es obligatorio")
        @Size(max = Trainer.USERNAME_MAX, message = "El nombre del entrenador es demasiado largo") String username,
        @NotNull(message = "El equipo es obligatorio") UUID teamId
) {}
