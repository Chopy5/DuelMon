package gal.usc.etse.es.servicios.security;

import gal.usc.etse.es.servicios.repository.TrainerRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ActiveTrainerChecker {
    private final TrainerRepository trainerRepository;

    public ActiveTrainerChecker(TrainerRepository trainerRepository) {
        this.trainerRepository = trainerRepository;
    }

    public boolean isActive(UUID trainerId) {
        return trainerRepository.existsByIdAndDeletedAtIsNull(trainerId);
    }

}
