package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Casos de /api/v1/me/teams que NO cubre TeamBuilderIntegrationTest: validación de entrada (422 con
// invalidFields), reglas del equipo (422 con errors), recursos inexistentes, límites y aislamiento entre dueños.
class TeamControllerValidationIntegrationTest extends ApiTestBase {

    private static final String TEAMS = API + "/me/teams";

    private static final String CHARIZARD_MOVES = "[\"flamethrower\",\"earthquake\",\"slash\",\"fire-blast\"]";

    // ======================================================================
    //  Creación correcta
    // ======================================================================

    @Test
    void create_trimsTheName_acceptsPokedexNumber_andNormalisesMoveNames() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"  Mi equipo  \",\"pokemon\":["
                + "{\"speciesId\":\"6\",\"moves\":[\"Flamethrower\",\"EARTHQUAKE\",\"slash\",\"Fire Blast\"]}]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Mi equipo"))
                .andExpect(jsonPath("$.pokemon[0].speciesId").value("charizard"))
                .andExpect(jsonPath("$.pokemon[0].moves.length()").value(4));
    }

    @Test
    void create_sixDifferentPokemon_isTheMaximumAndIsAccepted() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"Seis\",\"pokemon\":["
                + pokemon("charizard", CHARIZARD_MOVES) + ","
                + pokemon("venusaur", "[\"razor-leaf\",\"sleep-powder\",\"leech-seed\",\"body-slam\"]") + ","
                + pokemon("blastoise", "[\"surf\",\"ice-beam\",\"earthquake\",\"body-slam\"]") + ","
                + pokemon("parasect", "[\"body-slam\",\"slash\",\"mega-drain\",\"toxic\"]") + ","
                + pokemon("moltres", "[\"fire-blast\",\"toxic\",\"swift\",\"hyper-beam\"]") + ","
                + pokemon("arcanine", "[\"flamethrower\",\"body-slam\",\"swift\",\"reflect\"]")
                + "]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pokemon.length()").value(6));
    }

    // ======================================================================
    //  Validación de entrada (Bean Validation) -> 422 con invalidFields
    // ======================================================================

    @Test
    void create_nameProblems_return422() throws Exception {
        Trainer t = newTrainer();
        String oneOk = "[" + pokemon("charizard", CHARIZARD_MOVES) + "]";

        post(t, "{\"pokemon\":" + oneOk + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.name").exists());
        post(t, "{\"name\":\"\",\"pokemon\":" + oneOk + "}").andExpect(status().isUnprocessableContent());
        post(t, "{\"name\":\"   \",\"pokemon\":" + oneOk + "}").andExpect(status().isUnprocessableContent());
        post(t, "{\"name\":\"" + "n".repeat(101) + "\",\"pokemon\":" + oneOk + "}")
                .andExpect(status().isUnprocessableContent());
        // 100 caracteres justos sí valen
        post(t, "{\"name\":\"" + "n".repeat(100) + "\",\"pokemon\":" + oneOk + "}")
                .andExpect(status().isCreated());
    }

    @Test
    void create_pokemonListProblems_return422() throws Exception {
        Trainer t = newTrainer();

        // Lista ausente o nula
        post(t, "{\"name\":\"x\"}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.pokemon").exists());
        post(t, "{\"name\":\"x\",\"pokemon\":null}").andExpect(status().isUnprocessableContent());
        // Más de 6 Pokémon
        post(t, "{\"name\":\"x\",\"pokemon\":[" + String.join(",", java.util.Collections.nCopies(7,
                pokemon("charizard", CHARIZARD_MOVES))) + "]}")
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void create_pokemonEntryProblems_return422() throws Exception {
        Trainer t = newTrainer();

        // speciesId en blanco, ausente o demasiado largo
        post(t, "{\"name\":\"x\",\"pokemon\":[{\"speciesId\":\"\",\"moves\":" + CHARIZARD_MOVES + "}]}")
                .andExpect(status().isUnprocessableContent());
        post(t, "{\"name\":\"x\",\"pokemon\":[{\"moves\":" + CHARIZARD_MOVES + "}]}")
                .andExpect(status().isUnprocessableContent());
        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("a".repeat(51), CHARIZARD_MOVES) + "]}")
                .andExpect(status().isUnprocessableContent());
        // moves ausente / nulo
        post(t, "{\"name\":\"x\",\"pokemon\":[{\"speciesId\":\"charizard\"}]}")
                .andExpect(status().isUnprocessableContent());
        post(t, "{\"name\":\"x\",\"pokemon\":[{\"speciesId\":\"charizard\",\"moves\":null}]}")
                .andExpect(status().isUnprocessableContent());
        // Más de 4 movimientos
        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard",
                "[\"flamethrower\",\"earthquake\",\"slash\",\"fire-blast\",\"swift\"]") + "]}")
                .andExpect(status().isUnprocessableContent());
        // Movimiento en blanco o demasiado largo
        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard",
                "[\"flamethrower\",\"\",\"slash\",\"fire-blast\"]") + "]}")
                .andExpect(status().isUnprocessableContent());
        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard",
                "[\"flamethrower\",\"" + "m".repeat(51) + "\",\"slash\",\"fire-blast\"]") + "]}")
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void create_unreadableBodies_return400() throws Exception {
        Trainer t = newTrainer();

        post(t, "{no es json").andExpect(status().isBadRequest());
        post(t, "[]").andExpect(status().isBadRequest());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(TEAMS)
                        .with(as(t)).contentType(JSON))
                .andExpect(status().isBadRequest());
    }

    // ======================================================================
    //  Reglas del equipo (PokemonTeam.validate) -> 422 con la lista errors
    // ======================================================================

    @Test
    void create_emptyTeam_returns422WithExplanation() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"Vacio\",\"pokemon\":[]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0]").value("The team must have at least 1 Pokémon."));
    }

    @Test
    void create_duplicateSpecies_returns422() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"Repetido\",\"pokemon\":["
                + pokemon("charizard", CHARIZARD_MOVES) + "," + pokemon("charizard", CHARIZARD_MOVES) + "]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[*]", Matchers.hasItem(Matchers.containsString("already been included"))));
    }

    @Test
    void create_wrongNumberOfMoves_returns422() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard", "[\"flamethrower\",\"slash\",\"fire-blast\"]") + "]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[*]", Matchers.hasItem(Matchers.containsString("four moves"))));
        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard", "[]") + "]}")
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void create_duplicateMove_returns422() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard",
                "[\"flamethrower\",\"flamethrower\",\"slash\",\"fire-blast\"]") + "]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[*]", Matchers.hasItem(Matchers.containsString("duplicate move"))));
    }

    @Test
    void create_moveThatTheSpeciesCannotLearn_returns422() throws Exception {
        Trainer t = newTrainer();

        // Charizard no aprende Surf en los datos
        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard",
                "[\"flamethrower\",\"earthquake\",\"slash\",\"surf\"]") + "]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[*]", Matchers.hasItem(Matchers.containsString("can't learn"))));
    }

    @Test
    void create_severalProblemsAtOnce_areAllReportedTogether() throws Exception {
        Trainer t = newTrainer();

        // Especie repetida + movimiento que no aprende + movimiento repetido
        post(t, "{\"name\":\"x\",\"pokemon\":["
                + pokemon("charizard", "[\"flamethrower\",\"flamethrower\",\"slash\",\"surf\"]") + ","
                + pokemon("charizard", CHARIZARD_MOVES) + "]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.length()").value(Matchers.greaterThanOrEqualTo(3)));
    }

    @Test
    void create_unknownSpeciesOrMove_returns404() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("missingno", CHARIZARD_MOVES) + "]}")
                .andExpect(status().isNotFound());
        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard",
                "[\"flamethrower\",\"earthquake\",\"slash\",\"hadouken\"]") + "]}")
                .andExpect(status().isNotFound());
    }

    @Test
    void failedCreation_savesNothing() throws Exception {
        Trainer t = newTrainer();

        post(t, "{\"name\":\"x\",\"pokemon\":[" + pokemon("charizard",
                "[\"flamethrower\",\"earthquake\",\"slash\",\"surf\"]") + "]}")
                .andExpect(status().isUnprocessableContent());

        mockMvc.perform(get(TEAMS).with(as(t)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ======================================================================
    //  Límite de equipos
    // ======================================================================

    @Test
    void create_maximumOf30Teams_the31stIs400_andDeletingFreesASlot() throws Exception {
        Trainer t = newTrainer();
        UUID first = null;
        for (int i = 0; i < 30; i++) {
            UUID id = createTeam(t, TEAM_CHARIZARD);
            if (i == 0) first = id;
        }

        post(t, TEAM_CHARIZARD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("30")));

        mockMvc.perform(delete(TEAMS + "/{id}", first).with(as(t))).andExpect(status().isNoContent());
        post(t, TEAM_CHARIZARD).andExpect(status().isCreated());
    }

    @Test
    void teamLimit_isPerOwner() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        for (int i = 0; i < 30; i++) createTeam(a, TEAM_CHARIZARD);

        // a está al límite pero b empieza de cero
        post(b, TEAM_CHARIZARD).andExpect(status().isCreated());
    }

    // ======================================================================
    //  GET / PUT / DELETE por id
    // ======================================================================

    @Test
    void get_unknownOrMalformedId() throws Exception {
        Trainer t = newTrainer();

        mockMvc.perform(get(TEAMS + "/{id}", UUID.randomUUID()).with(as(t))).andExpect(status().isNotFound());
        mockMvc.perform(get(TEAMS + "/{id}", "no-uuid").with(as(t))).andExpect(status().isBadRequest());
    }

    @Test
    void put_replacesTheTeam_andInvalidPutLeavesTheOldOneUntouched() throws Exception {
        Trainer t = newTrainer();
        UUID id = createTeam(t, TEAM_CHARIZARD);

        // PUT inválido (movimiento que no aprende) -> 422 y el equipo sigue igual
        mockMvc.perform(put(TEAMS + "/{id}", id).with(as(t)).contentType(JSON)
                        .content("{\"name\":\"Roto\",\"pokemon\":[" + pokemon("charizard",
                                "[\"flamethrower\",\"earthquake\",\"slash\",\"surf\"]") + "]}"))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(TEAMS + "/{id}", id).with(as(t)))
                .andExpect(jsonPath("$.name").value("Fuego"))
                .andExpect(jsonPath("$.pokemon[0].speciesId").value("charizard"));

        // PUT válido -> cambia nombre y Pokémon
        mockMvc.perform(put(TEAMS + "/{id}", id).with(as(t)).contentType(JSON).content(TEAM_VENUSAUR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Planta"))
                .andExpect(jsonPath("$.pokemon.length()").value(1))
                .andExpect(jsonPath("$.pokemon[0].speciesId").value("venusaur"));
    }

    @Test
    void put_otherOwnersTeamOrUnknown_returns404_andPutWithoutBodyIs400() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID id = createTeam(a, TEAM_CHARIZARD);

        mockMvc.perform(put(TEAMS + "/{id}", id).with(as(b)).contentType(JSON).content(TEAM_VENUSAUR))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(TEAMS + "/{id}", UUID.randomUUID()).with(as(a)).contentType(JSON).content(TEAM_VENUSAUR))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(TEAMS + "/{id}", id).with(as(a)).contentType(JSON))
                .andExpect(status().isBadRequest());
        // El equipo de a no cambió
        mockMvc.perform(get(TEAMS + "/{id}", id).with(as(a)))
                .andExpect(jsonPath("$.name").value("Fuego"));
    }

    @Test
    void delete_ownTeam_thenItIsGone_andDeletingAgainIs404() throws Exception {
        Trainer t = newTrainer();
        UUID id = createTeam(t, TEAM_CHARIZARD);

        mockMvc.perform(delete(TEAMS + "/{id}", id).with(as(t))).andExpect(status().isNoContent());

        mockMvc.perform(get(TEAMS + "/{id}", id).with(as(t))).andExpect(status().isNotFound());
        mockMvc.perform(delete(TEAMS + "/{id}", id).with(as(t))).andExpect(status().isNotFound());
        mockMvc.perform(get(TEAMS).with(as(t))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void delete_otherOwnersTeamUnknownOrMalformed() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID id = createTeam(a, TEAM_CHARIZARD);

        mockMvc.perform(delete(TEAMS + "/{id}", id).with(as(b))).andExpect(status().isNotFound());
        mockMvc.perform(delete(TEAMS + "/{id}", UUID.randomUUID()).with(as(a))).andExpect(status().isNotFound());
        mockMvc.perform(delete(TEAMS + "/{id}", "no-uuid").with(as(a))).andExpect(status().isBadRequest());
        // El de a sigue ahí
        mockMvc.perform(get(TEAMS + "/{id}", id).with(as(a))).andExpect(status().isOk());
    }

    @Test
    void list_onlyShowsOwnTeams() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        createTeam(a, TEAM_CHARIZARD);
        createTeam(a, TEAM_VENUSAUR);
        createTeam(b, TEAM_BLASTOISE);

        mockMvc.perform(get(TEAMS).with(as(a))).andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get(TEAMS).with(as(b))).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void deletingATeam_doesNotAffectABattleAlreadyStartedWithIt() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        UUID battleId = startBattle(a, teamA, b, teamB);

        mockMvc.perform(delete(TEAMS + "/{id}", teamA).with(as(a))).andExpect(status().isNoContent());

        // El combate usa una copia del equipo: sigue vivo
        mockMvc.perform(get(API + "/battles/{id}", battleId).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("waiting-actions"));
    }

    @Test
    void teamEndpoints_withoutToken_return401() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get(TEAMS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(TEAMS + "/{id}", id)).andExpect(status().isUnauthorized());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(TEAMS)
                .contentType(JSON).content(TEAM_CHARIZARD)).andExpect(status().isUnauthorized());
        mockMvc.perform(put(TEAMS + "/{id}", id).contentType(JSON).content(TEAM_CHARIZARD))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(TEAMS + "/{id}", id)).andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  Auxiliares
    // ======================================================================

    private ResultActions post(Trainer owner, String json) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(TEAMS)
                .with(as(owner)).contentType(JSON).content(json));
    }

    private static String pokemon(String speciesId, String movesJsonArray) {
        return "{\"speciesId\":\"%s\",\"moves\":%s}".formatted(speciesId, movesJsonArray);
    }
}
