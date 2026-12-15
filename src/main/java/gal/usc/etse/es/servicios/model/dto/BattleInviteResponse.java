package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.battle.BattleInvite;
import gal.usc.etse.es.servicios.model.enums.InviteStatus;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

// Una invitación vista desde fuera. NO incluye el equipo del retador (el rival no debe verlo antes del combate).
// battleId solo viene informado cuando status = ACCEPTED: es lo que usa el retador (por polling) para
// saber que su invitación se aceptó y a qué combate ir.
public record BattleInviteResponse(
        UUID id,
        TrainerRef sender,      // antes: from
        TrainerRef receiver,    // antes: to
        InviteStatus status,
        Instant createdAt,
        Instant expiresAt,
        @Nullable UUID battleId
) {
    public record TrainerRef(UUID id, String username) {}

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
