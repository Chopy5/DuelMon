package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

// DTO para respuesta de información pública de entrenadores
public record PublicTrainerResponse (
    UUID id,
    String username,
    Instant registeredAt,
    List<TrainerStatResponse> stats
) {
    public static PublicTrainerResponse from(Trainer trainer) {
        // Pasamos a resposta todas as estadísticas do usuario
        List<TrainerStatResponse> stats = trainer.getStats().values().stream()
                .map(TrainerStatResponse::from)
                .toList();

        return new PublicTrainerResponse(
                trainer.getId(), trainer.getUsername(), trainer.getRegisteredAt(), stats);
    }

}
