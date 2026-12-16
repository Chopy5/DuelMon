package gal.usc.etse.es.servicios.model.dto;

import static gal.usc.etse.es.servicios.model.entity.Trainer.DELETED_NAME;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.entity.TrainerStat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

// DTO para respuesta de información pública de entrenadores
@Schema(description = "Perfil público de un entrenador")
public record PublicTrainerResponse(
    @Schema(
            description = "Identificador UUID del entrenador",
            example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
        UUID id,
    @Schema(
            description = "Nombre de usuario (o 'Usuario eliminado' si fue dado de baja)",
            example = "ash_ketchum")
        String username,
    @Schema(description = "Fecha y hora de registro (UTC)", example = "2026-04-01T10:15:30Z")
        Instant registeredAt,
    @Schema(description = "Estadísticas por modo de combate") List<TrainerStatResponse> stats,
    @Schema(description = "Avatar seleccionado") AvatarResponse avatar) {
  public static PublicTrainerResponse from(Trainer trainer, String baseAvatarUrl) {
    // Pasamos a resposta todas as estadísticas do usuario
    List<TrainerStatResponse> stats =
        trainer.getStats().values().stream()
            .sorted(Comparator.comparing(TrainerStat::getMode))
            .map(TrainerStatResponse::from)
            .toList();

    // Cogemos nombre si existe, sino, eliminado
    String name = trainer.isDeleted() ? DELETED_NAME : trainer.getUsername();

    return new PublicTrainerResponse(
        trainer.getId(),
        name,
        trainer.getRegisteredAt(),
        stats,
        AvatarResponse.from(baseAvatarUrl, trainer.getAvatar().getId()));
  }
}
