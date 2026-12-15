package gal.usc.etse.es.servicios.exception;

public class PokemonNotFoundException extends ResourceNotFoundException {
    public PokemonNotFoundException(String message) {
        super(message);
    }
}
