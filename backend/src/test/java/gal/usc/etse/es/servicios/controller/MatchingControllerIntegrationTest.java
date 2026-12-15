package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Todos los casos de /api/v1/me/battle-invites (invitaciones de combate, viven en memoria)
class MatchingControllerIntegrationTest extends ApiTestBase {

    private static final String INVITES = API + "/me/battle-invites";

    // ======================================================================
    //  POST /me/battle-invites  (enviar)
    // ======================================================================

    @Test
    void send_returns201_withLocation_pendingStatus_andNoTeamLeaked() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);

        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(b.getId(), teamA)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", Matchers.containsString("/me/battle-invites/")))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.sender.id").value(a.getId().toString()))
                .andExpect(jsonPath("$.sender.username").value(a.getUsername()))
                .andExpect(jsonPath("$.receiver.id").value(b.getId().toString()))
                .andExpect(jsonPath("$.receiver.username").value(b.getUsername()))
                .andExpect(jsonPath("$.status").value("pending"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.expiresAt").exists())
                .andExpect(jsonPath("$.battleId").doesNotExist())
                // El rival NO debe ver con qué equipo se le reta
                .andExpect(jsonPath("$.teamId").doesNotExist())
                .andExpect(jsonPath("$.senderTeamId").doesNotExist())
                .andExpect(jsonPath("$.team").doesNotExist());
    }

    @Test
    void send_toYourself_returns400() throws Exception {
        Trainer a = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);

        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(a.getId(), teamA)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void send_toUnknownOrDeletedTrainer_returns404() throws Exception {
        Trainer a = newTrainer();
        Trainer gone = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        trainerService.deleteTrainer(gone.getId(),
                new gal.usc.etse.es.servicios.model.dto.DeleteAccountRequest(PASSWORD));

        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(UUID.randomUUID(), teamA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(gone.getId(), teamA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void send_withTeamThatIsNotYoursOrDoesNotExist_returns404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamOfB = createTeam(b, TEAM_BLASTOISE);

        // Equipo de otra persona
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(b.getId(), teamOfB)))
                .andExpect(status().isNotFound());
        // Equipo inexistente
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(b.getId(), UUID.randomUUID())))
                .andExpect(status().isNotFound());
    }

    @Test
    void send_invalidBodies() throws Exception {
        Trainer a = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);

        // Sin cuerpo -> 400
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON)).andExpect(status().isBadRequest());
        // Falta el trainerId -> 422
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content("{\"teamId\":\"%s\"}".formatted(teamA)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.trainerId").exists());
        // trainerId mal formado -> 400
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON)
                        .content("{\"trainerId\":\"no-uuid\",\"teamId\":\"%s\"}".formatted(teamA)))
                .andExpect(status().isBadRequest());
        // Falta el teamId -> 422
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content("{\"trainerId\":\"%s\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.teamId").exists());
        // teamId mal formado -> 400
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON)
                        .content("{\"trainerId\":\"%s\",\"teamId\":\"no-uuid\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void send_duplicatePendingToTheSameTrainer_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        send(a, b, teamA);

        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(b.getId(), teamA)))
                .andExpect(status().isConflict());
    }

    @Test
    void send_whenTheOtherAlreadyInvitedYou_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        send(b, a, teamB);

        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(b.getId(), teamA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("acepta")));
    }

    @Test
    void send_maximumOf10PendingSent_the11thIs409_andCancellingFreesASlot() throws Exception {
        Trainer a = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        List<Trainer> targets = newTrainers(11);

        String first = null;
        for (int i = 0; i < 10; i++) {
            String id = send(a, targets.get(i), teamA);
            if (i == 0) first = id;
        }
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(targets.get(10).getId(), teamA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("10")));

        mockMvc.perform(delete(INVITES + "/{id}", first).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(targets.get(10).getId(), teamA)))
                .andExpect(status().isCreated());
    }

    @Test
    void send_afterThePreviousOneWasDeclined_canInviteAgain() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String id = send(a, b, teamA);
        mockMvc.perform(post(INVITES + "/{id}/decline", id).with(as(b))).andExpect(status().isNoContent());

        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(b.getId(), teamA)))
                .andExpect(status().isCreated());
    }

    @Test
    void send_withoutToken_returns401() throws Exception {
        mockMvc.perform(post(INVITES).contentType(JSON).content(invite(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  GET /me/battle-invites?direction=IN|OUT  (bandejas)
    // ======================================================================

    @Test
    void list_defaultsToReceived_andOutShowsSent() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String id = send(a, b, teamA);

        // Sin parámetro = IN (recibidas)
        mockMvc.perform(get(INVITES).with(as(b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(get(INVITES).param("direction", "IN").with(as(b)))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get(INVITES).param("direction", "OUT").with(as(a)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        // El que invita no la tiene en IN; el invitado no la tiene en OUT; un tercero no ve nada
        mockMvc.perform(get(INVITES).with(as(a))).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(INVITES).param("direction", "OUT").with(as(b))).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(INVITES).with(as(c))).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(INVITES).param("direction", "OUT").with(as(c))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void list_newestFirst_andOnlyPending() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        Trainer d = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String first = send(a, b, teamA);
        String second = send(a, c, teamA);
        String third = send(a, d, teamA);

        mockMvc.perform(get(INVITES).param("direction", "OUT").with(as(a)))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(third))
                .andExpect(jsonPath("$[1].id").value(second))
                .andExpect(jsonPath("$[2].id").value(first));

        // Una cancelada o rechazada deja de aparecer en las bandejas
        mockMvc.perform(delete(INVITES + "/{id}", second).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(post(INVITES + "/{id}/decline", first).with(as(b))).andExpect(status().isNoContent());
        mockMvc.perform(get(INVITES).param("direction", "OUT").with(as(a)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(third));
    }

    @Test
    void list_invalidDirection_returns400() throws Exception {
        Trainer a = newTrainer();

        mockMvc.perform(get(INVITES).param("direction", "received").with(as(a)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(INVITES).param("direction", "sent").with(as(a)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(INVITES)).andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  GET /me/battle-invites/{id}
    // ======================================================================

    @Test
    void get_bothParticipantsCanSeeIt_thirdPartyAndUnknownGet404() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String id = send(a, b, teamA);

        mockMvc.perform(get(INVITES + "/{id}", id).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("pending"));
        mockMvc.perform(get(INVITES + "/{id}", id).with(as(b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("pending"));
        mockMvc.perform(get(INVITES + "/{id}", id).with(as(c))).andExpect(status().isNotFound());
        mockMvc.perform(get(INVITES + "/{id}", UUID.randomUUID()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(get(INVITES + "/{id}", "no-uuid").with(as(a))).andExpect(status().isBadRequest());
    }

    // ======================================================================
    //  POST /me/battle-invites/{id}/accept
    // ======================================================================

    @Test
    void accept_createsTheBattle_senderIsP1_andSenderSeesAcceptedWithBattleId() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        String id = send(a, b, teamA);

        String response = bodyOf(mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("accepted"))
                .andExpect(jsonPath("$.battleId").exists()));
        String battleId = read(response, "$.battleId");

        // El retador, haciendo polling de su invitación, descubre el combate
        mockMvc.perform(get(INVITES + "/{id}", id).with(as(a)))
                .andExpect(jsonPath("$.status").value("accepted"))
                .andExpect(jsonPath("$.battleId").value(battleId));
        // El combate existe, el retador es P1 y el invitado P2
        mockMvc.perform(get(API + "/battles/{id}", battleId).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.you").value("p1"))
                .andExpect(jsonPath("$.phase").value("waiting-actions"));
        mockMvc.perform(get(API + "/battles/{id}", battleId).with(as(b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.you").value("p2"));
        // Y la invitación ya no aparece en las bandejas de pendientes
        mockMvc.perform(get(INVITES).with(as(b))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void accept_bySenderOrThirdParty_returns404_andInviteStaysPending() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamC = createTeam(c, TEAM_VENUSAUR);
        String id = send(a, b, teamA);

        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(a)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(c)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamC)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get(INVITES + "/{id}", id).with(as(b)))
                .andExpect(jsonPath("$.status").value("pending"));
    }

    @Test
    void accept_withTeamThatIsNotYours_returns404_andCanRetryWithTheRightOne() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        String id = send(a, b, teamA);

        // Intenta aceptar con el equipo del retador
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(INVITES + "/{id}", id).with(as(b)))
                .andExpect(jsonPath("$.status").value("pending"));
        // Con el suyo, sí
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isOk());
    }

    @Test
    void accept_invalidBodiesUnknownInviteAndRepeatedAccept() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        String id = send(a, b, teamA);

        // Sin cuerpo -> 400 ; sin teamId -> 422 ; teamId mal formado -> 400
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON).content("{}"))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON).content("{\"teamId\":\"x\"}"))
                .andExpect(status().isBadRequest());
        // Invitación desconocida -> 404
        mockMvc.perform(post(INVITES + "/{id}/accept", UUID.randomUUID()).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isNotFound());

        // Aceptar dos veces -> la segunda 409 (ya se aceptó), y sigue habiendo UN solo combate
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isOk());
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("ya se aceptó")));
        org.assertj.core.api.Assertions.assertThat(battleRegistry.activeOf(a.getId())).hasSize(1);
    }

    @Test
    void accept_afterDeclinedOrCancelled_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        UUID teamC = createTeam(c, TEAM_VENUSAUR);
        String declined = send(a, b, teamA);
        String cancelled = send(a, c, teamA);
        mockMvc.perform(post(INVITES + "/{id}/decline", declined).with(as(b))).andExpect(status().isNoContent());
        mockMvc.perform(delete(INVITES + "/{id}", cancelled).with(as(a))).andExpect(status().isNoContent());

        mockMvc.perform(post(INVITES + "/{id}/accept", declined).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("rechaz")));
        mockMvc.perform(post(INVITES + "/{id}/accept", cancelled).with(as(c)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamC)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("cancel")));
    }

    @Test
    void accept_whenSenderDeletedTheirTeam_returns409_andInviteBecomesCancelled() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        String id = send(a, b, teamA);
        mockMvc.perform(delete(API + "/me/teams/{id}", teamA).with(as(a))).andExpect(status().isNoContent());

        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("equipo del retador")));
        mockMvc.perform(get(INVITES + "/{id}", id).with(as(b)))
                .andExpect(jsonPath("$.status").value("cancelled"));
        org.assertj.core.api.Assertions.assertThat(battleRegistry.activeOf(b.getId())).isEmpty();
    }

    @Test
    void accept_whenSenderIsAlreadyInAnotherBattle_returns409_andInviteStaysPending() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer rival = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        UUID teamRival = createTeam(rival, TEAM_VENUSAUR);
        String id = send(a, b, teamA);
        startBattle(a, teamA, rival, teamRival);       // a ya está combatiendo

        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isConflict());
        mockMvc.perform(get(INVITES + "/{id}", id).with(as(b)))
                .andExpect(jsonPath("$.status").value("pending"));
        org.assertj.core.api.Assertions.assertThat(battleRegistry.activeOf(b.getId())).isEmpty();
    }

    @Test
    void accept_whenTheInvitedIsAlreadyInAnotherBattle_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer rival = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        UUID teamRival = createTeam(rival, TEAM_VENUSAUR);
        String id = send(a, b, teamA);
        startBattle(b, teamB, rival, teamRival);

        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                        .content("{\"teamId\":\"%s\"}".formatted(teamB)))
                .andExpect(status().isConflict());
        org.assertj.core.api.Assertions.assertThat(battleRegistry.activeOf(a.getId())).isEmpty();
    }

    // ======================================================================
    //  POST /me/battle-invites/{id}/decline  y  DELETE /me/battle-invites/{id}
    // ======================================================================

    @Test
    void decline_byInvited_returns204_andSenderSeesDeclined() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String id = send(a, b, teamA);

        mockMvc.perform(post(INVITES + "/{id}/decline", id).with(as(b))).andExpect(status().isNoContent());

        mockMvc.perform(get(INVITES + "/{id}", id).with(as(a)))
                .andExpect(jsonPath("$.status").value("declined"))
                .andExpect(jsonPath("$.battleId").doesNotExist());
    }

    @Test
    void decline_bySenderThirdPartyUnknownOrRepeated() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String id = send(a, b, teamA);

        // El retador no puede rechazar su propia invitación (para eso está cancelar) ni un tercero
        mockMvc.perform(post(INVITES + "/{id}/decline", id).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(post(INVITES + "/{id}/decline", id).with(as(c))).andExpect(status().isNotFound());
        mockMvc.perform(post(INVITES + "/{id}/decline", UUID.randomUUID()).with(as(b))).andExpect(status().isNotFound());
        mockMvc.perform(post(INVITES + "/{id}/decline", "no-uuid").with(as(b))).andExpect(status().isBadRequest());

        mockMvc.perform(post(INVITES + "/{id}/decline", id).with(as(b))).andExpect(status().isNoContent());
        mockMvc.perform(post(INVITES + "/{id}/decline", id).with(as(b))).andExpect(status().isConflict());
    }

    @Test
    void decline_afterAccepted_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        String id = send(a, b, teamA);
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                .content("{\"teamId\":\"%s\"}".formatted(teamB))).andExpect(status().isOk());

        mockMvc.perform(post(INVITES + "/{id}/decline", id).with(as(b))).andExpect(status().isConflict());
    }

    @Test
    void cancel_bySender_returns204_andInvitedSeesCancelled() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String id = send(a, b, teamA);

        mockMvc.perform(delete(INVITES + "/{id}", id).with(as(a))).andExpect(status().isNoContent());

        mockMvc.perform(get(INVITES + "/{id}", id).with(as(b)))
                .andExpect(jsonPath("$.status").value("cancelled"));
    }

    @Test
    void cancel_byInvitedThirdPartyUnknownOrRepeated() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        String id = send(a, b, teamA);

        // El invitado no cancela (rechaza) ni un tercero
        mockMvc.perform(delete(INVITES + "/{id}", id).with(as(b))).andExpect(status().isNotFound());
        mockMvc.perform(delete(INVITES + "/{id}", id).with(as(c))).andExpect(status().isNotFound());
        mockMvc.perform(delete(INVITES + "/{id}", UUID.randomUUID()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(delete(INVITES + "/{id}", "no-uuid").with(as(a))).andExpect(status().isBadRequest());

        mockMvc.perform(delete(INVITES + "/{id}", id).with(as(a))).andExpect(status().isNoContent());
        mockMvc.perform(delete(INVITES + "/{id}", id).with(as(a))).andExpect(status().isConflict());
    }

    @Test
    void cancel_afterAccepted_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        String id = send(a, b, teamA);
        mockMvc.perform(post(INVITES + "/{id}/accept", id).with(as(b)).contentType(JSON)
                .content("{\"teamId\":\"%s\"}".formatted(teamB))).andExpect(status().isOk());

        mockMvc.perform(delete(INVITES + "/{id}", id).with(as(a))).andExpect(status().isConflict());
    }

    @Test
    void inviteEndpoints_withoutToken_return401() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get(INVITES + "/{id}", id)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(INVITES + "/{id}/accept", id).contentType(JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(INVITES + "/{id}/decline", id)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(INVITES + "/{id}", id)).andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  Auxiliares
    // ======================================================================

    private static String invite(UUID trainerId, UUID teamId) {
        return "{\"trainerId\":\"%s\",\"teamId\":\"%s\"}".formatted(trainerId, teamId);
    }

    // from invita a to con el equipo dado y devuelve el id de la invitación
    private String send(Trainer from, Trainer to, UUID team) throws Exception {
        ResultActions result = mockMvc.perform(post(INVITES).with(as(from)).contentType(JSON)
                        .content(invite(to.getId(), team)))
                .andExpect(status().isCreated());
        return read(bodyOf(result), "$.id");
    }

    // ---- Recuperados de trabajo sin commit (blobs huérfanos de git) ----

    // A7: quien ya está en un combate no puede lanzar más retos
    @Test
    void send_whileYouAreInABattle_returns409() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        startBattle(a, teamA, b, createTeam(b, TEAM_BLASTOISE));

        mockMvc.perform(post(INVITES).with(as(a)).contentType(JSON).content(invite(c.getId(), teamA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:duelmon:error:battle-conflict"));
    }
}
