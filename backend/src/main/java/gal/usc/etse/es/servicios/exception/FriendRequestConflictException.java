package gal.usc.etse.es.servicios.exception;

public class FriendRequestConflictException extends DuplicateResourceException {
    public FriendRequestConflictException(String message) {
        super(message);
    }
}
