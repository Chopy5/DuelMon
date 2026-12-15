package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.service.FriendService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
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
import java.util.UUID;

import static gal.usc.etse.es.servicios.config.openapi.OpenApiConfig.TAG_FRIENDS;
import static gal.usc.etse.es.servicios.config.WebMvcConfig.V1;

@RestController
@RequestMapping("/me")
@Tag(name = TAG_FRIENDS)
public class FriendController {

    private final FriendService friendService;
    private static final int PAGE_SIZE_MAX = 50;

    public FriendController(FriendService friendService) {
        this.friendService = friendService;
    }

    @Operation(
            summary = "Listar mis amigos",
            description = "Mis amigos, paginados y ordenados por el nombre del otro entrenador."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de amigos obtenida correctamente"),
            @ApiResponse(responseCode = "422", description = "`page` negativo o `size` fuera de 1..50 (`query-validation-error`)")
    })
    @GetMapping(path = "/friends", version = "1.0+")
    public ResponseEntity<PageResponse<FriendResponse>> listFriends(Authentication authentication,
                                                            @Parameter(description = "Número de página (base 0)", example = "0")
                                                            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
                                                            @Parameter(description = "Tamaño de página (1..50)", example = "20")
                                                            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(PAGE_SIZE_MAX) int size) {

        UUID me = UUID.fromString(authentication.getName());

        // Construimos nosotros el pageable a partir de los parámetros
        // (nunca recibir pageable directo sino el cliente puede poner el tamaño y sort que quiera)
        Pageable pageable = PageRequest.of(page, size);

        return ResponseEntity.ok(friendService.listFriends(me, pageable));
    }

    @Operation(
            summary = "Eliminar un amigo",
            description = "Rompe la amistad con ese entrenador (para los dos). Después se puede volver a enviar una solicitud."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Amistad eliminada"),
            @ApiResponse(responseCode = "404", description = "No sois amigos o el entrenador no existe (`not-found`)")
    })
    @DeleteMapping(path = "/friends/{friendId}", version = "1.0+")
    public ResponseEntity<Void> removeFriend(
            Authentication authentication,
            @Parameter(description = "UUID del entrenador amigo a eliminar", example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
            @PathVariable UUID friendId) {

        UUID me = UUID.fromString(authentication.getName());
        friendService.removeFriend(me, friendId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Listar solicitudes de amistad",
            description = "Solicitudes pendientes recibidas (`in`, por defecto) o enviadas (`out`), de la más nueva a la más vieja. Las caducadas (7 días) no aparecen."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Solicitudes obtenidas correctamente"),
            @ApiResponse(responseCode = "400", description = "`direction` no es `in` ni `out` (`type-mismatch`)"),
            @ApiResponse(responseCode = "422", description = "`page` negativo o `size` fuera de 1..50 (`query-validation-error`)")
    })
    @GetMapping(path = "/friend-requests", version = "1.0+")
    public ResponseEntity<PageResponse<FriendRequestResponse>> listRequests(Authentication authentication,
                                                                            @Parameter(description = "Dirección de la bandeja (`in` recibidas, `out` enviadas)", example = "in")
                                                                            @RequestParam(defaultValue = "IN") InboxDirection direction,
                                                                            @Parameter(description = "Número de página (base 0)", example = "0")
                                                                            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
                                                                            @Parameter(description = "Tamaño de página (1..50)", example = "20")
                                                                            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(PAGE_SIZE_MAX) int size) {
        UUID me = UUID.fromString(authentication.getName());

        // Creamos pageable de mas nuevo a mas viejo
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));

        return ResponseEntity.ok(friendService.listRequests(me, direction, pageable));
    }

    @Operation(
            summary = "Enviar solicitud de amistad",
            description = "Envía una solicitud al entrenador `trainerId`. Caduca a los 7 días (`expiresAt`)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Solicitud enviada correctamente",
                    headers = @Header(name = "Location", description = "URI de la solicitud creada", schema = @Schema(type = "string", format = "uri"))),
            @ApiResponse(responseCode = "400", description = "Te la envías a ti mismo (`bad-request`) o JSON ilegible"),
            @ApiResponse(responseCode = "404", description = "El destinatario no existe o su cuenta está borrada (`not-found`)"),
            @ApiResponse(responseCode = "409", description = "Ya sois amigos, ya le enviaste una pendiente, él ya te envió una (acéptala) o tienes el máximo de 50 enviadas pendientes (`duplicate-resource`)")
    })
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

    @Operation(
            summary = "Aceptar solicitud de amistad",
            description = "Solo el receptor. Crea la amistad y borra las solicitudes entre ambos (en los dos sentidos). Si la solicitud ya se resolvió da 404: el front debe tratarlo como \"ya resuelta\" y refrescar la lista."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Solicitud aceptada y amistad creada",
                    headers = @Header(name = "Location", description = "URI de la amistad: `/api/v1/me/friends/{friendId}` (id del entrenador amigo)", schema = @Schema(type = "string", format = "uri"))),
            @ApiResponse(responseCode = "404", description = "No existe, ya se resolvió, caducó o no eres el receptor (`not-found`)")
    })
    @PostMapping(path = "/friend-requests/{requestId}/accept", version = "1.0+")
    public ResponseEntity<FriendResponse> acceptRequest(Authentication authentication,
                                                        @Parameter(description = "UUID de la solicitud de amistad", example = "a3f1c8e2-4b5d-4c9a-8e21-123456789abc")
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

    @Operation(
            summary = "Rechazar solicitud de amistad",
            description = "Solo el receptor. Borra la solicitud (no queda en estado \"rechazada\")."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Solicitud rechazada"),
            @ApiResponse(responseCode = "404", description = "No existe, ya se resolvió, caducó o no eres el receptor (`not-found`)")
    })
    @PostMapping(path = "/friend-requests/{requestId}/decline", version = "1.0+")
    public ResponseEntity<Void> declineRequest(Authentication authentication,
                                               @Parameter(description = "UUID de la solicitud de amistad", example = "a3f1c8e2-4b5d-4c9a-8e21-123456789abc")
                                               @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        friendService.declineRequest(me, requestId);
        return ResponseEntity.noContent().build();
    }

    // Emisor retira su solicitud
    @Operation(
            summary = "Retirar solicitud de amistad",
            description = "Solo el emisor. Borra la solicitud que envió."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Solicitud retirada"),
            @ApiResponse(responseCode = "404", description = "No existe, ya se resolvió, caducó o no eres el emisor (`not-found`)")
    })
    @DeleteMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<Void> cancelRequest(Authentication authentication,
                                               @Parameter(description = "UUID de la solicitud de amistad", example = "a3f1c8e2-4b5d-4c9a-8e21-123456789abc")
                                               @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        friendService.cancelRequest(me, requestId);
        return ResponseEntity.noContent().build();
    }

    // Consultar una solicitud concreta -> solo si es emisor o receptor, sino 404
    @Operation(
            summary = "Consultar una solicitud de amistad",
            description = "Solo la ven el emisor y el receptor, y solo mientras está pendiente."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Solicitud encontrada"),
            @ApiResponse(responseCode = "404", description = "No existe, ya se resolvió, caducó o no participas en ella (`not-found`)")
    })
    @GetMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<FriendRequestResponse> getRequest(Authentication authentication,
                                                            @Parameter(description = "UUID de la solicitud de amistad", example = "a3f1c8e2-4b5d-4c9a-8e21-123456789abc")
                                                            @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(friendService.getRequest(me, requestId));
    }

    // Consultar una amistad concreta -> si el del ID es amigo suyo, sino 404
    @Operation(
            summary = "Consultar un amigo",
            description = "`friendId` es el id del **entrenador** amigo (no de la amistad)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Amistad encontrada"),
            @ApiResponse(responseCode = "404", description = "No sois amigos o el entrenador no existe (`not-found`)")
    })
    @GetMapping(path = "/friends/{friendId}", version = "1.0+")
    public ResponseEntity<FriendResponse> getFriend(Authentication authentication,
                                                    @Parameter(description = "UUID del entrenador amigo", example = "d290f1ee-6c54-4b01-90e6-d701748f0851")
                                                    @PathVariable UUID friendId) {
        UUID me = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(friendService.getFriend(me, friendId));
    }








}
