package gal.usc.etse.es.servicios.model.battle;

import gal.usc.etse.es.servicios.model.enums.InviteStatus;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

// Invitación de combate entre dos entrenadores. Objeto de dominio puro (vive en memoria, sin JPA):
// una invitación dura minutos y no tiene valor como histórico (el histórico son los combates).
//
// La caducidad es "perezosa": nadie la marca en segundo plano; se aplica la primera vez
// que alguien consulta la invitación pasada su hora de caducidad (refresh / statusAt).
//
// Los métodos que leen o cambian el estado son synchronized; MatchingService además bloquea la invitación
// entera cuando necesita varias operaciones seguidas (p. ej. aceptar = comprobar + crear combate + marcar).
public class BattleInvite {

    private final UUID id;
    private final UUID senderId;
    private final String senderUsername;
    private final UUID targetId;
    private final String targetUsername;
    private final UUID senderTeamId;       // equipo del retador: solo lo conoce el servidor (no se expone al rival)
    private final Instant createdAt;
    private final Instant expiresAt;

    private InviteStatus status = InviteStatus.PENDING;
    private @Nullable UUID battleId;

    public BattleInvite(UUID id, UUID senderId, String senderUsername, UUID targetId, String targetUsername,
                        UUID senderTeamId, Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.senderId = senderId;
        this.senderUsername = senderUsername;
        this.targetId = targetId;
        this.targetUsername = targetUsername;
        this.senderTeamId = senderTeamId;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    // ---- inmutables ----
    public UUID getId() { return id; }
    public UUID getSenderId() { return senderId; }
    public String getSenderUsername() { return senderUsername; }
    public UUID getTargetId() { return targetId; }
    public String getTargetUsername() { return targetUsername; }
    public UUID getSenderTeamId() { return senderTeamId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }

    public boolean involves(UUID trainerId) {
        return senderId.equals(trainerId) || targetId.equals(trainerId);
    }

    // ---- estado ----
    public synchronized InviteStatus getStatus() { return status; }
    public synchronized @Nullable UUID getBattleId() { return battleId; }

    // Aplica la caducidad si toca y devuelve el estado actual
    public synchronized InviteStatus statusAt(Instant now) {
        if (status == InviteStatus.PENDING && !now.isBefore(expiresAt)) {
            status = InviteStatus.EXPIRED;
        }
        return status;
    }

    public boolean isPendingAt(Instant now) {
        return statusAt(now) == InviteStatus.PENDING;
    }

    // Las transiciones solo salen de PENDING; devuelven false si ya no se podía (el servicio decide el error)
    public synchronized boolean accept(UUID battleId, Instant now) {
        if (!isPendingAt(now)) return false;
        this.status = InviteStatus.ACCEPTED;
        this.battleId = battleId;
        return true;
    }

    public synchronized boolean decline(Instant now) {
        if (!isPendingAt(now)) return false;
        this.status = InviteStatus.DECLINED;
        return true;
    }

    public synchronized boolean cancel(Instant now) {
        if (!isPendingAt(now)) return false;
        this.status = InviteStatus.CANCELLED;
        return true;
    }
}
