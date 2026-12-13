package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;


import java.time.Instant;
import java.util.List;
import java.util.UUID;

// DTO para respuesta de entrenador para el propio usuario
public record MyTrainerResponse(
        UUID id,
        String username,
        String mail,
        int coins,
        Instant registeredAt,
        List<TrainerStatResponse> stats,
        AvatarResponse avatar
) {
    public static MyTrainerResponse from(Trainer trainer, String baseAvatarUrl) {

        // Pasamos a resposta todas as estadísticas do usuario
        List<TrainerStatResponse> stats = trainer.getStats().values().stream()
                .map(TrainerStatResponse::from)
                .toList();

        return new MyTrainerResponse(
                trainer.getId(), trainer.getUsername(), trainer.getMail(),
                trainer.getCoins(), trainer.getRegisteredAt(), stats,
                AvatarResponse.from(baseAvatarUrl, trainer.getAvatar().getId()));
    }
}
