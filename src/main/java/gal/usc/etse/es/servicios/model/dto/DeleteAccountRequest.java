package gal.usc.etse.es.servicios.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// DTO para pedir el borrado de una cuenta
public record DeleteAccountRequest (
        // Solo lleva contraseña -> el ID ya viene en el token
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres")
        String password
) { }
