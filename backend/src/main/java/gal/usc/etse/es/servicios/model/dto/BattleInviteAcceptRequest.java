package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

// Cuerpo de POST /battle-invites/{id}/accept
//   { "teamId": "..." }  -> equipo con el que el invitado acepta combatir (tiene que ser suyo)
@Schema(description = "Equipo seleccionado para aceptar una invitación de combate")
public record BattleInviteAcceptRequest(
    @Schema(
            description = "UUID del equipo propio con el que se acepta el combate",
            example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
        @NotNull(message = "El equipo es obligatorio")
        UUID teamId) {}
