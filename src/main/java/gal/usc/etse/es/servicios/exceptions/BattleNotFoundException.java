package gal.usc.etse.es.servicios.exceptions;

import java.util.UUID;

// 404. También se usa cuando el usuario NO participa en el combate: así no revelamos que existe.
public class BattleNotFoundException extends ResourceNotFoundException {
    public BattleNotFoundException(UUID battleId) {
        super("No existe el combate " + battleId);
    }
}
