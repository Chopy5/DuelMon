package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import org.jspecify.annotations.Nullable;

// DTO para pokemon en búsqueda resumida
public record SpeciesSummary(
    String id,
    int number,
    String name,
    PokemonType primaryType,
    @Nullable PokemonType secondaryType,
    PokemonStats stats,
    int baseStatTotal,
    Sprite sprites

    // No devuelve los movimientos, esos se piden desde otro endpoint
) {
    public static SpeciesSummary from(Species s, String spriteBase) {
        return new SpeciesSummary(s.getId(), s.getNumber(), s.getName(),
                s.getPrimaryType(), s.getSecondaryType(), s.getStats(), s.getStats().total(),
                Sprite.from(spriteBase, s.getNumber()));
    }

}
