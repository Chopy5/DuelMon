package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.battle.BattleInvite;
import gal.usc.etse.es.servicios.model.enums.InviteStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

// Una invitación vista desde fuera. NO incluye el equipo del retador (el rival no debe verlo antes del combate).
// battleId solo viene informado cuando status = ACCEPTED: es lo que usa el retador (por polling) para
// saber que su invitación se aceptó y a qué combate ir.
@Schema(description = "Estado de una invitación de combate")
public record BattleInviteResponse(
        @Schema(description = "UUID de la invitación", example = "b4f2d9a1-3c6e-4f8a-9b10-abcdef123456")
        UUID id,
        @Schema(description = "Entrenador que envió el reto")
        TrainerRef sender,      // antes: from
        @Schema(description = "Entrenador retado")
        TrainerRef receiver,    // antes: to
        @Schema(description = "Estado actual de la invitación", example = "pending")
        InviteStatus status,
        @Schema(description = "Fecha y hora de creación (UTC)", example = "2026-04-02T15:00:00Z")
        Instant createdAt,
        @Schema(description = "Fecha y hora de expiración (UTC)", example = "2026-04-02T15:05:00Z")
        Instant expiresAt,
        @Schema(description = "UUID del combate generado (solo presente cuando `status` es `accepted`)", nullable = true)
        @Nullable UUID battleId
) {
    @Schema(description = "Referencia mínima a un entrenador participante en una invitación")
    public record TrainerRef(
            @Schema(description = "UUID del entrenador", example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
            UUID id,
            @Schema(description = "Nombre de usuario", example = "ash_ketchum")
            String username
    ) {}

    public static BattleInviteResponse from(BattleInvite invite) {
        return new BattleInviteResponse(
                invite.getId(),
                new TrainerRef(invite.getSenderId(), invite.getSenderUsername()),
                new TrainerRef(invite.getTargetId(), invite.getTargetUsername()),
                invite.getStatus(),
                invite.getCreatedAt(),
                invite.getExpiresAt(),
                invite.getBattleId());
    }
}
