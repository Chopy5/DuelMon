package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.dto.PokemonResponse;
import lombok.Getter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Getter
public class PokemonInTeam {

    private final PokemonData pokemonData;
    private PokemonStats finalStats;
    private List<PokemonMovement> pokemonMovements;

    public PokemonInTeam(PokemonData pokemonData, List<PokemonMovement> pokemonMovements) {
        // Invariante técnica: fallo de programación si es null
        if (pokemonData == null) {
            throw new IllegalArgumentException("PokemonData cannot be null");
        }
        this.pokemonData = pokemonData;
        this.pokemonMovements = (pokemonMovements != null) ? new ArrayList<>(pokemonMovements) : new ArrayList<>();
        this.finalStats = calculateFinalStats();
    }

    void validate(List<String> errors) {
        String name = pokemonData.getName();

        if (pokemonMovements.size() != 4) {
            errors.add(name + " doesn't have four moves. (Every Pokémon must have four moves.)");
        }

        Set<MovementData> uniqueMoves = new HashSet<>();
        Set<MovementData> learnset = pokemonData.getLearnset();

        for (PokemonMovement movement : pokemonMovements) {
            if (movement == null) {
                errors.add(name + " has an empty move slot.");
                continue;
            }

            // Delega al nivel hoja
            movement.validate(errors, name);

            MovementData moveData = movement.getMovementData();
            if (!uniqueMoves.add(moveData)) {
                errors.add(name + " has duplicate move: " + moveData.getName() + ".");
            }
            if (!learnset.contains(moveData)) {
                errors.add(name + " can't learn " + moveData.getName() + ".");
            }
        }
    }

    public PokemonStats calculateFinalStats() {
        return pokemonData.getStats();
    }
}
