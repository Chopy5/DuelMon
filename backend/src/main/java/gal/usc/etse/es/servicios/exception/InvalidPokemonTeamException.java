package gal.usc.etse.es.servicios.exception;

import java.util.List;
import lombok.Getter;

@Getter
public class InvalidPokemonTeamException extends RuntimeException {

  private final List<String> errors;

  public InvalidPokemonTeamException(List<String> errors) {
    super("Pokemon team validation failed with " + errors.size() + " error(s).");
    this.errors = List.copyOf(errors);
  }
}
