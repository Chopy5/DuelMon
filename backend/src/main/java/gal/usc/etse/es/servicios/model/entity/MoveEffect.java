package gal.usc.etse.es.servicios.model.entity;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.enums.PrimaryStatusType;
import gal.usc.etse.es.servicios.model.enums.SideConditionType;
import gal.usc.etse.es.servicios.model.enums.StatType;
import gal.usc.etse.es.servicios.model.enums.Target;
import gal.usc.etse.es.servicios.model.enums.VolatileStatusType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

// Los efectos son records inmutables. Jackson elige el tipo según el campo "type".
@Schema(
    description =
        "Efecto secundario o especial de un movimiento (polimórfico según el campo `type`)",
    discriminatorProperty = "type",
    oneOf = {
      MoveEffect.StatChange.class,
      MoveEffect.PrimaryStatus.class,
      MoveEffect.VolatileStatus.class,
      MoveEffect.Flinch.class,
      MoveEffect.MultiHit.class,
      MoveEffect.Recoil.class,
      MoveEffect.Drain.class,
      MoveEffect.Heal.class,
      MoveEffect.FixedDamage.class,
      MoveEffect.SideCondition.class,
      MoveEffect.Ohko.class,
      MoveEffect.HighCrit.class,
      MoveEffect.Charge.class,
      MoveEffect.Recharge.class,
      MoveEffect.SelfFaint.class
    })
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    property =
        "type") // En este caso va en funcion de un "name" que le damos, pero podria ser en funcion
                // de CLASS comleta, o SIMPLE_NAME,..
@JsonSubTypes({
  @JsonSubTypes.Type(value = MoveEffect.StatChange.class, name = "stat-change"),
  @JsonSubTypes.Type(value = MoveEffect.PrimaryStatus.class, name = "primary-status"),
  @JsonSubTypes.Type(value = MoveEffect.VolatileStatus.class, name = "volatile-status"),
  @JsonSubTypes.Type(value = MoveEffect.Flinch.class, name = "flinch"),
  @JsonSubTypes.Type(value = MoveEffect.MultiHit.class, name = "multi-hit"),
  @JsonSubTypes.Type(value = MoveEffect.Recoil.class, name = "recoil"),
  @JsonSubTypes.Type(value = MoveEffect.Drain.class, name = "drain"),
  @JsonSubTypes.Type(value = MoveEffect.Heal.class, name = "heal"),
  @JsonSubTypes.Type(value = MoveEffect.FixedDamage.class, name = "fixed-damage"),
  @JsonSubTypes.Type(value = MoveEffect.SideCondition.class, name = "side-condition"),
  @JsonSubTypes.Type(value = MoveEffect.Ohko.class, name = "ohko"),
  @JsonSubTypes.Type(value = MoveEffect.HighCrit.class, name = "high-crit"),
  @JsonSubTypes.Type(value = MoveEffect.Charge.class, name = "charge"),
  @JsonSubTypes.Type(value = MoveEffect.Recharge.class, name = "recharge"),
  @JsonSubTypes.Type(value = MoveEffect.SelfFaint.class, name = "self-faint")
})
public interface MoveEffect {
  record StatChange(StatType stat, int stages, int chance, Target target) implements MoveEffect {}

  record PrimaryStatus(
      PrimaryStatusType status, int chance, @Nullable List<PokemonType> immuneTypes)
      implements MoveEffect {}

  record VolatileStatus(
      VolatileStatusType status, int chance, @Nullable List<PokemonType> immuneTypes)
      implements MoveEffect {}

  record Flinch(int chance) implements MoveEffect {}

  record MultiHit(int minHits, int maxHits) implements MoveEffect {}

  record Recoil(double fraction) implements MoveEffect {}

  record Drain(double fraction) implements MoveEffect {}

  record Heal(double fraction) implements MoveEffect {}

  record FixedDamage(String value, @Nullable List<PokemonType> immuneTypes) implements MoveEffect {}

  record SideCondition(SideConditionType condition, int duration) implements MoveEffect {}

  record Ohko(@Nullable List<PokemonType> immuneTypes) implements MoveEffect {}

  record HighCrit() implements MoveEffect {}

  record Charge() implements MoveEffect {}

  record Recharge() implements MoveEffect {}

  record SelfFaint() implements MoveEffect {}
}
