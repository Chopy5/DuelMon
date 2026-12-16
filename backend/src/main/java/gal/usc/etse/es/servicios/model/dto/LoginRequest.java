package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Credenciales para iniciar sesión")
public record LoginRequest(
    @Schema(
            description = "Nombre de usuario o correo electrónico",
            example = "ash_ketchum",
            maxLength = Trainer.EMAIL_MAX)
        @NotBlank(message = "El usuario o correo es obligatorio")
        @Size(
            max = Trainer.EMAIL_MAX,
            message = "El usuario o correo no puede superar " + Trainer.EMAIL_MAX + " caracteres")
        String identifier, // Permite iniciar sesión con email o username
    @Schema(description = "Contraseña del entrenador", example = "Pikachu123!", maxLength = 72)
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres")
        String password) {}
