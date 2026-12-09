package gal.usc.etse.es.servicios.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Solicitud de refresco de token del cliente
public record RefreshRequest(
        @NotBlank(message = "El refresh token es obligatorio") @Size(max = 36) String refreshToken
) {}
