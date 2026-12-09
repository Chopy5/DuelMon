package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

// Todos los campos son opcionales (null = no modificar) para soportar PATCH
public record UpdateTrainerRequest(

        // AQuI NO PONEMOS NotNull porque todo es opcional, no como el registro

        @Size(min = 2, max = Trainer.USERNAME_MAX, message = "El nombre debe tener entre 2 y " + Trainer.USERNAME_MAX +  " caracteres")
        @Pattern(regexp = "[A-Za-z0-9_-]+", message = "El nombre de usuario solo admite letras, números, guion y guion bajo")
        String username,


        @Size(min = 2, max = Trainer.EMAIL_MAX, message = "El correo debe tener entre 2 y " + Trainer.EMAIL_MAX + " caracteres")
        @Email(message = "El formato del correo no es válido")
        String mail,

        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
        String newPassword,

        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres")
        String currentPassword // Requerida si se cambia contraseña o correo
) {
        // Constructos sin argumentos implementado por nosotros para limpiar las entradas antes de hacer la valicación
        public UpdateTrainerRequest {
                if (username != null) {
                        username = username.trim();
                }

                if (mail != null) {
                        mail = mail.trim().toLowerCase(Locale.ROOT);
                }

                // Java ya asigna los valores ahora por nosotros
        }
}