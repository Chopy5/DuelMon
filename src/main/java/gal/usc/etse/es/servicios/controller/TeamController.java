package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.TeamRequest;
import gal.usc.etse.es.servicios.model.dto.TeamResponse;
import gal.usc.etse.es.servicios.service.TeamBuilderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/me/teams") // ME para que sea solo del usuario
@Tag(name = "Equipos")
@SecurityRequirement(name = "bearerAuth")
public class TeamController {


    private final TeamBuilderService teamBuilderService;

    public TeamController(TeamBuilderService teamBuilderService) {
        this.teamBuilderService = teamBuilderService;
    }

    @Operation(
            summary = "Listar mis equipos Pokémon",
            description = "Devuelve todos los equipos creados por el entrenador autenticado ordenados por fecha de creación."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Lista de equipos obtenida"),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<TeamResponse>> getTeams(Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(teamBuilderService.getTeams(playerId));
    }

    @Operation(
            summary = "Obtener un equipo concreto",
            description = "Devuelve el detalle de un equipo propiedad del entrenador autenticado."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Equipo encontrado"),
            @ApiResponse(responseCode = "400", description = "UUID de equipo inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Equipo no encontrado o no pertenece al entrenador",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/{teamId}", version = "1.0+")
    public ResponseEntity<TeamResponse> getTeam(
            @Parameter(description = "UUID del equipo", example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
            @PathVariable UUID teamId,
            Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(teamBuilderService.getTeam(playerId, teamId));
    }

    @Operation(
            summary = "Crear un equipo Pokémon",
            description = "Crea y valida un nuevo equipo (máximo 30 equipos por entrenador, hasta 6 Pokémon y 4 movimientos aprendibles por especie)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Equipo creado correctamente",
                    headers = @Header(name = "Location", description = "URI del equipo creado", schema = @Schema(type = "string", format = "uri"))),
            @ApiResponse(responseCode = "400", description = "JSON malformado o límite máximo de equipos alcanzado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Equipo o restricciones de Pokémon/movimientos inválidos",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(version = "1.0+")
    public ResponseEntity<TeamResponse> createTeam(Authentication authentication,
                                                   @Valid @RequestBody TeamRequest request) {
        UUID playerId = UUID.fromString(authentication.getName());
        TeamResponse created = teamBuilderService.createTeam(playerId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{teamId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(
            summary = "Actualizar un equipo existente",
            description = "Reemplaza el nombre y la composición completa de un equipo propio tras validar especies y movimientos."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Equipo actualizado correctamente"),
            @ApiResponse(responseCode = "400", description = "JSON malformado o UUID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Equipo no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Conflicto de concurrencia al actualizar",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Equipo o restricciones de Pokémon/movimientos inválidos",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping(path = "/{teamId}", version = "1.0+")
    public ResponseEntity<TeamResponse> updateTeam(
            @Parameter(description = "UUID del equipo", example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
            @PathVariable UUID teamId,
            Authentication authentication,
            @Valid @RequestBody TeamRequest request) {
        UUID playerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(teamBuilderService.updateTeam(playerId, teamId, request));
    }

    @Operation(
            summary = "Eliminar un equipo",
            description = "Elimina definitivamente un equipo propiedad del entrenador autenticado."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Equipo eliminado correctamente"),
            @ApiResponse(responseCode = "400", description = "UUID de equipo inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Equipo no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping(path = "/{teamId}", version = "1.0+")
    public ResponseEntity<Void> deleteTeam(
            @Parameter(description = "UUID del equipo", example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
            @PathVariable UUID teamId,
            Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        teamBuilderService.deleteTeam(playerId, teamId);
        return ResponseEntity.noContent().build();
    }
}
