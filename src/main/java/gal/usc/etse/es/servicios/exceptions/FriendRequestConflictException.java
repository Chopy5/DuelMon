package gal.usc.etse.es.servicios.exceptions;

public class FriendRequestConflictException extends DuplicateResourceException {
    public FriendRequestConflictException(String message) {
        super(message);
    }
}
