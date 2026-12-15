package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Casos de /api/v1/battles que no cubre BattleControllerIntegrationTest: errores de entrada, acceso de
// quien no participa, turnos desfasados, acciones repetidas y sondeo (polling) de eventos.
// Combate de partida: P1 = Charizard (rápido) contra P2 = Blastoise, un Pokémon cada uno.
class BattleControllerValidationIntegrationTest extends ApiTestBase {

    private static final String BATTLES = API + "/battles";

    private Trainer p1;
    private Trainer p2;
    private Trainer outsider;
    private UUID battleId;

    @BeforeEach
    void startBattleBetweenTwoRealTrainers() throws Exception {
        p1 = newTrainer();
        p2 = newTrainer();
        outsider = newTrainer();
        battleId = startBattle(p1, createTeam(p1, TEAM_CHARIZARD), p2, createTeam(p2, TEAM_BLASTOISE));
    }

    // ======================================================================
    //  GET /battles/{id}
    // ======================================================================

    @Test
    void view_eachPlayerSeesTheirOwnPerspective() throws Exception {
        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.battleId").value(battleId.toString()))
                .andExpect(jsonPath("$.you").value("p1"))
                .andExpect(jsonPath("$.phase").value("waiting-actions"))
                .andExpect(jsonPath("$.turn").value(1))
                .andExpect(jsonPath("$.actionRequired").value(true))
                .andExpect(jsonPath("$.waitingForOpponent").value(false))
                .andExpect(jsonPath("$.winner").doesNotExist())
                .andExpect(jsonPath("$.opponent.active.speciesId").value("blastoise"));
        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p2)))
                .andExpect(jsonPath("$.you").value("p2"))
                .andExpect(jsonPath("$.opponent.active.speciesId").value("charizard"));
    }

    @Test
    void view_nonParticipantUnknownBattleMalformedIdAndNoToken() throws Exception {
        // Quien no participa recibe 404 (no se revela que el combate existe)
        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(outsider))).andExpect(status().isNotFound());
        mockMvc.perform(get(BATTLES + "/{id}", UUID.randomUUID()).with(as(p1))).andExpect(status().isNotFound());
        mockMvc.perform(get(BATTLES + "/{id}", "no-uuid").with(as(p1))).andExpect(status().isBadRequest());
        mockMvc.perform(get(BATTLES + "/{id}", battleId)).andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  GET /battles/{id}/events  (polling)
    // ======================================================================

    @Test
    void events_firstPollReturnsTheStartOfTheBattle_andPollingFromLastSeqReturnsNothingNew() throws Exception {
        String first = bodyOf(mockMvc.perform(get(BATTLES + "/{id}/events", battleId).param("after", "0").with(as(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("waiting-actions"))
                .andExpect(jsonPath("$.turn").value(1))
                .andExpect(jsonPath("$.actionRequired").value(true))
                .andExpect(jsonPath("$.events").isArray())
                .andExpect(jsonPath("$.events[0].seq").exists()));
        int lastSeq = read(first, "$.lastSeq");

        mockMvc.perform(get(BATTLES + "/{id}/events", battleId).param("after", String.valueOf(lastSeq)).with(as(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(0))
                .andExpect(jsonPath("$.lastSeq").value(lastSeq));
    }

    @Test
    void events_afterDefaultsToZero_andAFutureSeqReturnsNothing() throws Exception {
        mockMvc.perform(get(BATTLES + "/{id}/events", battleId).with(as(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(org.hamcrest.Matchers.greaterThan(0)));
        mockMvc.perform(get(BATTLES + "/{id}/events", battleId).param("after", "99999").with(as(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(0));
    }

    @Test
    void events_invalidAfterNonParticipantAndUnknownBattle() throws Exception {
        mockMvc.perform(get(BATTLES + "/{id}/events", battleId).param("after", "-1").with(as(p1)))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(BATTLES + "/{id}/events", battleId).param("after", "abc").with(as(p1)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(BATTLES + "/{id}/events", battleId).with(as(outsider))).andExpect(status().isNotFound());
        mockMvc.perform(get(BATTLES + "/{id}/events", UUID.randomUUID()).with(as(p1))).andExpect(status().isNotFound());
        mockMvc.perform(get(BATTLES + "/{id}/events", battleId)).andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  POST /battles/{id}/actions
    // ======================================================================

    @Test
    void action_valid_returns202_andTheSubmitterWaitsForTheOpponent() throws Exception {
        action(p1, battleId, "move", 0, 1).andExpect(status().isAccepted());

        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p1)))
                .andExpect(jsonPath("$.actionRequired").value(false))
                .andExpect(jsonPath("$.waitingForOpponent").value(true))
                .andExpect(jsonPath("$.turn").value(1));
        // El rival sigue teniendo que actuar y NO sabe qué eligió p1
        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p2)))
                .andExpect(jsonPath("$.actionRequired").value(true))
                .andExpect(jsonPath("$.waitingForOpponent").value(false));
    }

    @Test
    void action_whenBothPlayersAct_theTurnIsResolvedAndAdvances() throws Exception {
        action(p1, battleId, "move", 1, 1).andExpect(status().isAccepted());   // earthquake
        action(p2, battleId, "move", 3, 1).andExpect(status().isAccepted());   // body-slam

        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p1)))
                .andExpect(jsonPath("$.turn").value(2))
                .andExpect(jsonPath("$.phase").value("waiting-actions"))
                .andExpect(jsonPath("$.actionRequired").value(true));
    }

    @Test
    void action_theSamePlayerTwiceInTheSameTurn_returns409() throws Exception {
        action(p1, battleId, "move", 0, 1).andExpect(status().isAccepted());

        action(p1, battleId, "move", 1, 1).andExpect(status().isConflict());
    }

    @Test
    void action_wrongTurn_returns409() throws Exception {
        action(p1, battleId, "move", 0, 2).andExpect(status().isConflict());
        action(p1, battleId, "move", 0, 99).andExpect(status().isConflict());
    }

    @Test
    void action_illegalMoveOrSwitchIndex_returns400() throws Exception {
        // Solo hay 4 movimientos (0..3)
        action(p1, battleId, "move", 4, 1).andExpect(status().isBadRequest());
        action(p1, battleId, "move", 99, 1).andExpect(status().isBadRequest());
        // Con un solo Pokémon no hay a quién cambiar: ni el índice del activo ni uno fuera del equipo
        action(p1, battleId, "switch", 0, 1).andExpect(status().isBadRequest());
        action(p1, battleId, "switch", 5, 1).andExpect(status().isBadRequest());

        // Ninguna acción ilegal consumió el turno: sigue pudiendo actuar
        action(p1, battleId, "move", 0, 1).andExpect(status().isAccepted());
    }

    @Test
    void action_invalidBodies() throws Exception {
        // Sin cuerpo y JSON roto -> 400
        mockMvc.perform(post(BATTLES + "/{id}/actions", battleId).with(as(p1)).contentType(JSON))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(BATTLES + "/{id}/actions", battleId).with(as(p1)).contentType(JSON).content("{no"))
                .andExpect(status().isBadRequest());
        // Tipo que no existe -> 400
        mockMvc.perform(post(BATTLES + "/{id}/actions", battleId).with(as(p1)).contentType(JSON)
                        .content("{\"type\":\"dance\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isBadRequest());
        // Falta el tipo -> 422
        mockMvc.perform(post(BATTLES + "/{id}/actions", battleId).with(as(p1)).contentType(JSON)
                        .content("{\"index\":0,\"turn\":1}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.type").exists());
        // Índice negativo -> 422 ; turno 0 o negativo -> 422
        action(p1, battleId, "move", -1, 1).andExpect(status().isUnprocessableContent());
        action(p1, battleId, "move", 0, 0).andExpect(status().isUnprocessableContent());
        action(p1, battleId, "move", 0, -3).andExpect(status().isUnprocessableContent());
        // Índice o turno que no son números -> 400
        mockMvc.perform(post(BATTLES + "/{id}/actions", battleId).with(as(p1)).contentType(JSON)
                        .content("{\"type\":\"move\",\"index\":\"cero\",\"turn\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void action_typeIsCaseInsensitive() throws Exception {
        mockMvc.perform(post(BATTLES + "/{id}/actions", battleId).with(as(p1)).contentType(JSON)
                        .content("{\"type\":\"MOVE\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void action_nonParticipantUnknownBattleAndNoToken() throws Exception {
        action(outsider, battleId, "move", 0, 1).andExpect(status().isNotFound());
        action(p1, UUID.randomUUID(), "move", 0, 1).andExpect(status().isNotFound());
        mockMvc.perform(post(BATTLES + "/{id}/actions", battleId).contentType(JSON)
                        .content("{\"type\":\"move\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isUnauthorized());
        // La acción del intruso no afectó al combate
        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p1)))
                .andExpect(jsonPath("$.waitingForOpponent").value(false));
    }

    @Test
    void action_afterTheBattleEnded_returns409() throws Exception {
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", battleId).with(as(p1))).andExpect(status().isNoContent());

        action(p2, battleId, "move", 0, 1).andExpect(status().isConflict());
        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p2)))
                .andExpect(jsonPath("$.phase").value("finished"))
                .andExpect(jsonPath("$.winner").value("p2"))
                .andExpect(jsonPath("$.actionRequired").value(false));
    }

    // ======================================================================
    //  POST /battles/{id}/forfeit
    // ======================================================================

    @Test
    void forfeit_nonParticipantUnknownAndNoToken() throws Exception {
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", battleId).with(as(outsider))).andExpect(status().isNotFound());
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", UUID.randomUUID()).with(as(p1))).andExpect(status().isNotFound());
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", "no-uuid").with(as(p1))).andExpect(status().isBadRequest());
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", battleId)).andExpect(status().isUnauthorized());
        // Nada de lo anterior terminó el combate
        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p1)))
                .andExpect(jsonPath("$.phase").value("waiting-actions"));
    }

    @Test
    void forfeit_theLoserLosesAndTheOpponentIsTheWinner_inBothSlots() throws Exception {
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", battleId).with(as(p2))).andExpect(status().isNoContent());

        mockMvc.perform(get(BATTLES + "/{id}", battleId).with(as(p1)))
                .andExpect(jsonPath("$.phase").value("finished"))
                .andExpect(jsonPath("$.winner").value("p1"));
    }

    @Test
    void forfeit_eventsContainTheEndOfTheBattle() throws Exception {
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", battleId).with(as(p1))).andExpect(status().isNoContent());

        mockMvc.perform(get(BATTLES + "/{id}/events", battleId).with(as(p2)))
                .andExpect(jsonPath("$.phase").value("finished"))
                .andExpect(jsonPath("$.winner").value("p2"))
                .andExpect(jsonPath("$.actionRequired").value(false));
    }

    // ======================================================================
    //  Auxiliares
    // ======================================================================

    private ResultActions action(Trainer who, UUID battle, String type, int index, int turn) throws Exception {
        return mockMvc.perform(post(BATTLES + "/{id}/actions", battle).with(as(who)).contentType(JSON)
                .content("{\"type\":\"%s\",\"index\":%d,\"turn\":%d}".formatted(type, index, turn)));
    }

    // ---- Recuperados de trabajo sin commit (blobs huérfanos de git) ----

    @Test
    void active_returnsMyBattleView_forBothPlayers() throws Exception {
        mockMvc.perform(get(BATTLES + "/active").with(as(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.battleId").value(battleId.toString()))
                .andExpect(jsonPath("$.you").value("p1"))
                .andExpect(jsonPath("$.opponent.active.speciesId").value("blastoise"));
        mockMvc.perform(get(BATTLES + "/active").with(as(p2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.battleId").value(battleId.toString()))
                .andExpect(jsonPath("$.you").value("p2"));
    }

    @Test
    void active_withoutBattle_returns204_andWithoutToken401() throws Exception {
        // Quien no está en ningún combate recibe 204 sin cuerpo
        mockMvc.perform(get(BATTLES + "/active").with(as(outsider)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mockMvc.perform(get(BATTLES + "/active")).andExpect(status().isUnauthorized());
    }

    @Test
    void active_afterTheBattleEnds_returns204() throws Exception {
        mockMvc.perform(post(BATTLES + "/{id}/forfeit", battleId).with(as(p1))).andExpect(status().isNoContent());

        mockMvc.perform(get(BATTLES + "/active").with(as(p1))).andExpect(status().isNoContent());
        mockMvc.perform(get(BATTLES + "/active").with(as(p2))).andExpect(status().isNoContent());
    }

    @Test
    void events_typesAreKebabCase_likeTheRestOfTheApi() throws Exception {
        String body = bodyOf(mockMvc.perform(get(BATTLES + "/{id}/events", battleId).param("after", "0").with(as(p1)))
                .andExpect(status().isOk())
                // El primer evento de todo combate
                .andExpect(jsonPath("$.events[0].event.type").value("battle-started")));

        // Todos los tipos en minúsculas con guiones: sin mayúsculas ni "$" del nombre de la clase
        java.util.List<String> types = read(body, "$.events[*].event.type");
        org.junit.jupiter.api.Assertions.assertFalse(types.isEmpty());
        for (String type : types) {
            org.junit.jupiter.api.Assertions.assertTrue(type.matches("[a-z]+(-[a-z]+)*"),
                    "El tipo de evento no está en kebab-case: " + type);
        }
    }
}
