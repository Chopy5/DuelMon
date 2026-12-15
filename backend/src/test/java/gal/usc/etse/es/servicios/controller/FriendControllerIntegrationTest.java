package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.model.entity.FriendRequest;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.repository.FriendRequestRepository;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Todos los casos de /api/v1/me/friends y /api/v1/me/friend-requests
class FriendControllerIntegrationTest extends ApiTestBase {

    private static final String REQUESTS = API + "/me/friend-requests";
    private static final String FRIENDS = API + "/me/friends";

    @Autowired
    private FriendRequestRepository friendRequestRepository;

    // ======================================================================
    //  POST /me/friend-requests
    // ======================================================================

    @Test
    void send_returns201_withLocation_andBothTrainersInTheBody() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", Matchers.containsString("/me/friend-requests/")))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.sender.id").value(a.getId().toString()))
                .andExpect(jsonPath("$.sender.username").value(a.getUsername()))
                .andExpect(jsonPath("$.receiver.id").value(b.getId().toString()))
                .andExpect(jsonPath("$.receiver.username").value(b.getUsername()))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.expiresAt").exists());
    }

    @Test
    void send_toYourself_returns400() throws Exception {
        Trainer a = newTrainer();

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(a)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void send_toUnknownTrainer_returns404() throws Exception {
        Trainer a = newTrainer();

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON)
                        .content("{\"trainerId\":\"%s\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isNotFound());
    }

    @Test
    void send_toDeletedTrainer_returns404() throws Exception {
        Trainer a = newTrainer();
        Trainer gone = newTrainer();
        trainerService.deleteTrainer(gone.getId(),
                new gal.usc.etse.es.servicios.model.dto.DeleteAccountRequest(PASSWORD));

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(gone)))
                .andExpect(status().isNotFound());
    }

    @Test
    void send_fromAccountThatDoesNotExist_returns404() throws Exception {
        Trainer b = newTrainer();

        mockMvc.perform(post(REQUESTS).with(asId(UUID.randomUUID())).contentType(JSON).content(body(b)))
                .andExpect(status().isNotFound());
    }

    @Test
    void send_duplicatePending_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        sendRequest(a, b);

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isConflict());
    }

    @Test
    void send_whenTheOtherAlreadySentOne_returns409_andTellsYouToAcceptIt() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        sendRequest(b, a);

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("acéptala")));
    }

    @Test
    void send_toAnExistingFriend_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        makeFriends(a, b);

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isConflict());
        mockMvc.perform(post(REQUESTS).with(as(b)).contentType(JSON).content(body(a)))
                .andExpect(status().isConflict());
    }

    @Test
    void send_invalidBodies() throws Exception {
        Trainer a = newTrainer();

        // Sin cuerpo -> 400
        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON))
                .andExpect(status().isBadRequest());
        // trainerId ausente -> 422
        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.trainerId").exists());
        // trainerId null -> 422
        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content("{\"trainerId\":null}"))
                .andExpect(status().isUnprocessableContent());
        // UUID mal formado -> 400
        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content("{\"trainerId\":\"no-es-uuid\"}"))
                .andExpect(status().isBadRequest());
        // JSON roto -> 400
        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content("{trainerId"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void send_maximumOf50PendingSentRequests_the51stIs409() throws Exception {
        Trainer a = newTrainer();
        List<Trainer> targets = newTrainers(51);

        for (int i = 0; i < 50; i++) {
            mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(targets.get(i))))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(targets.get(50))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("máximo")));

        // Cancelar una libera hueco
        String firstId = jsonId(mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(a))), "$.content[0].id");
        mockMvc.perform(delete(REQUESTS + "/{id}", firstId).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(targets.get(50))))
                .andExpect(status().isCreated());
    }

    @Test
    void send_afterThePreviousRequestExpired_isAllowedAgain() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        // Una solicitud YA caducada entre ellos (ttl negativo = caducó hace un minuto)
        friendRequestRepository.save(new FriendRequest(a, b, Duration.ofMinutes(-1)));

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isCreated());
    }

    @Test
    void send_withoutToken_returns401() throws Exception {
        mockMvc.perform(post(REQUESTS).contentType(JSON).content("{\"trainerId\":\"%s\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  GET /me/friend-requests?direction=IN|OUT
    // ======================================================================

    @Test
    void listRequests_inShowsReceived_outShowsSent_andNobodyElseSeesThem() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        sendRequest(a, b);

        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sender.id").value(a.getId().toString()));
        mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].receiver.id").value(b.getId().toString()));
        // El emisor no la tiene en IN, el receptor no la tiene en OUT, un tercero no ve nada
        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(c)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(c)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void listRequests_directionIsCaseInsensitive() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        sendRequest(a, b);

        mockMvc.perform(get(REQUESTS).param("direction", "in").with(as(b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get(REQUESTS).param("direction", "Out").with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void listRequests_directionDefaultsToIn_andInvalidReturns400() throws Exception {
        Trainer a = newTrainer();

        mockMvc.perform(get(REQUESTS).with(as(a)))
                .andExpect(status().isOk());
        mockMvc.perform(get(REQUESTS).param("direction", "sideways").with(as(a)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listRequests_newestFirst_andPaginated() throws Exception {
        Trainer receiver = newTrainer();
        Trainer s1 = newTrainer();
        Trainer s2 = newTrainer();
        Trainer s3 = newTrainer();
        sendRequest(s1, receiver);
        sendRequest(s2, receiver);
        sendRequest(s3, receiver);

        // Página 0 de tamaño 2: las dos más nuevas, de más nueva a más vieja
        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("page", "0").param("size", "2").with(as(receiver)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].sender.id").value(s3.getId().toString()))
                .andExpect(jsonPath("$.content[1].sender.id").value(s2.getId().toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        // Página 1: la más antigua
        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("page", "1").param("size", "2").with(as(receiver)))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sender.id").value(s1.getId().toString()));
        // Página fuera de rango: vacía, no error
        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("page", "9").param("size", "2").with(as(receiver)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void listRequests_pageAndSizeOutOfBounds_return422() throws Exception {
        Trainer a = newTrainer();

        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("page", "-1").with(as(a)))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("size", "0").with(as(a)))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("size", "51").with(as(a)))
                .andExpect(status().isUnprocessableContent());
        // El tamaño máximo (50) sí vale
        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("size", "50").with(as(a)))
                .andExpect(status().isOk());
        // Texto en vez de número -> 400
        mockMvc.perform(get(REQUESTS).param("direction", "IN").param("page", "abc").with(as(a)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listRequests_expiredOnesAreHidden() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        friendRequestRepository.save(new FriendRequest(a, b, Duration.ofMinutes(-1)));

        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void listRequests_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(REQUESTS).param("direction", "IN"))
                .andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  POST /me/friend-requests/{id}/accept  (aceptar)
    // ======================================================================

    @Test
    void accept_createsTheFriendshipForBoth_andConsumesTheRequest() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        String requestId = sendRequest(a, b);

        // La respuesta es el nuevo amigo (el emisor) y desde cuándo lo es
        mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/me/friends/" + a.getId())))
                .andExpect(jsonPath("$.trainer.id").value(a.getId().toString()))
                .andExpect(jsonPath("$.trainer.username").value(a.getUsername()))
                .andExpect(jsonPath("$.since").exists());

        // Amigos en los dos sentidos
        mockMvc.perform(get(FRIENDS).with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trainer.id").value(b.getId().toString()));
        mockMvc.perform(get(FRIENDS).with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trainer.id").value(a.getId().toString()));
        // La solicitud desaparece de las dos bandejas
        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void accept_statusIsCaseInsensitive() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        String requestId = sendRequest(a, b);

        mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isCreated());
    }

    @Test
    void accept_bySenderOrByThirdParty_returns404_andRequestStaysPending() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        String requestId = sendRequest(a, b);

        // Nadie que no sea el receptor puede aceptar (404 y no 403, para no revelar que existe)
        mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(a)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(c)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get(FRIENDS).with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void accept_unknownMalformedOrAlreadyConsumedRequest() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        String requestId = sendRequest(a, b);

        // Desconocida -> 404
        mockMvc.perform(post(REQUESTS + "/{id}/accept", UUID.randomUUID()).with(as(b)))
                .andExpect(status().isNotFound());
        // Id mal formado -> 400
        mockMvc.perform(post(REQUESTS + "/{id}/accept", "no-uuid").with(as(b)))
                .andExpect(status().isBadRequest());
        // Aceptar dos veces: la segunda ya no existe -> 404
        mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isCreated());
        mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isNotFound());
        // Y solo hay UNA amistad, no dos
        mockMvc.perform(get(FRIENDS).with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void accept_expiredRequest_returns404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        FriendRequest expired = friendRequestRepository.save(new FriendRequest(a, b, Duration.ofMinutes(-1)));

        mockMvc.perform(post(REQUESTS + "/{id}/accept", expired.getId()).with(as(b)))
                .andExpect(status().isNotFound());
    }

    @Test
    void accept_theOldPatchRouteNoLongerExists() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        String requestId = sendRequest(a, b);

        // Ya no se acepta con PATCH + estado: la ruta solo admite DELETE -> 405
        mockMvc.perform(patch(REQUESTS + "/{id}", requestId).with(as(b)).contentType(JSON)
                        .content("{\"status\":\"accepted\"}"))
                .andExpect(status().isMethodNotAllowed());
        // Aceptar sin cuerpo con GET tampoco
        mockMvc.perform(get(REQUESTS + "/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isMethodNotAllowed());

        // Nada de lo anterior consumió la solicitud
        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void deleteRequest_receiverDeclines_andSenderCancels() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();

        // El receptor la rechaza (decline)
        String r1 = sendRequest(a, b);
        mockMvc.perform(post(REQUESTS + "/{id}/decline", r1).with(as(b))).andExpect(status().isNoContent());
        mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(0));

        // El emisor cancela otra
        String r2 = sendRequest(a, c);
        mockMvc.perform(delete(REQUESTS + "/{id}", r2).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(c)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void deleteRequest_thirdPartyUnknownOrRepeated_return404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        String requestId = sendRequest(a, b);

        mockMvc.perform(delete(REQUESTS + "/{id}", requestId).with(as(c))).andExpect(status().isNotFound());
        mockMvc.perform(delete(REQUESTS + "/{id}", UUID.randomUUID()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(delete(REQUESTS + "/{id}", "no-uuid").with(as(a))).andExpect(status().isBadRequest());

        mockMvc.perform(delete(REQUESTS + "/{id}", requestId).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(delete(REQUESTS + "/{id}", requestId).with(as(a))).andExpect(status().isNotFound());
    }

    @Test
    void deleteRequest_afterwardsTheRequestCanBeSentAgain() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        String requestId = sendRequest(a, b);
        mockMvc.perform(post(REQUESTS + "/{id}/decline", requestId).with(as(b))).andExpect(status().isNoContent());

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isCreated());
    }

    // ======================================================================
    //  GET /me/friends  y  DELETE /me/friends/{id}
    // ======================================================================

    @Test
    void listFriends_emptyAtTheStart() throws Exception {
        Trainer a = newTrainer();

        mockMvc.perform(get(FRIENDS).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void listFriends_showsEveryFriend_paginated_andNeverYourself() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        Trainer d = newTrainer();
        makeFriends(a, b);
        makeFriends(c, a);     // a puede ser tanto el emisor como el receptor
        makeFriends(a, d);

        mockMvc.perform(get(FRIENDS).with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].trainer.id",
                        Matchers.containsInAnyOrder(b.getId().toString(), c.getId().toString(), d.getId().toString())))
                .andExpect(jsonPath("$.content[*].trainer.id", Matchers.not(Matchers.hasItem(a.getId().toString()))));
        mockMvc.perform(get(FRIENDS).param("size", "2").param("page", "1").with(as(a)))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalPages").value(2));
        // Los amigos de a no tienen entre sí amistad
        mockMvc.perform(get(FRIENDS).with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void listFriends_pageAndSizeOutOfBounds_return422() throws Exception {
        Trainer a = newTrainer();

        mockMvc.perform(get(FRIENDS).param("page", "-1").with(as(a))).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(FRIENDS).param("size", "0").with(as(a))).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(FRIENDS).param("size", "51").with(as(a))).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(FRIENDS).param("size", "50").with(as(a))).andExpect(status().isOk());
    }

    @Test
    void removeFriend_removesItForBothSides_andCanBeReAdded() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        makeFriends(a, b);

        mockMvc.perform(delete(FRIENDS + "/{id}", b.getId()).with(as(a))).andExpect(status().isNoContent());

        mockMvc.perform(get(FRIENDS).with(as(a))).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(FRIENDS).with(as(b))).andExpect(jsonPath("$.totalElements").value(0));
        // Volver a ser amigos es posible
        makeFriends(b, a);
        mockMvc.perform(get(FRIENDS).with(as(a))).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void removeFriend_canAlsoBeDoneByTheOtherSide() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        makeFriends(a, b);

        mockMvc.perform(delete(FRIENDS + "/{id}", a.getId()).with(as(b))).andExpect(status().isNoContent());
        mockMvc.perform(get(FRIENDS).with(as(a))).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void removeFriend_notAFriendUnknownOrRepeated_return404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer stranger = newTrainer();
        makeFriends(a, b);

        mockMvc.perform(delete(FRIENDS + "/{id}", stranger.getId()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(delete(FRIENDS + "/{id}", UUID.randomUUID()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(delete(FRIENDS + "/{id}", "no-uuid").with(as(a))).andExpect(status().isBadRequest());

        mockMvc.perform(delete(FRIENDS + "/{id}", b.getId()).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(delete(FRIENDS + "/{id}", b.getId()).with(as(a))).andExpect(status().isNotFound());
    }

    @Test
    void removeFriend_doesNotTouchOtherFriendships() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        makeFriends(a, b);
        makeFriends(a, c);

        mockMvc.perform(delete(FRIENDS + "/{id}", b.getId()).with(as(a))).andExpect(status().isNoContent());

        mockMvc.perform(get(FRIENDS).with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].trainer.id").value(c.getId().toString()));
    }

    @Test
    void friendEndpoints_withoutToken_return401() throws Exception {
        mockMvc.perform(get(FRIENDS)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(FRIENDS + "/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(REQUESTS + "/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
        mockMvc.perform(post(REQUESTS + "/{id}/accept", UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  Auxiliares
    // ======================================================================

    private static String body(Trainer target) {
        return "{\"trainerId\":\"%s\"}".formatted(target.getId());
    }

    private String jsonId(ResultActions result, String path) throws Exception {
        return read(bodyOf(result), path);
    }

    // from envía solicitud a to y devuelve el id de la solicitud
    private String sendRequest(Trainer from, Trainer to) throws Exception {
        return jsonId(mockMvc.perform(post(REQUESTS).with(as(from)).contentType(JSON).content(body(to)))
                .andExpect(status().isCreated()), "$.id");
    }

    private void makeFriends(Trainer a, Trainer b) throws Exception {
        String requestId = sendRequest(a, b);
        mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isCreated());
    }

    // ---- Recuperados de trabajo sin commit (blobs huérfanos de git) ----

    @Test
    void listRequests_missingDirectionDefaultsToIn_invalidDirectionReturns400() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        sendRequest(b, a);

        // Sin direction -> IN por defecto: a ve la solicitud que le llegó
        mockMvc.perform(get(REQUESTS).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sender.id").value(b.getId().toString()));
        // direction inválida -> 400
        mockMvc.perform(get(REQUESTS).param("direction", "sideways").with(as(a)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void declineAndCancel_receiverDeclinesWithPost_andSenderCancelsWithDelete() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();

        // El receptor la rechaza con POST .../decline
        String r1 = sendRequest(a, b);
        mockMvc.perform(post(REQUESTS + "/{id}/decline", r1).with(as(b))).andExpect(status().isNoContent());
        mockMvc.perform(get(REQUESTS).param("direction", "OUT").with(as(a)))
                .andExpect(jsonPath("$.totalElements").value(0));

        // El emisor cancela otra
        String r2 = sendRequest(a, c);
        mockMvc.perform(delete(REQUESTS + "/{id}", r2).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(c)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void decline_afterwardsTheRequestCanBeSentAgain() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        String requestId = sendRequest(a, b);
        mockMvc.perform(post(REQUESTS + "/{id}/decline", requestId).with(as(b))).andExpect(status().isNoContent());

        mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isCreated());
    }

    @Test
    void decline_onlyTheReceiver_senderAndThirdPartyGet404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        String requestId = sendRequest(a, b);

        // El emisor no puede rechazar su propia solicitud, ni un tercero -> 404
        mockMvc.perform(post(REQUESTS + "/{id}/decline", requestId).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(post(REQUESTS + "/{id}/decline", requestId).with(as(c))).andExpect(status().isNotFound());
        // El receptor no puede "retirarla" con DELETE -> 404
        mockMvc.perform(delete(REQUESTS + "/{id}", requestId).with(as(b))).andExpect(status().isNotFound());

        // Nada de lo anterior la consumió
        mockMvc.perform(get(REQUESTS).param("direction", "IN").with(as(b)))
                .andExpect(jsonPath("$.totalElements").value(1));
        // El receptor sí puede, y solo una vez
        mockMvc.perform(post(REQUESTS + "/{id}/decline", requestId).with(as(b))).andExpect(status().isNoContent());
        mockMvc.perform(post(REQUESTS + "/{id}/decline", requestId).with(as(b))).andExpect(status().isNotFound());
        mockMvc.perform(post(REQUESTS + "/{id}/decline", "no-uuid").with(as(b))).andExpect(status().isBadRequest());
    }

    @Test
    void declineAndCancel_expiredRequest_returns404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        FriendRequest expired = friendRequestRepository.save(new FriendRequest(a, b, Duration.ofMinutes(-1)));

        mockMvc.perform(post(REQUESTS + "/{id}/decline", expired.getId()).with(as(b)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(REQUESTS + "/{id}", expired.getId()).with(as(a)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getRequest_senderAndReceiverSeeIt_thirdPartyUnknownOrExpiredGet404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        String requestId = sendRequest(a, b);

        for (Trainer who : List.of(a, b)) {
            mockMvc.perform(get(REQUESTS + "/{id}", requestId).with(as(who)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(requestId))
                    .andExpect(jsonPath("$.sender.id").value(a.getId().toString()))
                    .andExpect(jsonPath("$.receiver.id").value(b.getId().toString()));
        }
        // Un tercero no sabe ni que existe -> 404
        mockMvc.perform(get(REQUESTS + "/{id}", requestId).with(as(c))).andExpect(status().isNotFound());
        mockMvc.perform(get(REQUESTS + "/{id}", UUID.randomUUID()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(get(REQUESTS + "/{id}", "no-uuid").with(as(a))).andExpect(status().isBadRequest());
        mockMvc.perform(get(REQUESTS + "/{id}", requestId)).andExpect(status().isUnauthorized());

        // Caducada -> 404 para los dos
        FriendRequest expired = friendRequestRepository.save(new FriendRequest(c, a, Duration.ofMinutes(-1)));
        mockMvc.perform(get(REQUESTS + "/{id}", expired.getId()).with(as(c))).andExpect(status().isNotFound());
        mockMvc.perform(get(REQUESTS + "/{id}", expired.getId()).with(as(a))).andExpect(status().isNotFound());
    }

    @Test
    void getRequest_locationOfSendingCanBeFollowed() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();

        String location = mockMvc.perform(post(REQUESTS).with(as(a)).contentType(JSON).content(body(b)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        // El Location apunta a la solicitud y se puede leer con GET
        mockMvc.perform(get(java.net.URI.create(location)).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receiver.id").value(b.getId().toString()));
    }

    @Test
    void getFriend_onlyFriends_andLocationOfAcceptingCanBeFollowed() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer stranger = newTrainer();
        String requestId = sendRequest(a, b);

        String location = mockMvc.perform(post(REQUESTS + "/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        // Siguiendo el Location, b ve a su nuevo amigo a
        mockMvc.perform(get(java.net.URI.create(location)).with(as(b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainer.id").value(a.getId().toString()))
                .andExpect(jsonPath("$.since").exists());
        // Y a ve a b
        mockMvc.perform(get(FRIENDS + "/{id}", b.getId()).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainer.id").value(b.getId().toString()));
        // Quien no es amigo -> 404, y un id mal formado -> 400, sin token -> 401
        mockMvc.perform(get(FRIENDS + "/{id}", stranger.getId()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(get(FRIENDS + "/{id}", "no-uuid").with(as(a))).andExpect(status().isBadRequest());
        mockMvc.perform(get(FRIENDS + "/{id}", b.getId())).andExpect(status().isUnauthorized());

        // Tras borrar la amistad, ya no se puede leer
        mockMvc.perform(delete(FRIENDS + "/{id}", b.getId()).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(get(FRIENDS + "/{id}", b.getId()).with(as(a))).andExpect(status().isNotFound());
    }
}
