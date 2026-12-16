package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Solicitud de refresco de token del cliente
@Schema(description = "Solicitud con el refresh token para renovar sesión o cerrar sesión")
public record RefreshRequest(
    @Schema(
            description = "Token de refresco emitido previamente en el login o último refresh",
            example = "550e8400-e29b-41d4-a716-446655440000",
            maxLength = 36)
        @NotBlank(message = "El refresh token es obligatorio")
        @Size(max = 36)
        String refreshToken) {}
