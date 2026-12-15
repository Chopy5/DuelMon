package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.config.RateLimited;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.service.TrainerService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/trainers")
public class TrainerController {

    private final TrainerService trainerService;

    @Autowired
    public TrainerController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    // Perfil público por UUID -> solo devuelve datos públicos
    @GetMapping(path = "/{trainerId}", version = "1.0+")
    public ResponseEntity<PublicTrainerResponse> getTrainer(@PathVariable UUID trainerId) {
        return ResponseEntity.ok(trainerService.getTrainerById(trainerId));
    }

    // Buscar por prefijo de nombre -> solo devuelve resumen (summary)
    // Solo permitimos buscar en 1 página fija, así que solo pedimos el nombre
    @RateLimited(capacity = 20, duration = 1, unit = ChronoUnit.MINUTES)
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<TrainerSummary>> search(
            @RequestParam @NotBlank @Size(min = 2, max = Trainer.USERNAME_MAX) String name
    ) {
        return ResponseEntity.ok(trainerService.searchTrainers(name));
    }
}