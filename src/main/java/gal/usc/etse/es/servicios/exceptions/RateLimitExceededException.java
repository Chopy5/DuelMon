package gal.usc.etse.es.servicios.exceptions;

// exceptions/RateLimitExceededException.java
public class RateLimitExceededException extends RuntimeException {
    public RateLimitExceededException(long seconds) {
        super("Demasiadas peticiones, inténtalo de nuevo en " + seconds + " segundos");
    }
}