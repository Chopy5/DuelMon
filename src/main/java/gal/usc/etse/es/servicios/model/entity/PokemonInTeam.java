package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.dto.SpeciesResponse;

import java.util.List;

public class PokemonInTeam {

    private SpeciesResponse pokemonData;
    private PokemonStats finalStats;
    private List<PokemonMovement> pokemonMovements;

    public PokemonInTeam(SpeciesResponse pokemonData, List<PokemonMovement> pokemonMovements) {

    }

    public void validatePokemon(){

    }

    public void calculateFinalStats(){

    }

}
