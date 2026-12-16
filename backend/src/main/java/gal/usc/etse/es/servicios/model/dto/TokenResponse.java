package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Par de tokens de autenticación (access JWT y refresh token)")
public record TokenResponse(
    @Schema(
            description = "Token de acceso JWT (Bearer) de corta duración",
            example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...")
        String accessToken,
    @Schema(
            description = "Token opaco de refresco para obtener nuevos access tokens",
            example = "550e8400-e29b-41d4-a716-446655440000")
        String refreshToken) {}
