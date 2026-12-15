package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.BattleInviteAcceptRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteResponse;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.service.MatchingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

// Invitaciones de combate. El que consulta el resultado de su invitación (ACCEPTED + battleId) hace polling
// sobre GET /{id}, igual que en los combates.
@RestController
@RequestMapping("/me/battle-invites")
public class MatchingController {

    private final MatchingService matchingService;

    public MatchingController(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @PostMapping(version = "1.0+")
    public ResponseEntity<BattleInviteResponse> send(Authentication authentication,
                                                     @Valid @RequestBody BattleInviteRequest request) {
        UUID trainerId = UUID.fromString(authentication.getName());
        BattleInviteResponse created = matchingService.send(trainerId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{inviteId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // Pendientes recibidas (por defecto) o enviadas: ?direction=IN | ?direction=OUT
    @GetMapping(version = "1.0+")
    public ResponseEntity<List<BattleInviteResponse>> list(Authentication authentication,
                                                           @RequestParam(defaultValue = "IN") InboxDirection direction) {
        UUID trainerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(matchingService.list(trainerId, direction));
    }

    @GetMapping(path = "/{inviteId}", version = "1.0+")
    public ResponseEntity<BattleInviteResponse> get(@PathVariable UUID inviteId, Authentication authentication) {
        UUID trainerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(matchingService.get(trainerId, inviteId));
    }

    @PostMapping(path = "/{inviteId}/accept", version = "1.0+")
    public ResponseEntity<BattleInviteResponse> accept(@PathVariable UUID inviteId,
                                                       Authentication authentication,
                                                       @Valid @RequestBody BattleInviteAcceptRequest request) {
        UUID trainerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(matchingService.accept(trainerId, inviteId, request));
    }

    @PostMapping(path = "/{inviteId}/decline", version = "1.0+")
    public ResponseEntity<Void> decline(@PathVariable UUID inviteId, Authentication authentication) {
        UUID trainerId = UUID.fromString(authentication.getName());
        matchingService.decline(trainerId, inviteId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping(path = "/{inviteId}", version = "1.0+")
    public ResponseEntity<Void> cancel(@PathVariable UUID inviteId, Authentication authentication) {
        UUID trainerId = UUID.fromString(authentication.getName());
        matchingService.cancel(trainerId, inviteId);
        return ResponseEntity.noContent().build();
    }

}
