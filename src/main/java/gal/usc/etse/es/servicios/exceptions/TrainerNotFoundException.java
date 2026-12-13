package gal.usc.etse.es.servicios.exceptions;

import java.util.UUID;

// 404. Si ya tenéis una excepción equivalente para entrenadores, borrad esta y usad la vuestra.
public class TrainerNotFoundException extends ResourceNotFoundException {
    public TrainerNotFoundException(UUID trainerId) {
        super("No existe el entrenador con id: " + trainerId);
    }

    public TrainerNotFoundException(String username) {
        super("No existe el entrenador con nombre de usuario: " + username);
    }
}
