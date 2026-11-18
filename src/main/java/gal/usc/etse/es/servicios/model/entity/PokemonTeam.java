package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.exceptions.InvalidPokemonTeamException;
import gal.usc.etse.es.servicios.model.dto.PokemonResponse;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PokemonTeam {

    private List<PokemonInTeam> pokemonList;

    public PokemonTeam(List<PokemonInTeam> pokemonList) { // throws OqueseaException
        this.pokemonList = (pokemonList != null) ? new ArrayList<>(pokemonList) : new ArrayList<>();
    }

    // Podería definirse nalgún outro sitio, se desexamos validar noutro lugar centralizado (buscar cheaters?)

    public void validate() throws InvalidPokemonTeamException {
        List<String> errors = new ArrayList<>();

        if (pokemonList.isEmpty()) {
            errors.add("The team must have at least 1 Pokémon.");
        } else if (pokemonList.size() > 6) {
            errors.add("You can't have more than 6 Pokémon in your team.");
        }

        Set<PokemonData> includedSpecies = new HashSet<>();

        for (PokemonInTeam pokemon : pokemonList) {
            if (pokemon == null) {
                errors.add("Team contains an empty Pokémon slot.");
                continue; // Evita NullPointerException y sigue revisando el resto del equipo
            }

            PokemonData species = pokemon.getPokemonData();
            if (!includedSpecies.add(species)) {
                errors.add(species.getName() + " has already been included. (You can't have two Pokémon of the same species.)");
            }

            // Delega al siguiente nivel pasando la misma lista
            pokemon.validate(errors);
        }

        if (!errors.isEmpty()) {
            throw new InvalidPokemonTeamException(errors);
        }
    }
}
