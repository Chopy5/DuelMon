package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.FriendInviteRequest;
import gal.usc.etse.es.servicios.model.dto.FriendRequestResponse;
import gal.usc.etse.es.servicios.model.dto.FriendResponse;
import gal.usc.etse.es.servicios.model.enums.InviteBox;
import gal.usc.etse.es.servicios.service.FriendshipService;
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

@RestController
@RequestMapping("/friends")
public class FriendshipController {

    private final FriendshipService friendshipService;

    public FriendshipController(FriendshipService friendshipService) {
        this.friendshipService = friendshipService;
    }

    @GetMapping(version = "1.0+")
    public ResponseEntity<List<FriendResponse>> getFriends(Authentication authentication) {
        return ResponseEntity.ok(friendshipService.listFriends(me(authentication)));
    }

    @DeleteMapping(path = "/{friendId}", version = "1.0+")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFriend(@PathVariable UUID friendId, Authentication authentication) {
        friendshipService.removeFriend(me(authentication), friendId);
    }

    // ---- solicitudes ----

    @PostMapping(path = "/requests", version = "1.0+")
    public ResponseEntity<FriendRequestResponse> sendRequest(Authentication authentication,
                                                             @Valid @RequestBody FriendInviteRequest request) {
        FriendRequestResponse created = friendshipService.sendRequest(me(authentication), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{requestId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // ?box=received (por defecto) | ?box=sent
    @GetMapping(path = "/requests", version = "1.0+")
    public ResponseEntity<List<FriendRequestResponse>> getRequests(Authentication authentication,
                                                                   @RequestParam(defaultValue = "received") InviteBox box) {
        return ResponseEntity.ok(friendshipService.listRequests(me(authentication), box));
    }

    @PostMapping(path = "/requests/{requestId}/accept", version = "1.0+")
    public ResponseEntity<FriendResponse> accept(@PathVariable UUID requestId, Authentication authentication) {
        return ResponseEntity.ok(friendshipService.acceptRequest(me(authentication), requestId));
    }

    @PostMapping(path = "/requests/{requestId}/decline", version = "1.0+")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decline(@PathVariable UUID requestId, Authentication authentication) {
        friendshipService.declineRequest(me(authentication), requestId);
    }

    @DeleteMapping(path = "/requests/{requestId}", version = "1.0+")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable UUID requestId, Authentication authentication) {
        friendshipService.cancelRequest(me(authentication), requestId);
    }

    private static UUID me(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
