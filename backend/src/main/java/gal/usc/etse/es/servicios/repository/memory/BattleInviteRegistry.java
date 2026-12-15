package gal.usc.etse.es.servicios.repository.memory;

import gal.usc.etse.es.servicios.exception.BattleInviteNotFoundException;
import gal.usc.etse.es.servicios.model.battle.BattleInvite;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

// Invitaciones en memoria. Solo guarda y busca; las reglas viven en MatchingService.
@Component
public class BattleInviteRegistry {

    private final ConcurrentMap<UUID, BattleInvite> invites = new ConcurrentHashMap<>();

    public void put(BattleInvite invite) {
        invites.put(invite.getId(), invite);
    }

    public BattleInvite get(UUID inviteId) {
        BattleInvite invite = invites.get(inviteId);
        if (invite == null) throw new BattleInviteNotFoundException(inviteId);
        return invite;
    }

    // Copia (se puede recorrer sin miedo a cambios concurrentes)
    public List<BattleInvite> all() {
        return List.copyOf(invites.values());
    }

    // Borra lo que caducó antes de "cutoff" (sea cual sea su estado), para que la memoria no crezca para siempre
    public void purge(Instant cutoff) {
        invites.values().removeIf(invite -> invite.getExpiresAt().isBefore(cutoff));
    }

    // Cancela todas las invitaciones que tiene un usuario
    public void cancelAllOf(UUID trainerId, Instant now) {
        for (BattleInvite invite : all()) {
            if (invite.involves(trainerId)) invite.cancel(now);
        }
    }
}
