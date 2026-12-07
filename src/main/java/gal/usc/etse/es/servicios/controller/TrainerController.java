package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.service.TrainerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

@RestController
@RequestMapping(V1 + "/trainers")
public class TrainerController {

    private final TrainerService trainerService;

    @Autowired
    public TrainerController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    // Ver datos propios
    @GetMapping("/me")
    public ResponseEntity<MyTrainerResponse> getMyProfile(Authentication authentication) {
        UUID currentId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(trainerService.getMyProfile(currentId));
    }

    // Modificar datos propios (PATCH)
    @PatchMapping("/me")
    public ResponseEntity<MyTrainerResponse> updateMyProfile(
            Authentication authentication,
            @RequestBody @Valid UpdateTrainerRequest request) {
        UUID currentId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(trainerService.updateProfile(currentId, request));
    }

    // Baja de cuenta propia (anonimiza)
    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteMyAccount(
            Authentication authentication,
            @RequestBody @Valid DeleteAccountRequest request) {
        UUID currentId = UUID.fromString(authentication.getName());
        trainerService.deleteTrainer(currentId, request);
        return ResponseEntity.noContent().build();
    }

    // Perfil público por UUID
    @GetMapping("/{id}")
    public ResponseEntity<PublicTrainerResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(trainerService.getTrainerById(id));
    }

    // Buscar por prefijo de nombre
    @GetMapping
    public PageResponse<TrainerSummary> search(
            @RequestParam @NotBlank @Size(min = 2, max = Trainer.USERNAME_MAX) String name,
            @PageableDefault(size = 20) Pageable pageable) {
        return trainerService.searchTrainers(name, pageable);
    }
}