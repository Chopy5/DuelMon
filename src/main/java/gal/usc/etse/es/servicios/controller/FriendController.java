package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.service.FriendService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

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
        // (nunca recibir pageable directo sino el cliente puede poner el tamaño y sort que quiera)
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
                                                                            @RequestParam(defaultValue = "IN") InboxDirection direction,
                                                                            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
                                                                            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(PAGE_SIZE_MAX) int size) {
        UUID me = UUID.fromString(authentication.getName());

        // Creamos pageable de mas nuevo a mas viejo
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));

        return ResponseEntity.ok(friendService.listRequests(me, direction, pageable));
    }

    @PostMapping(path = "/friend-requests", version = "1.0+")
    public ResponseEntity<FriendRequestResponse> sendRequest(Authentication authentication,
                                                             @Valid @RequestBody SendFriendRequest body) {
        UUID me = UUID.fromString(authentication.getName());
        FriendRequestResponse created = friendService.sendRequest(me, body.trainerId());

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{requestId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // Aceptar solicitud de amistad
    @PostMapping(path = "/friend-requests/{requestId}/accept", version = "1.0+")
    public ResponseEntity<FriendResponse> acceptRequest(Authentication authentication,
                                                        @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());

        // Acepta la request
        FriendResponse friend = friendService.acceptRequest(me, requestId);

        // Devuelve 201 con location de la amistad
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(V1 + "/me/friends/{friendId}")
                .buildAndExpand(friend.trainer().id())
                .toUri();
        return ResponseEntity.created(location).body(friend);
    }

    // Receptor rechaza slici
    @PostMapping(path = "/friend-requests/{requestId}/decline", version = "1.0+")
    public ResponseEntity<Void> declineRequest(Authentication authentication, @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        friendService.declineRequest(me, requestId);
        return ResponseEntity.noContent().build();
    }

    // Emisor retira su solicitud
    @DeleteMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<Void> cancelRequest(Authentication authentication, @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        friendService.cancelRequest(me, requestId);
        return ResponseEntity.noContent().build();
    }

    // Consultar una solicitud concreta -> solo si es emisor o receptor, sino 404
    @GetMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<FriendRequestResponse> getRequest(Authentication authentication,
                                                            @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(friendService.getRequest(me, requestId));
    }

    // Consultar una amistad concreta -> si el del ID es amigo suyo, sino 404
    @GetMapping(path = "/friends/{friendId}", version = "1.0+")
    public ResponseEntity<FriendResponse> getFriend(Authentication authentication, @PathVariable UUID friendId) {
        UUID me = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(friendService.getFriend(me, friendId));
    }








}
