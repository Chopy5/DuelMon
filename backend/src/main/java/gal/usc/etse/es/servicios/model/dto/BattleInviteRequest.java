package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

// Cuerpo de POST /me/battle-invites
//   { "trainerId": "...", "teamId": "..." }
// trainerId: el entrenador al que se invita (el id sale de su perfil o de la búsqueda).
// teamId: equipo con el que el retador quiere combatir (tiene que ser suyo).
@Schema(description = "Datos para enviar una invitación de combate a otro entrenador")
public record BattleInviteRequest(
    @Schema(
            description = "UUID del entrenador rival al que se invita",
            example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
        @NotNull(message = "El entrenador al que invitas es obligatorio")
        UUID trainerId,
    @Schema(
            description = "UUID del equipo propio con el que se desea combatir",
            example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
        @NotNull(message = "El equipo es obligatorio")
        UUID teamId) {}
