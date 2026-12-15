package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// DTO para pedir el borrado de una cuenta
@Schema(description = "Confirmación de contraseña para dar de baja y anonimizar la cuenta propia")
public record DeleteAccountRequest (
        // Solo lleva contraseña -> el ID ya viene en el token
        @Schema(description = "Contraseña actual de la cuenta", example = "Pikachu123!", maxLength = 72)
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres")
        String password
) { }
