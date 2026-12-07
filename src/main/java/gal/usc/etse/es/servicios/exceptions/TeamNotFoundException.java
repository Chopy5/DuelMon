package gal.usc.etse.es.servicios.exceptions;

import java.util.UUID;

// 404. También se usa cuando el equipo pertenece a otro jugador: así no revelamos que existe.
public class TeamNotFoundException extends ResourceNotFoundException {
    public TeamNotFoundException(UUID teamId) {
        super("No existe el equipo " + teamId);
    }
}
