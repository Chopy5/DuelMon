package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.TeamRequest;
import gal.usc.etse.es.servicios.model.dto.TeamResponse;
import gal.usc.etse.es.servicios.service.TeamBuilderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
public class TeamController {


    private final TeamBuilderService teamBuilderService;

    public TeamController(TeamBuilderService teamBuilderService) {
        this.teamBuilderService = teamBuilderService;
    }

    @GetMapping(version = "1.0+")
    public ResponseEntity<List<TeamResponse>> getTeams(Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(teamBuilderService.getTeams(playerId));
    }

    @GetMapping(path = "/{teamId}", version = "1.0+")
    public ResponseEntity<TeamResponse> getTeam(@PathVariable UUID teamId,
                                                Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(teamBuilderService.getTeam(playerId, teamId));
    }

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

    @PutMapping(path = "/{teamId}", version = "1.0+")
    public ResponseEntity<TeamResponse> updateTeam(@PathVariable UUID teamId,
                                                   Authentication authentication,
                                                   @Valid @RequestBody TeamRequest request) {
        UUID playerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(teamBuilderService.updateTeam(playerId, teamId, request));
    }

    @DeleteMapping(path = "/{teamId}", version = "1.0+")
    public ResponseEntity<Void> deleteTeam(@PathVariable UUID teamId,
                           Authentication authentication) {
        UUID playerId = UUID.fromString(authentication.getName());
        teamBuilderService.deleteTeam(playerId, teamId);
        return ResponseEntity.noContent().build();
    }
}
