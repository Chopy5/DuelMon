package gal.usc.etse.es.servicios.exceptions;

// 404. También cuando la solicitud caducó o el usuario no participa en ella (no revelamos que existe).
public class FriendRequestNotFoundException extends ResourceNotFoundException {
    public FriendRequestNotFoundException(Long requestId) {
        super("No existe la solicitud de amistad " + requestId);
    }
}
