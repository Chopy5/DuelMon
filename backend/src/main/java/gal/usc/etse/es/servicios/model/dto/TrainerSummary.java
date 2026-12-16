package gal.usc.etse.es.servicios.model.dto;

import static gal.usc.etse.es.servicios.model.entity.Trainer.DELETED_NAME;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

// DTO con solo el nombre e id del entrenador -> para mostrar en listas de búsqueda
@Schema(description = "Resumen público de un entrenador para listados, búsquedas y amistades")
public record TrainerSummary(
    @Schema(
            description = "Identificador UUID del entrenador",
            example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
        UUID id,
    @Schema(
            description = "Nombre de usuario (o 'Usuario eliminado' si la cuenta fue dada de baja)",
            example = "ash_ketchum")
        String username,
    @Schema(description = "Avatar del entrenador") AvatarResponse avatar) {
  public static TrainerSummary from(Trainer trainer, String baseAvatarUrl) {

    // Cogemos nombre si existe, sino, eliminado
    String name = trainer.isDeleted() ? DELETED_NAME : trainer.getUsername();

    return new TrainerSummary(
        trainer.getId(), name, AvatarResponse.from(baseAvatarUrl, trainer.getAvatar().getId()));
  }
}
