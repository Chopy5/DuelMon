package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.entity.TrainerStat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

// DTO para respuesta de entrenador para el propio usuario
@Schema(description = "Perfil privado completo del entrenador autenticado")
public record MyTrainerResponse(
        @Schema(description = "Identificador UUID del entrenador", example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
        UUID id,
        @Schema(description = "Nombre de usuario", example = "ash_ketchum")
        String username,
        @Schema(description = "Correo electrónico", example = "ash@duelmon.gg")
        String mail,
        @Schema(description = "Monedas acumuladas", example = "100")
        int coins,
        @Schema(description = "Fecha y hora de registro (UTC)", example = "2026-04-01T10:15:30Z")
        Instant registeredAt,
        @Schema(description = "Estadísticas por modo de combate")
        List<TrainerStatResponse> stats,
        @Schema(description = "Avatar seleccionado")
        AvatarResponse avatar
) {
    public static MyTrainerResponse from(Trainer trainer, String baseAvatarUrl) {

        // Pasamos a resposta todas as estadísticas do usuario
        List<TrainerStatResponse> stats = trainer.getStats().values().stream()
                .sorted(Comparator.comparing(TrainerStat::getMode)) // Siempre en el mismo orden
                .map(TrainerStatResponse::from)
                .toList();

        return new MyTrainerResponse(
                trainer.getId(), trainer.getUsername(), trainer.getMail(),
                trainer.getCoins(), trainer.getRegisteredAt(), stats,
                AvatarResponse.from(baseAvatarUrl, trainer.getAvatar().getId()));
    }
}
