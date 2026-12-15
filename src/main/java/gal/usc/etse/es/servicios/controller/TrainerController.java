package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.ratelimit.RateLimited;
import gal.usc.etse.es.servicios.service.TrainerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_TRAINERS;

@RestController
@RequestMapping("/trainers")
@Tag(name = TAG_TRAINERS)
public class TrainerController {

    private final TrainerService trainerService;

    @Autowired
    public TrainerController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    // Perfil público por UUID -> solo devuelve datos públicos
    @Operation(
            summary = "Obtener perfil público por UUID",
            description = "Datos públicos de otro entrenador: sin correo ni monedas."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Perfil público obtenido"),
            @ApiResponse(responseCode = "404", description = "No existe o la cuenta está borrada (`not-found`)")
    })
    @GetMapping(path = "/{id}", version = "1.0+")
    public ResponseEntity<PublicTrainerResponse> getById(
            @Parameter(description = "UUID del entrenador", example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
            @PathVariable UUID id) {
        return ResponseEntity.ok(trainerService.getTrainerById(id));
    }

    // Búsqueda EXACTA por nombre de usuario -> devuelve un único resumen (404 si no existe)
    // Sirve para URLs con nombre en el front: el front resuelve el nombre a id y luego trabaja siempre con el id
   //  @RateLimited(capacity = 20, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Buscar entrenador por nombre exacto",
            description = "Búsqueda **exacta** sin distinguir mayúsculas. Sirve para URLs con nombre en el front: se resuelve el nombre a su id y a partir de ahí se trabaja siempre con el id (los nombres se pueden cambiar). Sin límite de peticiones."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Entrenador encontrado"),
            @ApiResponse(responseCode = "404", description = "No existe ningún entrenador activo con ese nombre (`not-found`)"),
            @ApiResponse(responseCode = "422", description = "Nombre en blanco o de más de 50 caracteres (`query-validation-error`, `invalidParams.username`)")
    })
    @GetMapping(path = "/by-username/{username}", version = "1.0+")
    public ResponseEntity<TrainerSummary> getByUsername(
            @Parameter(description = "Nombre de usuario exacto", example = "ash_ketchum")
            @PathVariable @NotBlank @Size(max = Trainer.USERNAME_MAX) String username) {
        return ResponseEntity.ok(trainerService.getSummaryByUsername(username));
    }

    // Buscar por prefijo de nombre -> solo devuelve resumen (summary)
    // Solo permitimos buscar en 1 página fija, así que solo pedimos el nombre
    @RateLimited(capacity = 20, duration = 1, unit = ChronoUnit.MINUTES)
    @Operation(
            summary = "Buscar entrenadores por prefijo de nombre",
            description = "Búsqueda por **prefijo** sin distinguir mayúsculas. Devuelve como mucho 20 resultados, en orden alfabético y sin paginar. Si no hay coincidencias devuelve una lista vacía (no 404)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resultados de búsqueda (posiblemente vacíos)"),
            @ApiResponse(responseCode = "400", description = "Falta el parámetro `name` (`http-error`)"),
            @ApiResponse(responseCode = "422", description = "`name` en blanco, con menos de 2 o más de 50 caracteres (`query-validation-error`, `invalidParams.name`)")
    })
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<TrainerSummary>> search(
            @Parameter(description = "Prefijo del nombre de usuario (entre 2 y 50 caracteres)", example = "ash")
            @RequestParam @NotBlank @Size(min = 2, max = Trainer.USERNAME_MAX) String name
    ) {
        return ResponseEntity.ok(trainerService.searchTrainers(name));
    }
}