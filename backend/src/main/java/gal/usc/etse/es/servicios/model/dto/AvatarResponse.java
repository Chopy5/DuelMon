package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Información de un avatar de entrenador")
public record AvatarResponse(
        @Schema(description = "Identificador único del avatar", example = "red")
        String id,
        @Schema(description = "URL pública de la imagen del avatar", example = "http://localhost:8080/avatars/red.png")
        String url
) {
    // Metodo para generar la URL de un avatar
    private static String buildAvatarUrl(String baseUrl, String avatarId) {
        return baseUrl + "/" + avatarId + ".png";
    }

    public static AvatarResponse from(String baseUrl, String avatarId) {
        String avatarUrl = buildAvatarUrl(baseUrl, avatarId);
        return new AvatarResponse(avatarId, avatarUrl);
    }
}
