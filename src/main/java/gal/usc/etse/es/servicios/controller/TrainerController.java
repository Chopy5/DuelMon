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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

@RestController
@RequestMapping("/api/v1/trainers")
public class TrainerController {
    private final TrainerService trainerService;

    @Autowired //No se necesita si hay un solo constructor pero bueno
    public TrainerController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    // Funcionalidad de registro
    @PostMapping("/register")
    public ResponseEntity<MyTrainerResponse> registerTrainer(
        @RequestBody @Valid RegisterRequest request) {
        MyTrainerResponse created = this.trainerService.register(request);

        // Location apunta al perfil del nuevo entrenador: /api/trainers/{id}
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().fromCurrentContextPath().path(V1 + "/trainers/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    // Perfil público por UUID
    @GetMapping("/{id}")
    public ResponseEntity<PublicTrainerResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(trainerService.getTrainerById(id));
    }

    /*
    // GET para URL con UUID -> me
    @GetMapping("/me")
    public ResponseEntity<MyTainerResponse> getById() {
        return ResponseEntity.ok(trainerService.getTrainerById(id));
    }
    */


    // GET para buscar por prefijo
    @GetMapping("")
    public PageResponse<TrainerSummary> search(
            @RequestParam @NotBlank @Size(min = 2, max = Trainer.USERNAME_MAX) String name,
            @PageableDefault(size = 20) Pageable pageable) {    // Página única fija a 20 -> que no pueda ver todos los usuarios, solo unos pocos
        return trainerService.searchTrainers(name, pageable);
    }

    // Baja de la cuenta (anonimiza). Pide la contraseña como confirmación
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestBody @Valid DeleteAccountRequest request) {
        trainerService.deleteTrainer(id, request);

        return ResponseEntity.noContent().build();
    }

    /*
    Usuarios:
    REGISTRO Y LOGIN (usamos verbos?? -> sí, es una excepción aceptada)
            -POST /api/v1/auth/register (crea los pokemon iniciales) (sino POST /users)
            -POST /api/v1/auth/login (sino POST /api/v1/auth/sessions)
        -POST /api/v1/auth/logout (sino DELETE /api/v1/auth/sessions/current)
    VER DATOS
        -GET /api/v1/users/me
        -PATCH /api/v1/users/me (cambiar datos)
        -GET /api/v1/users?name= (para buscar por nombre y así averiguar el id)
            -GET /api/v1/users/{userId} (ver datos reducidos de otros usuarios)


    Amigos:
    AMIGOS
        -GET    /api/v1/users/me/friends
        -PATCH /friend-requests/{id} status=accepted (acepta solicitud)
        -DELETE /api/v1/users/me/friends/{userId}

    SOLICITUDES:
            -POST   /api/v1/users/me/friend-requests {userId}
        -GET    /api/v1/users/me/friend-requests  direction in/out
        -DELETE /api/v1/users/me/friend-requests/{requestId} (rechaza o cancela, según quién lo llame)
        */


    /*
        @GetMapping("/me")
    public ResponseEntity<TrainerResponse> getCurrentTrainer(Authentication authentication) {
        // 1. Obtenemos el identificador del usuario autenticado
        // (por lo general, authentication.getName() devuelve el email o el username con el que hizo login)
        String currentEmail = authentication.getName();

        // 2. Buscamos en la base de datos la información de ese entrenador
        TrainerResponse trainerResponse = this.trainerService.getTrainerByEmail(currentEmail);

        // 3. Devolvemos sus datos de perfil (con sus estadísticas, monedas, etc.)
        return ResponseEntity.ok(this.userService.getTrainerById);
    }
     */

}


// NADA DE PATCH?????
