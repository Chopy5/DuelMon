package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

// Todos los campos son opcionales (null = no modificar) para soportar PATCH
public record UpdateTrainerRequest(
        @Size(min = 2, max = Trainer.USERNAME_MAX)
        String username,

        @Email
        String mail,

        @Size(min = 8, max = 100)
        String newPassword,

        String currentPassword // Requerida si se cambia contraseña o correo
) {}