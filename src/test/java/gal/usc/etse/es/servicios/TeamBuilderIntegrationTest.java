package gal.usc.etse.es.servicios;

import gal.usc.etse.es.servicios.model.battle.BattleAction;
import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattleUpdate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class TeamBuilderIntegrationTest {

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
    void fullCrudLifecycleAndOwnerIsolation() throws Exception {
        UUID player1 = UUID.randomUUID();
        UUID player2 = UUID.randomUUID();

        TeamRequest createRequest = new TeamRequest(
                "Equipo Kanto",
                List.of(
                        new TeamRequest.TeamPokemonRequest(
                                "venusaur",
                                List.of("razor-leaf", "sleep-powder", "leech-seed", "body-slam")
                        ),
                        new TeamRequest.TeamPokemonRequest(
                                "6", // también acepta número de Pokédex
                                List.of("flamethrower", "earthquake", "slash", "fire-blast")
                        )
                )
        );

        MvcResult createResult = mockMvc.perform(post("/api/v1/me/teams")
                        .with(player(player1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("Equipo Kanto"))
                .andExpect(jsonPath("$.ownerId").value(player1.toString()))
                .andExpect(jsonPath("$.pokemon.length()").value(2))
                .andExpect(jsonPath("$.pokemon[0].speciesId").value("venusaur"))
                .andExpect(jsonPath("$.pokemon[0].finalStats.hp").value(155))
                .andExpect(jsonPath("$.pokemon[0].finalStats.atk").value(102))
                .andExpect(jsonPath("$.pokemon[0].finalStats.spa").value(120))
                .andExpect(jsonPath("$.pokemon[0].moves.length()").value(4))
                .andExpect(jsonPath("$.pokemon[1].speciesId").value("charizard"))
                .andReturn();

        TeamResponse created = objectMapper.readValue(createResult.getResponse().getContentAsString(), TeamResponse.class);
        createdTeamIds.add(created.id());

        // GET list para player1 y aislamiento para player2
        mockMvc.perform(get("/api/v1/me/teams").with(player(player1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(created.id().toString()));

        mockMvc.perform(get("/api/v1/me/teams").with(player(player2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // GET por ID: player1 ve su equipo, player2 recibe 404
        mockMvc.perform(get("/api/v1/me/teams/{id}", created.id()).with(player(player1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.id().toString()));

        mockMvc.perform(get("/api/v1/me/teams/{id}", created.id()).with(player(player2)))
                .andExpect(status().isNotFound());

        // PUT actualiza nombre y sustituye los Pokémon (probando orphanRemoval + @OrderColumn)
        TeamRequest updateRequest = new TeamRequest(
                "Equipo Kanto v2",
                List.of(
                        new TeamRequest.TeamPokemonRequest(
                                "blastoise",
                                List.of("surf", "ice-beam", "earthquake", "body-slam")
                        )
                )
        );

        mockMvc.perform(put("/api/v1/me/teams/{id}", created.id())
                        .with(player(player1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Equipo Kanto v2"))
                .andExpect(jsonPath("$.pokemon.length()").value(1))
                .andExpect(jsonPath("$.pokemon[0].speciesId").value("blastoise"))
                .andExpect(jsonPath("$.pokemon[0].moves[0].id").value("surf"));

        // player2 no puede borrar equipo ajeno
        mockMvc.perform(delete("/api/v1/me/teams/{id}", created.id()).with(player(player2)))
                .andExpect(status().isNotFound());

        // player1 sí puede borrarlo
        mockMvc.perform(delete("/api/v1/me/teams/{id}", created.id()).with(player(player1)))
                .andExpect(status().isNoContent());

        createdTeamIds.remove(created.id());

        mockMvc.perform(get("/api/v1/me/teams/{id}", created.id()).with(player(player1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void validationRulesRejectIllegalTeamsWith422AndErrorsList() throws Exception {
        UUID player = UUID.randomUUID();

        // Equipo vacío
        TeamRequest emptyTeam = new TeamRequest("Vacío", List.of());
        mockMvc.perform(post("/api/v1/me/teams")
                        .with(player(player))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(emptyTeam)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0]").value("The team must have at least 1 Pokémon."));

        // Especie duplicada + 3 movimientos + movimiento ilegal + movimiento duplicado
        TeamRequest illegalTeam = new TeamRequest(
                "Ilegal",
                List.of(
                        new TeamRequest.TeamPokemonRequest(
                                "venusaur",
                                List.of("flamethrower", "razor-leaf", "razor-leaf")
                        ),
                        new TeamRequest.TeamPokemonRequest(
                                "venusaur",
                                List.of("razor-leaf", "sleep-powder", "leech-seed", "body-slam")
                        )
                )
        );

        mockMvc.perform(post("/api/v1/me/teams")
                        .with(player(player))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(illegalTeam)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors.length()").value(4));

        // Especie inexistente -> 404
        TeamRequest unknownSpecies = new TeamRequest(
                "Desconocido",
                List.of(new TeamRequest.TeamPokemonRequest("missingno", List.of("surf", "bite", "toxic", "reflect")))
        );
        mockMvc.perform(post("/api/v1/me/teams")
                        .with(player(player))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unknownSpecies)))
                .andExpect(status().isNotFound());
    }

    @Test
    void savedTeamsCanBeSelectedToStartAndResolveBattle() throws Exception {
        UUID player1 = UUID.randomUUID();
        UUID player2 = UUID.randomUUID();

        TeamRequest req1 = new TeamRequest(
                "Team P1",
                List.of(new TeamRequest.TeamPokemonRequest(
                        "venusaur",
                        List.of("razor-leaf", "sleep-powder", "leech-seed", "body-slam")
                ))
        );
        TeamRequest req2 = new TeamRequest(
                "Team P2",
                List.of(new TeamRequest.TeamPokemonRequest(
                        "charizard",
                        List.of("flamethrower", "earthquake", "slash", "fire-blast")
                ))
        );

        UUID team1Id = createTeamAndTrack(player1, req1);
        UUID team2Id = createTeamAndTrack(player2, req2);

        UUID battleId = battleService.createBattle(BattleMode.USER_TEAMS, player1, team1Id, player2, team2Id);
        createdBattleIds.add(battleId);

        BattleView view = battleService.getView(battleId, player1);
        assertThat(view.own().team()).hasSize(1);
        assertThat(view.own().team().getFirst().speciesId()).isEqualTo("venusaur");
        assertThat(view.own().team().getFirst().maxHp()).isEqualTo(155);
        assertThat(view.own().team().getFirst().moves()).hasSize(4);
        assertThat(view.opponent().active().speciesId()).isEqualTo("charizard");

        // Resolvemos el turno 1 usando BattleEngine (segunda iteración)
        battleService.submitAction(battleId, player1, 1, new BattleAction.UseMove(3)); // body-slam
        battleService.submitAction(battleId, player2, 1, new BattleAction.UseMove(2)); // slash

        BattleView p1After = battleService.getView(battleId, player1);
        BattleView p2After = battleService.getView(battleId, player2);
        BattleUpdate update = battleService.poll(battleId, player1, 0);

        assertThat(p1After.turn()).isEqualTo(2);
        assertThat(p1After.phase()).isEqualTo(BattlePhase.WAITING_ACTIONS);
        assertThat(p1After.own().team().getFirst().hp()).isLessThan(155);
        assertThat(p2After.own().team().getFirst().moves().get(2).pp())
                .isLessThan(p2After.own().team().getFirst().moves().get(2).maxPp());
        assertThat(update.entries()).isNotEmpty();

        // El equipo guardado en BD permanece intacto (con sus stats y PP originales)
        mockMvc.perform(get("/api/v1/me/teams/{id}", team2Id).with(player(player2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pokemon[0].moves[2].pp").value(20));
    }

    private UUID createTeamAndTrack(UUID playerId, TeamRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/me/teams")
                        .with(player(playerId))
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
