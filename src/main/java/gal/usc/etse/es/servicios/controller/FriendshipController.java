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

import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

@RestController
@RequestMapping(V1 + "/friends")
public class FriendshipController {

    private final FriendshipService friendshipService;

    public FriendshipController(FriendshipService friendshipService) {
        this.friendshipService = friendshipService;
    }

    @GetMapping
    public ResponseEntity<List<FriendResponse>> getFriends(Authentication authentication) {
        return ResponseEntity.ok(friendshipService.listFriends(me(authentication)));
    }

    @DeleteMapping("/{friendId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFriend(@PathVariable UUID friendId, Authentication authentication) {
        friendshipService.removeFriend(me(authentication), friendId);
    }

    // ---- solicitudes ----

    @PostMapping("/requests")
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
    @GetMapping("/requests")
    public ResponseEntity<List<FriendRequestResponse>> getRequests(Authentication authentication,
                                                                   @RequestParam(defaultValue = "received") InviteBox box) {
        return ResponseEntity.ok(friendshipService.listRequests(me(authentication), box));
    }

    @PostMapping("/requests/{requestId}/accept")
    public ResponseEntity<FriendResponse> accept(@PathVariable Long requestId, Authentication authentication) {
        return ResponseEntity.ok(friendshipService.acceptRequest(me(authentication), requestId));
    }

    @PostMapping("/requests/{requestId}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decline(@PathVariable Long requestId, Authentication authentication) {
        friendshipService.declineRequest(me(authentication), requestId);
    }

    @DeleteMapping("/requests/{requestId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable Long requestId, Authentication authentication) {
        friendshipService.cancelRequest(me(authentication), requestId);
    }

    private static UUID me(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
