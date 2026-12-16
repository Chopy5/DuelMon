package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

// DTO para pokemon en búsqueda resumida
@Schema(description = "Resumen de una especie Pokémon en listados de la Pokédex")
public record SpeciesSummary(
    @Schema(description = "Identificador textual de la especie", example = "pikachu") String id,
    @Schema(description = "Número en la Pokédex Nacional", example = "25") int number,
    @Schema(description = "Nombre de la especie", example = "Pikachu") String name,
    @Schema(description = "Tipo elemental primario", example = "electric") PokemonType primaryType,
    @Schema(description = "Tipo elemental secundario (si tiene)", example = "null", nullable = true)
        @Nullable PokemonType secondaryType,
    @Schema(description = "Estadísticas base de la especie") PokemonStats stats,
    @Schema(description = "Suma total de estadísticas base (BST)", example = "320")
        int baseStatTotal,
    @Schema(description = "URLs de los sprites e icono") Sprite sprites

    // No devuelve los movimientos, esos se piden desde otro endpoint
    ) {
  public static SpeciesSummary from(Species s, String spriteBase) {
    return new SpeciesSummary(
        s.getId(),
        s.getNumber(),
        s.getName(),
        s.getPrimaryType(),
        s.getSecondaryType(),
        s.getStats(),
        s.getStats().total(),
        Sprite.from(spriteBase, s.getNumber()));
  }
}
