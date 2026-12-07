package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.MovementData;
import gal.usc.etse.es.servicios.model.entity.PokemonData;
import gal.usc.etse.es.servicios.model.entity.PokemonInTeam;
import gal.usc.etse.es.servicios.model.entity.PokemonMovement;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TeamResponse(
        UUID id,
        UUID ownerId,
        String name,
        Instant createdAt,
        Instant updatedAt,
        List<TeamPokemonResponse> pokemon
) {
    public record TeamPokemonResponse(
            String speciesId,
            int number,
            String name,
            PokemonType primaryType,
            @Nullable PokemonType secondaryType,
            PokemonStats baseStats,
            PokemonStats finalStats,
            Sprite sprites,
            Cry cries,
            List<TeamMoveResponse> moves
    ) {
        public static TeamPokemonResponse from(PokemonInTeam member, String baseSpriteUrl, String baseCryUrl) {
            PokemonData species = member.getPokemonData();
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

    public record TeamMoveResponse(
            String id,
            String name,
            PokemonType type,
            MoveClass category,
            @Nullable Integer power,
            @Nullable Integer accuracy,
            int pp,
            int priority
    ) {
        public static TeamMoveResponse from(PokemonMovement movement) {
            MovementData data = movement.getMovementData();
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
