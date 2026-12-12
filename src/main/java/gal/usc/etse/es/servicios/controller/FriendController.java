package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.FriendRequestResponse;
import gal.usc.etse.es.servicios.model.dto.FriendResponse;
import gal.usc.etse.es.servicios.model.dto.SendFriendRequest;
import gal.usc.etse.es.servicios.model.dto.UpdateFriendRequest;
import gal.usc.etse.es.servicios.model.enums.FriendRequestDirection;
import gal.usc.etse.es.servicios.service.FriendService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/me")
public class FriendController {

    private final FriendService friendService;

    public FriendController(FriendService friendService) {
        this.friendService = friendService;
    }

    @GetMapping(path = "/friends", version = "1.0+")
    public ResponseEntity<List<FriendResponse>> listFriends(Authentication authentication) {
        UUID me = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(friendService.listFriends(me));
    }

    @DeleteMapping(path = "/friends/{friendId}", version = "1.0+")
    public ResponseEntity<Void> removeFriend(Authentication authentication, @PathVariable UUID friendId) {

        UUID me = UUID.fromString(authentication.getName());
        friendService.removeFriend(me, friendId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = "/friend-requests", version = "1.0+")
    public ResponseEntity<List<FriendRequestResponse>> listRequests(Authentication authentication,
                                                                    @RequestParam FriendRequestDirection direction) {
        UUID me = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(friendService.listRequests(me, direction));
    }

    @PostMapping(path = "/friend-requests", version = "1.0+")
    public ResponseEntity<FriendRequestResponse> sendRequest(Authentication authentication,
                                                             @Valid @RequestBody SendFriendRequest body) {
        UUID me = UUID.fromString(authentication.getName());
        FriendRequestResponse created = friendService.sendRequest(me, body.trainerId());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<FriendResponse> acceptRequest(Authentication authentication,
                                                        @PathVariable UUID requestId,
                                                        @Valid @RequestBody UpdateFriendRequest body) {
        // De momento el único estado posible es ACCEPTED
        UUID me = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(friendService.acceptRequest(me, requestId));
    }

    @DeleteMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<Void> deleteRequest(Authentication authentication, @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        friendService.deleteRequest(me, requestId);
        return ResponseEntity.noContent().build();
    }








}
