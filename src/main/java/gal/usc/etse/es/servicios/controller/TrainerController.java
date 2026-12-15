package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.service.TrainerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.ChronoUnit;
import java.util.UUID;

@RestController
@RequestMapping("/trainers")
public class TrainerController {

    private final TrainerService trainerService;

    @Autowired
    public TrainerController(TrainerService trainerService) {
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
    @DeleteMapping(path = "/me", version = "1.0+")
    public ResponseEntity<Void> deleteMyAccount(
            Authentication authentication,
            @RequestBody @Valid DeleteAccountRequest request) {

        // Coge el UUID de los datos de autenticación
        UUID currentId = UUID.fromString(authentication.getName());

        // Borra la cuenta y devuelve 204
        trainerService.deleteTrainer(currentId, request);
        return ResponseEntity.noContent().build();
    }

    // Perfil público por UUID -> solo devuelve datos públicos
    @GetMapping(path = "/{id}", version = "1.0+")
    public ResponseEntity<PublicTrainerResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(trainerService.getTrainerById(id));
    }

    // Búsqueda EXACTA por nombre de usuario -> devuelve un único resumen (404 si no existe)
    // Sirve para URLs con nombre en el front: el front resuelve el nombre a id y luego trabaja siempre con el id
   //  @RateLimited(capacity = 20, duration = 1, unit = ChronoUnit.MINUTES)
    @GetMapping(path = "/by-username/{username}", version = "1.0+")
    public ResponseEntity<TrainerSummary> getByUsername(
            @PathVariable @NotBlank @Size(max = Trainer.USERNAME_MAX) String username) {
        return ResponseEntity.ok(trainerService.getSummaryByUsername(username));
    }

    // Buscar por prefijo de nombre -> solo devuelve resumen (summary)
    // Solo permitimos buscar en 1 página fija, así que solo pedimos el nombre
    @GetMapping(version = "1.0+")
    public ResponseEntity<PageResponse<TrainerSummary>> search(
            @RequestParam @NotBlank @Size(min = 2, max = Trainer.USERNAME_MAX) String name
    ) {
        return ResponseEntity.ok(trainerService.searchTrainers(name));
    }
}