package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.config.RateLimited;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.service.TrainerService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.ChronoUnit;
import java.util.UUID;

@RestController
public class MeController {

    private final TrainerService trainerService;

    @Autowired
    public MeController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    // Ver datos propios completos
    @GetMapping(path = "/me", version = "1.0+")
    public ResponseEntity<MyTrainerResponse> getMyProfile(Authentication authentication) {

        // Coge el UUID de los datos de autenticación
        UUID currentId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(trainerService.getMyProfile(currentId));
    }

    // Modificar datos propios (PATCH)
    // No usamos json-patch, porque para cambiar email o contraseña hay que comprobar la contraseña antes
    // Además al cambiar cobtraseña hay que borrar los tokens, complicado si usamos json patch
    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @PatchMapping(path = "/me", version = "1.0+")
    public ResponseEntity<MyTrainerResponse> updateMyProfile(
            Authentication authentication,
            @RequestBody @Valid UpdateTrainerRequest request) {

        // Coge el UUID de los datos de autenticación
        UUID currentId = UUID.fromString(authentication.getName());

        // Actualiza perfil
        return ResponseEntity.ok(trainerService.updateProfile(currentId, request));
    }

    // Baja de cuenta propia (anonimiza)
    @RateLimited(capacity = 5, duration = 1, unit = ChronoUnit.MINUTES)
    @PostMapping(path = "/me/delete", version = "1.0+")
    public ResponseEntity<Void> deleteMyAccount(
            Authentication authentication,
            @RequestBody @Valid DeleteAccountRequest request) {

        // Coge el UUID de los datos de autenticación
        UUID currentId = UUID.fromString(authentication.getName());

        // Borra la cuenta y devuelve 204
        trainerService.deleteTrainer(currentId, request);
        return ResponseEntity.noContent().build();
    }
}