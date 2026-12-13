package gal.usc.etse.es.servicios.exceptions;

import java.util.UUID;

// 404. También cuando la solicitud caducó o el usuario no participa en ella (no revelamos que existe).
public class FriendRequestNotFoundException extends ResourceNotFoundException {
    public FriendRequestNotFoundException(UUID requestId) {
        super("No existe la solicitud de amistad " + requestId);
    }
}
