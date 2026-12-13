package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.entity.TrainerStat;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static gal.usc.etse.es.servicios.model.entity.Trainer.DELETED_NAME;

// DTO para respuesta de información pública de entrenadores
public record PublicTrainerResponse (
    UUID id,
    String username,
    Instant registeredAt,
    List<TrainerStatResponse> stats,
    AvatarResponse avatar
) {
    public static PublicTrainerResponse from(Trainer trainer, String baseAvatarUrl) {
        // Pasamos a resposta todas as estadísticas do usuario
        List<TrainerStatResponse> stats = trainer.getStats().values().stream()
                .sorted(Comparator.comparing(TrainerStat::getMode))
                .map(TrainerStatResponse::from)
                .toList();

        // Cogemos nombre si existe, sino, eliminado
        String name = trainer.isDeleted() ? DELETED_NAME : trainer.getUsername();

        return new PublicTrainerResponse(
                trainer.getId(), name, trainer.getRegisteredAt(), stats,
                AvatarResponse.from(baseAvatarUrl, trainer.getAvatar().getId()));
    }

}
