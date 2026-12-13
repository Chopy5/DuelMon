package gal.usc.etse.es.servicios;

import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.PlayerSlot;
import gal.usc.etse.es.servicios.model.dto.BattleView;
import gal.usc.etse.es.servicios.model.dto.TeamRequest;
import gal.usc.etse.es.servicios.model.dto.TeamResponse;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import gal.usc.etse.es.servicios.repository.PokemonTeamRepository;
import gal.usc.etse.es.servicios.service.BattleRegistry;
import gal.usc.etse.es.servicios.service.BattleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class BattleControllerIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PokemonTeamRepository teamRepository;

    @Autowired
    private BattleService battleService;

    @Autowired
    private BattleRegistry battleRegistry;

    private MockMvc mockMvc;
    private final List<UUID> createdTeamIds = new ArrayList<>();
    private final List<UUID> createdBattleIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void tearDown() {
        for (UUID battleId : createdBattleIds) {
            battleRegistry.remove(battleId);
        }
        createdBattleIds.clear();

        if (!createdTeamIds.isEmpty()) {
            teamRepository.deleteAllById(createdTeamIds);
            createdTeamIds.clear();
        }
    }

    @Test
    void fullHttpBattleFlowWithForcedSwitchPollingAndValidationErrors() throws Exception {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();

        // P1: Charizard (Flamethrower 100% precisión, 4x vs Parasect, más rápido)
        UUID team1Id = createTeam(p1, new TeamRequest(
                "Equipo Fuego",
                List.of(new TeamRequest.TeamPokemonRequest(
                        "charizard",
                        List.of("flamethrower", "earthquake", "slash", "fire-blast")
                ))
        ));

        // P2: Parasect (cae de 1 golpe ante Flamethrower) + Blastoise en banquillo
        UUID team2Id = createTeam(p2, new TeamRequest(
                "Equipo Dos",
                List.of(
                        new TeamRequest.TeamPokemonRequest(
                                "parasect",
                                List.of("body-slam", "slash", "mega-drain", "toxic")
                        ),
                        new TeamRequest.TeamPokemonRequest(
                                "blastoise",
                                List.of("surf", "ice-beam", "earthquake", "body-slam")
                        )
                )
        ));

        UUID battleId = battleService.createBattle(BattleMode.USER_TEAMS, p1, team1Id, p2, team2Id);
        createdBattleIds.add(battleId);

        // Intruso recibe 404 (no revelamos existencia del combate)
        mockMvc.perform(get("/api/v1/battles/{id}", battleId).with(player(intruder)))
                .andExpect(status().isNotFound());

        // Vista inicial desde P1 (los enums se serializan como slug en minúsculas)
        mockMvc.perform(get("/api/v1/battles/{id}", battleId).with(player(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("waiting-actions"))
                .andExpect(jsonPath("$.turn").value(1))
                .andExpect(jsonPath("$.you").value("p1"))
                .andExpect(jsonPath("$.actionRequired").value(true))
                .andExpect(jsonPath("$.opponent.active.speciesId").value("parasect"))
                .andExpect(jsonPath("$.opponent.teamSize").value(2))
                .andExpect(jsonPath("$.opponent.remaining").value(2));

        // Polling inicial (after=0) devuelve BattleStarted, SwitchedIn x2 y TurnStarted
        MvcResult poll1 = mockMvc.perform(get("/api/v1/battles/{id}/events", battleId)
                        .with(player(p1))
                        .param("after", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(4))
                .andReturn();
        int seqAfterStart = objectMapper.readTree(poll1.getResponse().getContentAsString()).get("lastSeq").asInt();

        // Acción ilegal: índice de movimiento inexistente -> 400 Bad Request
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"move\",\"index\":9,\"turn\":1}"))
                .andExpect(status().isBadRequest());

        // Turno desfasado -> 409 Conflict
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"move\",\"index\":0,\"turn\":2}"))
                .andExpect(status().isConflict());

        // P1 envía Flamethrower (slot 0) -> 202 Accepted
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"move\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isAccepted());

        // P1 intenta enviar segunda acción en el mismo turno -> 409 Conflict
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"move\",\"index\":1,\"turn\":1}"))
                .andExpect(status().isConflict());

        // P2 envía acción -> turno 1 se resuelve, Parasect cae, fase pasa a WAITING_SWITCH
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p2))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"move\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isAccepted());

        // P1 no debe actuar en WAITING_SWITCH -> 409 Conflict
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"move\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isConflict());

        // P2 intenta cambiar al slot debilitado (0) -> 400 Bad Request
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p2))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"switch\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isBadRequest());

        // P2 cambia a Blastoise (slot 1) -> avanza a turno 2
        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p2))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"switch\",\"index\":1,\"turn\":1}"))
                .andExpect(status().isAccepted());

        MvcResult viewAfterSwitch = mockMvc.perform(get("/api/v1/battles/{id}", battleId)
                        .with(player(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("waiting-actions"))
                .andExpect(jsonPath("$.turn").value(2))
                .andExpect(jsonPath("$.opponent.active.speciesId").value("blastoise"))
                .andExpect(jsonPath("$.opponent.remaining").value(1))
                .andReturn();

        BattleView parsedView = objectMapper.readValue(viewAfterSwitch.getResponse().getContentAsString(), BattleView.class);
        assertThat(parsedView.phase()).isEqualTo(BattlePhase.WAITING_ACTIONS);

        // Polling incremental desde seqAfterStart solo trae los eventos nuevos
        mockMvc.perform(get("/api/v1/battles/{id}/events", battleId)
                        .with(player(p1))
                        .param("after", String.valueOf(seqAfterStart)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turn").value(2))
                .andExpect(jsonPath("$.events").isNotEmpty());
    }

    @Test
    void forfeitEndsBattleAndRejectsFurtherActions() throws Exception {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        UUID team1Id = createTeam(p1, new TeamRequest(
                "P1",
                List.of(new TeamRequest.TeamPokemonRequest(
                        "venusaur",
                        List.of("razor-leaf", "sleep-powder", "leech-seed", "body-slam")
                ))
        ));
        UUID team2Id = createTeam(p2, new TeamRequest(
                "P2",
                List.of(new TeamRequest.TeamPokemonRequest(
                        "blastoise",
                        List.of("surf", "ice-beam", "earthquake", "body-slam")
                ))
        ));

        UUID battleId = battleService.createBattle(BattleMode.USER_TEAMS, p1, team1Id, p2, team2Id);
        createdBattleIds.add(battleId);

        // P1 se rinde -> 204 No Content, gana P2
        mockMvc.perform(post("/api/v1/battles/{id}/forfeit", battleId).with(player(p1)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/battles/{id}", battleId).with(player(p2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("finished"))
                .andExpect(jsonPath("$.winner").value("p2"));

        // Rendirse de nuevo o enviar acción tras terminar -> 409 Conflict
        mockMvc.perform(post("/api/v1/battles/{id}/forfeit", battleId).with(player(p2)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/battles/{id}/actions", battleId)
                        .with(player(p2))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"move\",\"index\":0,\"turn\":1}"))
                .andExpect(status().isConflict());

        BattleView view = battleService.getView(battleId, p1);
        assertThat(view.winner()).isEqualTo(PlayerSlot.P2);
    }

    private UUID createTeam(UUID ownerId, TeamRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/me/teams")
                        .with(player(ownerId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        TeamResponse response = objectMapper.readValue(result.getResponse().getContentAsString(), TeamResponse.class);
        createdTeamIds.add(response.id());
        return response.id();
    }

    // Simula una petición autenticada con un JWT cuyo sub (authentication.getName()) es el id del jugador
    private static RequestPostProcessor player(UUID id) {
        return jwt().jwt(j -> j.subject(id.toString()));
    }
}
