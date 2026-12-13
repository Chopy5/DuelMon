package gal.usc.etse.es.servicios.exceptions;

import java.util.UUID;

// 404. También se usa cuando el usuario no participa en la invitación: no revelamos que existe.
public class BattleInviteNotFoundException extends ResourceNotFoundException {
    public BattleInviteNotFoundException(UUID inviteId) {
        super("No existe la invitación " + inviteId);
    }
}
