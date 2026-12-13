package gal.usc.etse.es.servicios.model.dto;

public record AvatarResponse(
        String id, String url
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
