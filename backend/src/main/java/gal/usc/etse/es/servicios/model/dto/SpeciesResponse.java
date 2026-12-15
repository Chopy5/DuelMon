package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Nullable;

import java.util.List;

// DTO para devolver información de un pokemon, incluyendo los sprites
@Schema(description = "Detalle completo de una especie Pokémon en la Pokédex")
public record SpeciesResponse(
        @Schema(description = "Identificador textual de la especie", example = "pikachu")
        String id,
        @Schema(description = "Número en la Pokédex Nacional", example = "25")
        int number,
        @Schema(description = "Nombre de la especie", example = "Pikachu")
        String name,
        @Schema(description = "Tipo elemental primario", example = "electric")
        PokemonType primaryType,
        @Schema(description = "Tipo elemental secundario (si tiene)", nullable = true)
        @Nullable PokemonType secondaryType,
        @Schema(description = "Estadísticas base de la especie")
        PokemonStats stats,
        @Schema(description = "Lista ordenada de identificadores de movimientos que puede aprender", example = "[\"quick-attack\", \"thunderbolt\"]")
        List<String> moves, // Metemos solo los IDs de los movimientos -> si quiere los movimientos el cliente que los pida
        @Schema(description = "URLs de sprites e icono")
        Sprite sprites,
        @Schema(description = "URLs de audio del grito")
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