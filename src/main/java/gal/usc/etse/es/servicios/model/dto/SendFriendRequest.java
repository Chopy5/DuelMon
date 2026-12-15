package gal.usc.etse.es.servicios.model.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

// Para enviar solicitud
public record SendFriendRequest(@NotNull(message = "El entrenador es obligatorio") UUID trainerId) {}
