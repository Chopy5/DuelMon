package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

// Cuerpo de POST /me/battle-invites
//   { "trainerId": "...", "teamId": "..." }
// trainerId: el entrenador al que se invita (el id sale de su perfil o de la búsqueda).
// teamId: equipo con el que el retador quiere combatir (tiene que ser suyo).
public record BattleInviteRequest(
        @NotNull(message = "El entrenador al que invitas es obligatorio") UUID trainerId,
        @NotNull(message = "El equipo es obligatorio") UUID teamId
) {}
