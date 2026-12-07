package gal.usc.etse.es.servicios.model.dto;

import jakarta.validation.constraints.NotBlank;

// DTO para pedir el borrado de una cuenta
public record DeleteAccountRequest (
        // Solo lleva contraseña -> el ID ya viene en la ruta
        @NotBlank(message = "La contraseña es obligatoria")
        String password
) { }
