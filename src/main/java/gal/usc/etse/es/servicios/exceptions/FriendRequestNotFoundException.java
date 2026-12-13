package gal.usc.etse.es.servicios.exceptions;

import java.util.UUID;

public class FriendRequestNotFoundException extends ResourceNotFoundException {
    public FriendRequestNotFoundException(UUID requestId) {
        super("No existe la solicitud " + requestId);
    }
}