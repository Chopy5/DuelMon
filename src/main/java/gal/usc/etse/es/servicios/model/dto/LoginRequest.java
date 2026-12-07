package gal.usc.etse.es.servicios.model.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "El usuario o correo es obligatorio")
        String identifier, // Permite iniciar sesión con email o username

        @NotBlank(message = "La contraseña es obligatoria")
        String password
) {}