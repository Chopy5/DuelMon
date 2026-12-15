package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.MoveEffect;
import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.enums.Target;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

// SIN validation que no es un DTO de entrada ni entity
@NullMarked
@Schema(description = "Información completa de un movimiento Pokémon")
public record MoveResponse(
        @Schema(description = "Identificador único del movimiento", example = "thunderbolt")
        String id,
        @Schema(description = "Nombre del movimiento", example = "Thunderbolt")
        String name,
        @Schema(description = "Tipo elemental del movimiento", example = "electric")
        PokemonType type,
        @Schema(description = "Categoría del movimiento (physical, special o status)", example = "special")
        MoveClass category,
        @Schema(description = "Potencia base (null en movimientos de estado o daño fijo)", example = "90", nullable = true)
        @Nullable Integer power,
        @Schema(description = "Precisión en porcentaje (null si nunca falla)", example = "100", nullable = true)
        @Nullable Integer accuracy,
        @Schema(description = "Puntos de poder máximos (PP)", example = "15")
        int pp,
        @Schema(description = "Prioridad del movimiento en el turno", example = "0")
        int priority,
        @Schema(description = "Objetivo del movimiento", example = "foe")
        Target target,
        @Schema(description = "Lista de efectos adicionales del movimiento")
        List<MoveEffect> effects
) {
    // Método factoría para mapear directamente desde la entidad JPA sin necesidad de una clase Mapper externa
    public static MoveResponse from(Move entity) {
        return new MoveResponse(
                entity.getId(),
                entity.getName(),
                entity.getType(),
                entity.getCategory(),
                entity.getPower(),
                entity.getAccuracy(),
                entity.getPp(),
                entity.getPriority(),
                entity.getTarget(),
                entity.getEffects()
        );
    }
}