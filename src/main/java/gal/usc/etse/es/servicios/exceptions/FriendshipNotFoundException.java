package gal.usc.etse.es.servicios.exceptions;

import java.util.UUID;

public class FriendshipNotFoundException extends ResourceNotFoundException {
    public FriendshipNotFoundException(UUID friendId) {
        super("No eres amigo del entrenador " + friendId);
    }
}
