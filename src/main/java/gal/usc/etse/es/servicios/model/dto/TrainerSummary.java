package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;

import java.util.UUID;

import static gal.usc.etse.es.servicios.model.entity.Trainer.DELETED_NAME;

// DTO con solo el nombre e id del entrenador -> para mostrar en listas de búsqueda
public record TrainerSummary (UUID id, String username, AvatarResponse avatar) {
    public static TrainerSummary from(Trainer trainer,String baseAvatarUrl) {

        // Cogemos nombre si existe, sino, eliminado
        String name = trainer.isDeleted() ? DELETED_NAME : trainer.getUsername();

        return new TrainerSummary(trainer.getId(), name,
                AvatarResponse.from(baseAvatarUrl, trainer.getAvatar().getId()));
    }
}
