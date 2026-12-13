package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import jakarta.annotation.Nullable;

import java.util.List;

// DTO para devolver información de un pokemon, incluyendo los sprites
public record SpeciesResponse(
        String id,
        int number,
        String name,
        PokemonType primaryType,
        @Nullable PokemonType secondaryType,
        PokemonStats stats,
        List<String> moves, // Metemos solo los IDs de los movimientos -> si quiere los movimientos el cliente que los pida
        Sprite sprites,
        Cry cries
) {
    public static SpeciesResponse from(Species entity, String spriteUrl, String cryUrl) {

        // Pasamos solo los IDs de los movimientos, no la tabla completa
        List<String> moveIds = entity.getLearnset().stream()
                .map(Move::getId)
                .sorted()
                .toList();

        return new SpeciesResponse(
                entity.getId(),
                entity.getNumber(),
                entity.getName(),
                entity.getPrimaryType(),
                entity.getSecondaryType(),
                entity.getStats(),
                moveIds,
                Sprite.from(spriteUrl,entity.getNumber()),
                Cry.from(cryUrl, entity.getNumber())
        );
    }
}