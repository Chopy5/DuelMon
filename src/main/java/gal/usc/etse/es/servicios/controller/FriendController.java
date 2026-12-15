package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.model.enums.FriendRequestStatus;
import gal.usc.etse.es.servicios.service.FriendService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/me")
@Tag(name = "Amistades")
@SecurityRequirement(name = "bearerAuth")
public class FriendController {

    private final FriendService friendService;
    private static final int PAGE_SIZE_MAX = 50;

    public FriendController(FriendService friendService) {
        this.friendService = friendService;
    }

    @Operation(
            summary = "Listar mis amigos",
            description = "Devuelve una lista paginada de los amigos actuales del entrenador autenticado."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de amigos obtenida correctamente"),
            @ApiResponse(responseCode = "400", description = "Parámetros de paginación con formato inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Parámetros de paginación fuera de rango",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/friends", version = "1.0+")
    public ResponseEntity<PageResponse<FriendResponse>> listFriends(Authentication authentication,
                                                            @Parameter(description = "Número de página (base 0)", example = "0")
                                                            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
                                                            @Parameter(description = "Tamaño de página (1..50)", example = "20")
                                                            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(PAGE_SIZE_MAX) int size) {

        UUID me = UUID.fromString(authentication.getName());

        // Construimos nosotros el pageable a partir de los parámetros
        // (nunca recibir pageable directo sino ek cliente puede poner el tamaño y sort que quiera)
        Pageable pageable = PageRequest.of(page, size);

        return ResponseEntity.ok(friendService.listFriends(me, pageable));
    }

    @Operation(
            summary = "Eliminar un amigo",
            description = "Rompe la relación de amistad con el entrenador indicado."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Amistad eliminada"),
            @ApiResponse(responseCode = "400", description = "UUID de amigo inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "No existe amistad con ese entrenador",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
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
            description = "Devuelve una página de solicitudes de amistad recibidas (`in`) o enviadas (`out`), ordenadas de más reciente a más antigua."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Solicitudes obtenidas correctamente"),
            @ApiResponse(responseCode = "400", description = "Parámetro `direction` inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Parámetros de paginación fuera de rango",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/friend-requests", version = "1.0+")
    public ResponseEntity<PageResponse<FriendRequestResponse>> listRequests(Authentication authentication,
                                                                            @Parameter(description = "Dirección de la bandeja (`in` recibidas, `out` enviadas)", example = "in")
                                                                            @RequestParam InboxDirection direction,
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
            description = "Envía una nueva solicitud de amistad al entrenador especificado."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Solicitud enviada correctamente",
                    headers = @Header(name = "Location", description = "URI de la solicitud creada", schema = @Schema(type = "string", format = "uri"))),
            @ApiResponse(responseCode = "400", description = "Petición inválida (p. ej. enviarse solicitud a uno mismo)",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Entrenador destinatario no encontrado",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Ya son amigos o ya existe una solicitud pendiente entre ambos",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en el cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(path = "/friend-requests", version = "1.0+")
    public ResponseEntity<FriendRequestResponse> sendRequest(Authentication authentication,
                                                             @Valid @RequestBody SendFriendRequest body) {
        UUID me = UUID.fromString(authentication.getName());
        FriendRequestResponse created = friendService.sendRequest(me, body.trainerId());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(
            summary = "Aceptar solicitud de amistad",
            description = "Acepta una solicitud de amistad recibida pasando su estado a `accepted` y creando la amistad."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Solicitud aceptada y amistad creada"),
            @ApiResponse(responseCode = "400", description = "Estado distinto de `accepted` o UUID inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Solicitud no encontrada",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Conflicto con el estado de la solicitud",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Error de validación en el cuerpo",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PatchMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<FriendResponse> acceptRequest(Authentication authentication,
                                                        @Parameter(description = "UUID de la solicitud de amistad", example = "a3f1c8e2-4b5d-4c9a-8e21-123456789abc")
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

    @Operation(
            summary = "Cancelar o rechazar solicitud de amistad",
            description = "Elimina una solicitud de amistad pendiente (tanto si la envió el usuario como si la recibió)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Solicitud eliminada"),
            @ApiResponse(responseCode = "400", description = "UUID de solicitud inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "No autenticado o token inválido",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Solicitud no encontrada",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping(path = "/friend-requests/{requestId}", version = "1.0+")
    public ResponseEntity<Void> deleteRequest(
            Authentication authentication,
            @Parameter(description = "UUID de la solicitud de amistad", example = "a3f1c8e2-4b5d-4c9a-8e21-123456789abc")
            @PathVariable UUID requestId) {
        UUID me = UUID.fromString(authentication.getName());
        friendService.deleteRequest(me, requestId);
        return ResponseEntity.noContent().build();
    }








}
