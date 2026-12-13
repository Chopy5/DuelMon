package gal.usc.etse.es.servicios.exceptions;

// 404. Si ya tenéis una excepción equivalente para entrenadores, borrad esta y usad la vuestra.
public class TrainerNotFoundException extends ResourceNotFoundException {
    public TrainerNotFoundException(String identifier) {
        super("No existe el entrenador " + identifier);
    }
}
