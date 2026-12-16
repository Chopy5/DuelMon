package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

// Para enviar solicitud
@Schema(description = "Petición para enviar una solicitud de amistad")
public record SendFriendRequest(
    @Schema(
            description = "UUID del entrenador al que se desea añadir como amigo",
            example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
        @NotNull(message = "El entrenador es obligatorio")
        UUID trainerId) {}
