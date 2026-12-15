package gal.usc.etse.es.servicios.model.battle;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import gal.usc.etse.es.servicios.model.enums.PrimaryStatusType;
import gal.usc.etse.es.servicios.model.enums.SideConditionType;
import gal.usc.etse.es.servicios.model.enums.StatType;
import gal.usc.etse.es.servicios.model.enums.VolatileStatusType;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

// Lo que "pasa" en un combate es un evento inmutable. El motor SOLO produce eventos;
// el cliente reconstruye lo que ve a partir de ellos (y de la vista del combate para sus datos exactos).
//
// Los eventos públicos llevan el HP en porcentaje (como Showdown con el rival).
// El HP exacto del propio jugador sale en BattleView.
//
// @JsonTypeInfo + @JsonSubTypes: el JSON incluye "type" con un nombre en kebab-case (p. ej. "move-used"),
// igual que en MoveEffect. Si se añade un record nuevo hay que añadirlo también a @JsonSubTypes
// (lo comprueba BattleEventSubTypesTest).
@Schema(
        description = "Evento inmutable ocurrido en un combate (polimórfico según el campo `type` con el nombre del evento)",
        discriminatorProperty = "type",
        oneOf = {
                BattleEvent.BattleStarted.class,
                BattleEvent.TurnStarted.class,
                BattleEvent.BattleEnded.class,
                BattleEvent.SwitchedIn.class,
                BattleEvent.Fainted.class,
                BattleEvent.SwitchRequired.class,
                BattleEvent.MoveUsed.class,
                BattleEvent.MoveMissed.class,
                BattleEvent.MoveFailed.class,
                BattleEvent.CannotMove.class,
                BattleEvent.Charging.class,
                BattleEvent.MultiHitCount.class,
                BattleEvent.CriticalHit.class,
                BattleEvent.MoveEffectiveness.class,
                BattleEvent.Damaged.class,
                BattleEvent.Healed.class,
                BattleEvent.StatChanged.class,
                BattleEvent.StatusInflicted.class,
                BattleEvent.StatusCured.class,
                BattleEvent.VolatileStarted.class,
                BattleEvent.VolatileEnded.class,
                BattleEvent.SideConditionStarted.class,
                BattleEvent.SideConditionEnded.class
        }
)
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = BattleEvent.BattleStarted.class, name = "battle-started"),
        @JsonSubTypes.Type(value = BattleEvent.TurnStarted.class, name = "turn-started"),
        @JsonSubTypes.Type(value = BattleEvent.BattleEnded.class, name = "battle-ended"),
        @JsonSubTypes.Type(value = BattleEvent.SwitchedIn.class, name = "switched-in"),
        @JsonSubTypes.Type(value = BattleEvent.Fainted.class, name = "fainted"),
        @JsonSubTypes.Type(value = BattleEvent.SwitchRequired.class, name = "switch-required"),
        @JsonSubTypes.Type(value = BattleEvent.MoveUsed.class, name = "move-used"),
        @JsonSubTypes.Type(value = BattleEvent.MoveMissed.class, name = "move-missed"),
        @JsonSubTypes.Type(value = BattleEvent.MoveFailed.class, name = "move-failed"),
        @JsonSubTypes.Type(value = BattleEvent.CannotMove.class, name = "cannot-move"),
        @JsonSubTypes.Type(value = BattleEvent.Charging.class, name = "charging"),
        @JsonSubTypes.Type(value = BattleEvent.MultiHitCount.class, name = "multi-hit-count"),
        @JsonSubTypes.Type(value = BattleEvent.CriticalHit.class, name = "critical-hit"),
        @JsonSubTypes.Type(value = BattleEvent.MoveEffectiveness.class, name = "move-effectiveness"),
        @JsonSubTypes.Type(value = BattleEvent.Damaged.class, name = "damaged"),
        @JsonSubTypes.Type(value = BattleEvent.Healed.class, name = "healed"),
        @JsonSubTypes.Type(value = BattleEvent.StatChanged.class, name = "stat-changed"),
        @JsonSubTypes.Type(value = BattleEvent.StatusInflicted.class, name = "status-inflicted"),
        @JsonSubTypes.Type(value = BattleEvent.StatusCured.class, name = "status-cured"),
        @JsonSubTypes.Type(value = BattleEvent.VolatileStarted.class, name = "volatile-started"),
        @JsonSubTypes.Type(value = BattleEvent.VolatileEnded.class, name = "volatile-ended"),
        @JsonSubTypes.Type(value = BattleEvent.SideConditionStarted.class, name = "side-condition-started"),
        @JsonSubTypes.Type(value = BattleEvent.SideConditionEnded.class, name = "side-condition-ended")
})
public sealed interface BattleEvent {

    enum DamageCause { MOVE, RECOIL, CONFUSION, BURN, POISON, TOXIC, LEECH_SEED }
    enum HealCause { MOVE, DRAIN, LEECH_SEED }
    enum EffectivenessLevel { SUPER_EFFECTIVE, NOT_VERY_EFFECTIVE, NO_EFFECT }
    enum CannotMoveReason { SLEEP, FREEZE, PARALYSIS, FLINCH, RECHARGE }
    enum EndReason { ALL_FAINTED, FORFEIT, TIMEOUT }

    // --- Ciclo del combate ---
    record BattleStarted(UUID player1, UUID player2) implements BattleEvent {}
    record TurnStarted(int turn) implements BattleEvent {}
    record BattleEnded(@Nullable PlayerSlot winner, EndReason reason) implements BattleEvent {}

    // --- Pokémon en campo ---
    record SwitchedIn(PlayerSlot side, String speciesId, String name, int hpPercent) implements BattleEvent {}
    record Fainted(PlayerSlot side) implements BattleEvent {}
    // El bando indicado debe elegir un sustituto (fase WAITING_SWITCH)
    record SwitchRequired(PlayerSlot side) implements BattleEvent {}

    // --- Uso de movimientos ---
    record MoveUsed(PlayerSlot side, String moveId, String moveName) implements BattleEvent {}
    record MoveMissed(PlayerSlot side) implements BattleEvent {}
    record MoveFailed(PlayerSlot side) implements BattleEvent {}
    record CannotMove(PlayerSlot side, CannotMoveReason reason) implements BattleEvent {}
    record Charging(PlayerSlot side, String moveId) implements BattleEvent {}
    record MultiHitCount(int hits) implements BattleEvent {}
    record CriticalHit(PlayerSlot target) implements BattleEvent {}
    record MoveEffectiveness(PlayerSlot target, EffectivenessLevel level) implements BattleEvent {}

    // --- Cambios de HP ---
    record Damaged(PlayerSlot side, int hpPercent, DamageCause cause) implements BattleEvent {}
    record Healed(PlayerSlot side, int hpPercent, HealCause cause) implements BattleEvent {}

    // --- Estados y estadísticas ---
    // stages: variación aplicada (con signo), ya recortada a los límites -6..+6
    record StatChanged(PlayerSlot side, StatType stat, int stages) implements BattleEvent {}
    record StatusInflicted(PlayerSlot side, PrimaryStatusType status) implements BattleEvent {}
    record StatusCured(PlayerSlot side, PrimaryStatusType status) implements BattleEvent {}
    record VolatileStarted(PlayerSlot side, VolatileStatusType status) implements BattleEvent {}
    record VolatileEnded(PlayerSlot side, VolatileStatusType status) implements BattleEvent {}
    record SideConditionStarted(PlayerSlot side, SideConditionType condition) implements BattleEvent {}
    record SideConditionEnded(PlayerSlot side, SideConditionType condition) implements BattleEvent {}
}
