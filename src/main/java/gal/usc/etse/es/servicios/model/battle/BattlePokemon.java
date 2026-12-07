package gal.usc.etse.es.servicios.model.battle;

import gal.usc.etse.es.servicios.model.entity.PokemonData;
import gal.usc.etse.es.servicios.model.entity.PokemonInTeam;
import gal.usc.etse.es.servicios.model.entity.PokemonMovement;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.enums.PrimaryStatusType;
import gal.usc.etse.es.servicios.model.enums.StatType;
import gal.usc.etse.es.servicios.model.enums.VolatileStatusType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Un Pokémon "en combate": copia MUTABLE creada a partir de PokemonInTeam al empezar.
// Así el equipo del usuario nunca se modifica (HP, PP, estados...) y cada combate empieza limpio.
// Es solo estado + operaciones básicas coherentes; las REGLAS (daño, orden, efectos) viven en BattleEngine.
public class BattlePokemon {

    public static final int MAX_STAGE = 6;

    private final PokemonData species;
    private final PokemonStats stats;           // stats finales del Pokémon (sin niveles de combate)
    private final List<PokemonMovement> moves;  // copias nuevas: PP completos

    private int currentHp;

    // Estado primario (solo uno a la vez). statusCounter lo interpreta el motor
    // (turnos de sueño restantes, contador de Toxic...)
    private @Nullable PrimaryStatusType status;
    private int statusCounter;

    // Niveles -6..+6 (HP no tiene). Si no está en el mapa, vale 0
    private final Map<StatType, Integer> stages = new EnumMap<>(StatType.class);

    // Estados volátiles: desaparecen al salir del campo
    private final Set<VolatileStatusType> volatileStatuses = EnumSet.noneOf(VolatileStatusType.class);
    private int confusionTurns;

    // Estado "de este turno" / bloqueos
    private boolean flinched;
    private boolean mustRecharge;
    private int chargingMoveSlot = -1;          // -1 = no está cargando ningún movimiento

    private BattlePokemon(PokemonData species, PokemonStats stats, List<PokemonMovement> moves) {
        this.species = species;
        this.stats = stats;
        this.moves = moves;
        this.currentHp = stats.hp();
    }

    public static BattlePokemon from(PokemonInTeam member) {
        List<PokemonMovement> freshMoves = new ArrayList<>();
        for (PokemonMovement m : member.getPokemonMovements()) {
            freshMoves.add(new PokemonMovement(m.getMovementData())); // PP completos
        }
        return new BattlePokemon(member.getPokemonData(), member.getFinalStats(), List.copyOf(freshMoves));
    }

    // ---- Datos ----
    public PokemonData getSpecies() { return species; }
    public PokemonStats getStats() { return stats; }
    public List<PokemonMovement> getMoves() { return moves; }
    public int getMaxHp() { return stats.hp(); }
    public int getCurrentHp() { return currentHp; }
    public boolean isFainted() { return currentHp <= 0; }

    public List<PokemonType> getTypes() {
        PokemonType secondary = species.getSecondaryType();
        return secondary == null
                ? List.of(species.getPrimaryType())
                : List.of(species.getPrimaryType(), secondary);
    }

    // Porcentaje para mostrar: nunca 0 si sigue vivo, nunca 100 si le falta algo
    public int getHpPercent() {
        if (currentHp <= 0) return 0;
        int pct = Math.round(100f * currentHp / getMaxHp());
        if (pct == 0) return 1;
        return (pct == 100 && currentHp < getMaxHp()) ? 99 : pct;
    }

    // ---- HP: devuelven la cantidad REAL aplicada (recortada) ----
    public int applyDamage(int amount) {
        int real = Math.min(Math.max(amount, 0), currentHp);
        currentHp -= real;
        return real;
    }

    public int heal(int amount) {
        int real = Math.min(Math.max(amount, 0), getMaxHp() - currentHp);
        currentHp += real;
        return real;
    }

    // ---- Niveles de estadística ----
    public int getStage(StatType stat) {
        return stages.getOrDefault(stat, 0);
    }

    // Devuelve la variación REAL aplicada (0 si ya estaba en el límite)
    public int changeStage(StatType stat, int delta) {
        if (stat == StatType.HP) {
            throw new IllegalArgumentException("HP no tiene niveles de modificación");
        }
        int old = getStage(stat);
        int now = Math.max(-MAX_STAGE, Math.min(MAX_STAGE, old + delta));
        stages.put(stat, now);
        return now - old;
    }

    public Map<StatType, Integer> getStages() { return Collections.unmodifiableMap(stages); }

    // ---- Estados ----
    public @Nullable PrimaryStatusType getStatus() { return status; }
    public void setStatus(@Nullable PrimaryStatusType status) { this.status = status; }
    public int getStatusCounter() { return statusCounter; }
    public void setStatusCounter(int statusCounter) { this.statusCounter = statusCounter; }

    public Set<VolatileStatusType> getVolatileStatuses() { return Collections.unmodifiableSet(volatileStatuses); }
    public boolean hasVolatile(VolatileStatusType type) { return volatileStatuses.contains(type); }
    public void addVolatile(VolatileStatusType type) { volatileStatuses.add(type); }
    public void removeVolatile(VolatileStatusType type) { volatileStatuses.remove(type); }
    public int getConfusionTurns() { return confusionTurns; }
    public void setConfusionTurns(int confusionTurns) { this.confusionTurns = confusionTurns; }

    public boolean isFlinched() { return flinched; }
    public void setFlinched(boolean flinched) { this.flinched = flinched; }
    public boolean isMustRecharge() { return mustRecharge; }
    public void setMustRecharge(boolean mustRecharge) { this.mustRecharge = mustRecharge; }
    public int getChargingMoveSlot() { return chargingMoveSlot; }
    public void setChargingMoveSlot(int chargingMoveSlot) { this.chargingMoveSlot = chargingMoveSlot; }
    public boolean isCharging() { return chargingMoveSlot >= 0; }

    // Al retirarlo del campo: se pierde todo lo "volátil". El estado primario se mantiene.
    public void onSwitchOut() {
        stages.clear();
        volatileStatuses.clear();
        confusionTurns = 0;
        flinched = false;
        mustRecharge = false;
        chargingMoveSlot = -1;
    }
}
