package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;

import java.util.UUID;

// DTO con solo el nombre e id del entrenador -> para mostrar en listas de búsqueda
public record TrainerSummary (UUID id, String username) {
    public static TrainerSummary from(Trainer trainer) {
        return new TrainerSummary(trainer.getId(), trainer.getUsername());
    }
}
