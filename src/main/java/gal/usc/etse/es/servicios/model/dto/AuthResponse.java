package gal.usc.etse.es.servicios.model.dto;

public record AuthResponse(
        String token,
        String tokenType,
        MyTrainerResponse trainer
) {
    public static AuthResponse of(String token, MyTrainerResponse trainer) {
        return new AuthResponse(token, "Bearer", trainer);
    }
}
