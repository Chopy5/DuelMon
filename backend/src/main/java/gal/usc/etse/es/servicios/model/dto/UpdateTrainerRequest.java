package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Avatar;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

// Todos los campos son opcionales (null = no modificar) para soportar PATCH
@Schema(
    description =
        "Campos opcionales para actualizar el perfil del entrenador (los campos nulos no se"
            + " modifican)")
public record UpdateTrainerRequest(

    // AQuI NO PONEMOS NotNull porque todo es opcional, no como el registro

    @Schema(
            description = "Nuevo nombre de usuario",
            example = "misty_waterflower",
            nullable = true,
            minLength = 2,
            maxLength = Trainer.USERNAME_MAX)
        @Size(
            min = 2,
            max = Trainer.USERNAME_MAX,
            message = "El nombre debe tener entre 2 y " + Trainer.USERNAME_MAX + " caracteres")
        @Pattern(
            regexp = "[A-Za-z0-9_-]+",
            message = "El nombre de usuario solo admite letras, números, guion y guion bajo")
        @Nullable String username,
    @Schema(
            description = "Nuevo correo electrónico (requiere `currentPassword`)",
            example = "misty@duelmon.gg",
            nullable = true,
            minLength = 2,
            maxLength = Trainer.EMAIL_MAX)
        @Size(
            min = 2,
            max = Trainer.EMAIL_MAX,
            message = "El correo debe tener entre 2 y " + Trainer.EMAIL_MAX + " caracteres")
        @Email(message = "El formato del correo no es válido")
        @Nullable String mail,
    @Schema(
            description =
                "Nueva contraseña (requiere `currentPassword`; invalida refresh tokens existentes)",
            example = "Starmie456!",
            nullable = true,
            minLength = 8,
            maxLength = 72)
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
        @Pattern(
            regexp = "(?s).*\\S.*",
            message =
                "La nueva contraseña no puede estar en blanco") // Para detectar contraseñas blank
        // en la validación
        @Nullable String newPassword,
    @Schema(
            description =
                "Contraseña actual (obligatoria cuando se modifica `mail` o `newPassword`)",
            example = "Pikachu123!",
            nullable = true,
            maxLength = 72)
        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres")
        @Nullable String currentPassword, // Requerida si se cambia contraseña o correo
    @Schema(
            description = "Identificador del nuevo avatar elegido del catálogo",
            example = "misty",
            nullable = true,
            minLength = 1,
            maxLength = Avatar.ID_MAX_LEN)
        @Pattern(
            regexp = "[a-z0-9_-]+",
            message = "El avatar solo admite minúsculas, números, guion y guion bajo")
        @Size(
            min = 1,
            max = Avatar.ID_MAX_LEN,
            message = "El avatar debe tener entre 1 y " + Avatar.ID_MAX_LEN + " caracteres")
        @Nullable String avatar) {
  // Constructos compacto implementado por nosotros para limpiar las entradas antes de hacer la
  // valicación
  public UpdateTrainerRequest {
    if (username != null) {
      username = username.trim();
    }

    if (mail != null) {
      mail = mail.trim().toLowerCase(Locale.ROOT);
    }

    if (avatar != null) {
      avatar = avatar.trim().toLowerCase(Locale.ROOT);
    }
  }
}
