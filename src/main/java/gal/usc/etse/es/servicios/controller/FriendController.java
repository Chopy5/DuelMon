package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.enums.FriendRequestDirection;
import gal.usc.etse.es.servicios.model.enums.FriendRequestStatus;
import gal.usc.etse.es.servicios.service.FriendService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
    private static final int PAGE_SIZE_MAX = 50;

    public FriendController(FriendService friendService) {
        this.friendService = friendService;
    }

    @GetMapping(path = "/friends", version = "1.0+")
    public ResponseEntity<PageResponse<FriendResponse>> listFriends(Authentication authentication,
                                                            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
                                                            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(PAGE_SIZE_MAX) int size) {

        UUID me = UUID.fromString(authentication.getName());

        // Construimos nosotros el pageable a partir de los parámetros
        // (nunca recibir pageable directo sino ek cliente puede poner el tamaño y sort que quiera)
        Pageable pageable = PageRequest.of(page, size);

        return ResponseEntity.ok(friendService.listFriends(me, pageable));
    }

    @DeleteMapping(path = "/friends/{friendId}", version = "1.0+")
    public ResponseEntity<Void> removeFriend(Authentication authentication, @PathVariable UUID friendId) {

        UUID me = UUID.fromString(authentication.getName());
        friendService.removeFriend(me, friendId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = "/friend-requests", version = "1.0+")
    public ResponseEntity<PageResponse<FriendRequestResponse>> listRequests(Authentication authentication,
                                                                            @RequestParam FriendRequestDirection direction,
                                                                            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
                                                                            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(PAGE_SIZE_MAX) int size) {
        UUID me = UUID.fromString(authentication.getName());

        // Creamos pageable de mas nuevo a mas viejo
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());

        return ResponseEntity.ok(friendService.listRequests(me, direction, pageable));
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

        // Solo puede pasar a accepted
        if (body.status() != FriendRequestStatus.ACCEPTED) {
            throw new InvalidInputException("Solo se puede cambiar el estado a ACCEPTED");
        }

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
