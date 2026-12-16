package gal.usc.etse.es.servicios.model.event;

import gal.usc.etse.es.servicios.model.enums.BattleMode;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// Evento de Spring que BattleService publica UNA vez cuando un combate termina.
// winnerId = null -> empate. Lo escucha FriendshipService (marcador cara a cara) y mañana el
// historial.
public record BattleFinishedEvent(
    UUID battleId, BattleMode mode, UUID player1, UUID player2, @Nullable UUID winnerId) {}
