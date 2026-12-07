package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.TeamRequest;
import gal.usc.etse.es.servicios.model.dto.TeamResponse;
import gal.usc.etse.es.servicios.service.TeamBuilderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

// TEMPORAL: sin autenticación todavía, el jugador se identifica con la cabecera X-Player-Id, igual que BattleController.
// Cuando haya JWT, se sustituye ese parámetro por el usuario autenticado.
@RestController
@RequestMapping("/api/v1/teams")
public class TeamController {

    private static final String PLAYER_HEADER = "X-Player-Id";

    private final TeamBuilderService teamBuilderService;

    public TeamController(TeamBuilderService teamBuilderService) {
        this.teamBuilderService = teamBuilderService;
    }

    @GetMapping
    public ResponseEntity<List<TeamResponse>> getTeams(@RequestHeader(PLAYER_HEADER) UUID playerId) {
        return ResponseEntity.ok(teamBuilderService.getTeams(playerId));
    }

    @GetMapping("/{teamId}")
    public ResponseEntity<TeamResponse> getTeam(@PathVariable UUID teamId,
                                                @RequestHeader(PLAYER_HEADER) UUID playerId) {
        return ResponseEntity.ok(teamBuilderService.getTeam(playerId, teamId));
    }

    @PostMapping
    public ResponseEntity<TeamResponse> createTeam(@RequestHeader(PLAYER_HEADER) UUID playerId,
                                                   @Valid @RequestBody TeamRequest request) {
        TeamResponse created = teamBuilderService.createTeam(playerId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{teamId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{teamId}")
    public ResponseEntity<TeamResponse> updateTeam(@PathVariable UUID teamId,
                                                   @RequestHeader(PLAYER_HEADER) UUID playerId,
                                                   @Valid @RequestBody TeamRequest request) {
        return ResponseEntity.ok(teamBuilderService.updateTeam(playerId, teamId, request));
    }

    @DeleteMapping("/{teamId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTeam(@PathVariable UUID teamId,
                           @RequestHeader(PLAYER_HEADER) UUID playerId) {
        teamBuilderService.deleteTeam(playerId, teamId);
    }
}
