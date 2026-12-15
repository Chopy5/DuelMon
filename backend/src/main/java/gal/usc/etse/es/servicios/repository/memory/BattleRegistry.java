package gal.usc.etse.es.servicios.repository.memory;

import gal.usc.etse.es.servicios.exception.BattleNotFoundException;
import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattleSession;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

// Combates en curso, en memoria. Solo guarda y busca; no sabe nada de reglas.
// OJO: los combates terminados se quedan aquí (el otro jugador debe poder leer los últimos eventos).
// La limpieza de combates terminados la hace BattleService.cleanup() cada minuto.
@Component
public class BattleRegistry {

    private final ConcurrentMap<UUID, BattleSession> battles = new ConcurrentHashMap<>();

    public void register(BattleSession session) {
        battles.put(session.getId(), session);
    }

    public BattleSession get(UUID battleId) {
        BattleSession session = battles.get(battleId);
        if (session == null) throw new BattleNotFoundException(battleId);
        return session;
    }

    public void remove(UUID battleId) {
        battles.remove(battleId);
    }

    // Devuelve batallas activas para un jugador con Id
    public List<BattleSession> activeOf(UUID playerId) {
        return battles.values().stream()
                .filter(s -> s.getPhase() != BattlePhase.FINISHED)
                .filter(s -> s.involves(playerId))
                .toList();
    }

    public List<BattleSession> all() { return List.copyOf(battles.values()); }
}
