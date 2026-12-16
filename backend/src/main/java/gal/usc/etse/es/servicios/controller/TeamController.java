package gal.usc.etse.es.servicios.controller;

import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_TEAMS;

import gal.usc.etse.es.servicios.model.dto.TeamRequest;
import gal.usc.etse.es.servicios.model.dto.TeamResponse;
import gal.usc.etse.es.servicios.service.TeamBuilderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/me/teams") // ME para que sea solo del usuario
@Tag(name = TAG_TEAMS)
public class TeamController {

  private final TeamBuilderService teamBuilderService;

  public TeamController(TeamBuilderService teamBuilderService) {
    this.teamBuilderService = teamBuilderService;
  }

  @Operation(
      summary = "Listar mis equipos Pokémon",
      description = "Todos mis equipos (máximo 30), del más nuevo al más viejo.")
  @ApiResponses({@ApiResponse(responseCode = "200", description = "Lista de equipos obtenida")})
  @GetMapping(version = "1.0+")
  public ResponseEntity<List<TeamResponse>> getTeams(Authentication authentication) {
    UUID playerId = UUID.fromString(authentication.getName());
    return ResponseEntity.ok(teamBuilderService.getTeams(playerId));
  }

  @Operation(
      summary = "Obtener un equipo concreto",
      description =
          "Detalle de un equipo propio, con las estadísticas finales calculadas en el servidor.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Equipo encontrado"),
    @ApiResponse(
        responseCode = "404",
        description = "El equipo no existe o no es tuyo (`not-found`)")
  })
  @GetMapping(path = "/{teamId}", version = "1.0+")
  public ResponseEntity<TeamResponse> getTeam(
      @Parameter(description = "UUID del equipo", example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
          @PathVariable
          UUID teamId,
      Authentication authentication) {
    UUID playerId = UUID.fromString(authentication.getName());
    return ResponseEntity.ok(teamBuilderService.getTeam(playerId, teamId));
  }

  @Operation(
      summary = "Crear un equipo Pokémon",
      description =
          "Reglas: máximo 30 equipos por entrenador; de 1 a 6 Pokémon sin repetir especie; cada uno"
              + " con exactamente 4 movimientos distintos de su learnset. `speciesId` acepta el"
              + " slug o el número de la Pokédex (`pikachu` o `25`). Las estadísticas finales se"
              + " calculan en el servidor.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "Equipo creado correctamente",
        headers =
            @Header(
                name = "Location",
                description = "URI del equipo creado",
                schema = @Schema(type = "string", format = "uri"))),
    @ApiResponse(
        responseCode = "400",
        description = "Ya tienes el máximo de 30 equipos (`bad-request`) o JSON ilegible"),
    @ApiResponse(
        responseCode = "404",
        description = "Alguna especie o movimiento no existe (`not-found`)"),
    @ApiResponse(
        responseCode = "422",
        description =
            "Cuerpo no válido (`request-body-validation-error`) o el equipo incumple las reglas"
                + " (`invalid-pokemon-team`, lista en `errors`)")
  })
  @PostMapping(version = "1.0+")
  public ResponseEntity<TeamResponse> createTeam(
      Authentication authentication, @Valid @RequestBody TeamRequest request) {
    UUID playerId = UUID.fromString(authentication.getName());
    TeamResponse created = teamBuilderService.createTeam(playerId, request);
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{teamId}")
            .buildAndExpand(created.id())
            .toUri();
    return ResponseEntity.created(location).body(created);
  }

  @Operation(
      summary = "Actualizar un equipo existente",
      description =
          "Reemplazo completo (no parcial): se manda el equipo entero, con las mismas reglas que al"
              + " crearlo.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Equipo actualizado correctamente"),
    @ApiResponse(
        responseCode = "404",
        description =
            "El equipo no existe o no es tuyo, o alguna especie o movimiento no existe"
                + " (`not-found`)"),
    @ApiResponse(
        responseCode = "409",
        description =
            "Otra petición modificó el equipo a la vez y no se pudo reintentar"
                + " (`concurrent-update`)"),
    @ApiResponse(
        responseCode = "422",
        description =
            "Cuerpo no válido (`request-body-validation-error`) o el equipo incumple las reglas"
                + " (`invalid-pokemon-team`, lista en `errors`)")
  })
  @PutMapping(path = "/{teamId}", version = "1.0+")
  public ResponseEntity<TeamResponse> updateTeam(
      @Parameter(description = "UUID del equipo", example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
          @PathVariable
          UUID teamId,
      Authentication authentication,
      @Valid @RequestBody TeamRequest request) {
    UUID playerId = UUID.fromString(authentication.getName());
    return ResponseEntity.ok(teamBuilderService.updateTeam(playerId, teamId, request));
  }

  @Operation(summary = "Eliminar un equipo", description = "Borra un equipo propio.")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Equipo eliminado correctamente"),
    @ApiResponse(
        responseCode = "404",
        description = "El equipo no existe o no es tuyo (`not-found`)")
  })
  @DeleteMapping(path = "/{teamId}", version = "1.0+")
  public ResponseEntity<Void> deleteTeam(
      @Parameter(description = "UUID del equipo", example = "9c3a7c82-1e2f-4b0e-a8d3-5e7a9a1b2c3d")
          @PathVariable
          UUID teamId,
      Authentication authentication) {
    UUID playerId = UUID.fromString(authentication.getName());
    teamBuilderService.deleteTeam(playerId, teamId);
    return ResponseEntity.noContent().build();
  }
}
