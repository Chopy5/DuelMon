package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import jakarta.validation.constraints.*;

import java.util.Locale;

public record RegisterRequest(
    @NotBlank(message = "El nombre es obligatorio")
    @Size(min = 2, max = Trainer.USERNAME_MAX, message = "El nombre debe tener entre 2 y " + Trainer.USERNAME_MAX +  " caracteres")
    @Pattern(regexp = "[A-Za-z0-9_-]+", message = "El nombre de usuario solo admite letras, números, guion y guion bajo")
    String username,

    @NotBlank(message = "El correo es obligatorio")
    @Size(min = 2, max = Trainer.EMAIL_MAX, message = "El correo debe tener entre 2 y " + Trainer.EMAIL_MAX + " caracteres")
    @Email(message = "El formato del correo no es válido")
    String mail,

    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
    String password
) {
    // Constructos sin argumentos implementado por nosotros para limpiar las entradas antes de hacer la valicación
    public RegisterRequest {
        if (username != null) {
            username = username.trim();
        }

        if (mail != null) {
            mail = mail.trim().toLowerCase(Locale.ROOT);
        }

        // Java ya asigna los valores ahora por nosotros
    }
}
