package gal.usc.etse.es.servicios.model.battle;

import gal.usc.etse.es.servicios.model.entity.PokemonInTeam;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.enums.SideConditionType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Un bando del combate: el jugador, su equipo de combate, quién está en campo,
// las pantallas de su lado y la acción que ya ha enviado en este turno (si la ha enviado).
public class BattleSide {

    private final UUID playerId;
    private final List<BattlePokemon> team;
    private int activeIndex = 0;                      // el líder es el primero del equipo
    private final Map<SideConditionType, Integer> conditions = new EnumMap<>(SideConditionType.class); // turnos restantes
    private @Nullable BattleAction pendingAction;

    private BattleSide(UUID playerId, List<BattlePokemon> team) {
        this.playerId = playerId;
        this.team = team;
    }

    public static BattleSide from(UUID playerId, PokemonTeam team) {
        List<BattlePokemon> members = new ArrayList<>();
        for (PokemonInTeam member : team.getPokemonList()) {
            members.add(BattlePokemon.from(member));
        }
        return new BattleSide(playerId, List.copyOf(members));
    }

    public UUID getPlayerId() { return playerId; }
    public List<BattlePokemon> getTeam() { return team; }
    public int getActiveIndex() { return activeIndex; }
    public void setActiveIndex(int activeIndex) { this.activeIndex = activeIndex; }
    public BattlePokemon getActive() { return team.get(activeIndex); }

    // Mapa VIVO (el motor añade/quita pantallas y descuenta turnos). No exponer tal cual al exterior.
    public Map<SideConditionType, Integer> getConditions() { return conditions; }

    public @Nullable BattleAction getPendingAction() { return pendingAction; }
    public void setPendingAction(@Nullable BattleAction pendingAction) { this.pendingAction = pendingAction; }
    public void clearPendingAction() { this.pendingAction = null; }

    public int aliveCount() {
        int alive = 0;
        for (BattlePokemon p : team) {
            if (!p.isFainted()) alive++;
        }
        return alive;
    }

    public boolean isDefeated() { return aliveCount() == 0; }

    // ¿Hay algún Pokémon vivo distinto del activo?
    public boolean hasAliveBench() {
        for (int i = 0; i < team.size(); i++) {
            if (i != activeIndex && !team.get(i).isFainted()) return true;
        }
        return false;
    }

    public boolean canSwitchTo(int index) {
        return index >= 0 && index < team.size() && index != activeIndex && !team.get(index).isFainted();
    }

    // El activo está cargando o recargando: su acción de este turno es forzosa y no se pide al jugador
    public boolean isActionLocked() {
        BattlePokemon active = getActive();
        return !active.isFainted() && (active.isMustRecharge() || active.isCharging());
    }
}
