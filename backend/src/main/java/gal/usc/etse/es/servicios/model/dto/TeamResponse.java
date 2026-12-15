package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.entity.PokemonInTeam;
import gal.usc.etse.es.servicios.model.entity.PokemonMovement;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Equipo Pokémon guardado por un entrenador")
public record TeamResponse(
        @Schema(description = "Identificador UUID del equipo", example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
        UUID id,
        @Schema(description = "UUID del entrenador propietario", example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
        UUID ownerId,
        @Schema(description = "Nombre del equipo", example = "Equipo Kanto")
        String name,
        @Schema(description = "Fecha de creación (UTC)", example = "2026-04-02T12:00:00Z")
        Instant createdAt,
        @Schema(description = "Fecha de última actualización (UTC)", example = "2026-04-02T12:30:00Z")
        Instant updatedAt,
        @Schema(description = "Miembros del equipo")
        List<TeamPokemonResponse> pokemon
) {
    @Schema(description = "Detalle de un Pokémon perteneciente a un equipo")
    public record TeamPokemonResponse(
            @Schema(description = "Identificador de la especie", example = "pikachu")
            String speciesId,
            @Schema(description = "Número en la Pokédex Nacional", example = "25")
            int number,
            @Schema(description = "Nombre de la especie", example = "Pikachu")
            String name,
            @Schema(description = "Tipo elemental primario", example = "electric")
            PokemonType primaryType,
            @Schema(description = "Tipo elemental secundario (si tiene)", nullable = true)
            @Nullable PokemonType secondaryType,
            @Schema(description = "Estadísticas base de la especie")
            PokemonStats baseStats,
            @Schema(description = "Estadísticas finales calculadas para combate")
            PokemonStats finalStats,
            @Schema(description = "URLs de sprites e icono")
            Sprite sprites,
            @Schema(description = "URLs de audio del grito")
            Cry cries,
            @Schema(description = "Movimientos asignados al Pokémon")
            List<TeamMoveResponse> moves
    ) {
        public static TeamPokemonResponse from(PokemonInTeam member, String baseSpriteUrl, String baseCryUrl) {
            Species species = member.getPokemonData();
            List<TeamMoveResponse> moves = member.getPokemonMovements().stream()
                    .map(TeamMoveResponse::from)
                    .toList();

            return new TeamPokemonResponse(
                    species.getId(),
                    species.getNumber(),
                    species.getName(),
                    species.getPrimaryType(),
                    species.getSecondaryType(),
                    species.getStats(),
                    member.getFinalStats(),
                    Sprite.from(baseSpriteUrl, species.getNumber()),
                    Cry.from(baseCryUrl, species.getNumber()),
                    moves
            );
        }
    }

    @Schema(description = "Movimiento asignado a un Pokémon del equipo")
    public record TeamMoveResponse(
            @Schema(description = "Identificador del movimiento", example = "thunderbolt")
            String id,
            @Schema(description = "Nombre del movimiento", example = "Thunderbolt")
            String name,
            @Schema(description = "Tipo elemental", example = "electric")
            PokemonType type,
            @Schema(description = "Categoría", example = "special")
            MoveClass category,
            @Schema(description = "Potencia base", example = "90", nullable = true)
            @Nullable Integer power,
            @Schema(description = "Precisión en porcentaje", example = "100", nullable = true)
            @Nullable Integer accuracy,
            @Schema(description = "PP base", example = "15")
            int pp,
            @Schema(description = "Prioridad", example = "0")
            int priority
    ) {
        public static TeamMoveResponse from(PokemonMovement movement) {
            Move data = movement.getMovementData();
            return new TeamMoveResponse(
                    data.getId(),
                    data.getName(),
                    data.getType(),
                    data.getCategory(),
                    data.getPower(),
                    data.getAccuracy(),
                    data.getPp(),
                    data.getPriority()
            );
        }
    }

    public static TeamResponse from(PokemonTeam team, String baseSpriteUrl, String baseCryUrl) {
        List<TeamPokemonResponse> members = team.getPokemonList().stream()
                .map(member -> TeamPokemonResponse.from(member, baseSpriteUrl, baseCryUrl))
                .toList();

        return new TeamResponse(
                team.getId(),
                team.getOwnerId(),
                team.getName(),
                team.getCreatedAt(),
                team.getUpdatedAt(),
                members
        );
    }
}
