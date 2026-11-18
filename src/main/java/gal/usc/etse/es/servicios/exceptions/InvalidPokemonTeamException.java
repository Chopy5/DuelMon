package gal.usc.etse.es.servicios.exceptions;

import java.util.List;

public class InvalidPokemonTeamException extends RuntimeException {

    private final List<String> errors;

    public InvalidPokemonTeamException(List<String> errors) {
        super("Pokemon team validation failed with " + errors.size() + " error(s).");
        this.errors = List.copyOf(errors);
    }
}

