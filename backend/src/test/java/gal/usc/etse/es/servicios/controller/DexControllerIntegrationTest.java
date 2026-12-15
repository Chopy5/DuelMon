package gal.usc.etse.es.servicios.controller;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;

// Pokédex (/dex), avatares (/avatars) y recursos estáticos. TODO esto es público: ningún test lleva token.
// Los datos esperados salen de src/main/resources/data (80 especies y 69 movimientos).
@SpringBootTest
class DexControllerIntegrationTest {

    private static final String DEX = "/api/v1/dex";

    @Autowired
    private WebApplicationContext context;

    // El filtro de ETag es un bean (HttpCacheConfig) pero MockMvc no añade solo los filtros del contexto: se lo ponemos
    @Autowired
    private ShallowEtagHeaderFilter etagFilter;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(etagFilter)
                .apply(springSecurity())
                .build();
    }

    // ======================================================================
    //  GET /dex/species
    // ======================================================================

    @Test
    void species_isPublic_andReturnsTheFirstPageWithDefaults() throws Exception {
        mockMvc.perform(get(DEX + "/species"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.totalElements").value(80))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content.length()").value(80));
    }

    @Test
    void species_summaryHasTheExpectedFields() throws Exception {
        mockMvc.perform(get(DEX + "/species").param("prefix", "charizard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value("charizard"))
                .andExpect(jsonPath("$.content[0].number").value(6))
                .andExpect(jsonPath("$.content[0].name").value("Charizard"))
                .andExpect(jsonPath("$.content[0].primaryType").value("fire"))
                .andExpect(jsonPath("$.content[0].secondaryType").value("flying"))
                .andExpect(jsonPath("$.content[0].stats.hp").value(78))
                .andExpect(jsonPath("$.content[0].stats.spa").value(109))
                .andExpect(jsonPath("$.content[0].baseStatTotal").value(534))   // 78+84+78+109+85+100
                .andExpect(jsonPath("$.content[0].sprites").exists())
                // El resumen NO lleva los movimientos (están en otro endpoint)
                .andExpect(jsonPath("$.content[0].moves").doesNotExist())
                .andExpect(jsonPath("$.content[0].learnset").doesNotExist());
    }

    @Test
    void species_filterByPrefix_isCaseInsensitive() throws Exception {
        mockMvc.perform(get(DEX + "/species").param("prefix", "BLAST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("blastoise"));
        mockMvc.perform(get(DEX + "/species").param("prefix", "b"))
                .andExpect(jsonPath("$.content[*].id", Matchers.hasItems("blastoise", "butterfree", "beedrill")));
    }

    @Test
    void species_prefixWithoutMatches_returnsEmptyPage() throws Exception {
        mockMvc.perform(get(DEX + "/species").param("prefix", "zzzz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void species_filterByType_returnsOnlyThatType_inEitherSlot() throws Exception {
        // Hay 7 especies de tipo fuego en los datos
        mockMvc.perform(get(DEX + "/species").param("type", "fire"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.content[*].id",
                        Matchers.hasItems("charizard", "ninetales", "arcanine", "rapidash", "magmar", "flareon", "moltres")));
        // "flying" aparece como tipo secundario de Charizard: también cuenta
        mockMvc.perform(get(DEX + "/species").param("type", "flying"))
                .andExpect(jsonPath("$.content[*].id", Matchers.hasItem("charizard")));
    }

    @Test
    void species_typeAcceptsAnyCase() throws Exception {
        for (String value : new String[]{"fire", "FIRE", "Fire"}) {
            mockMvc.perform(get(DEX + "/species").param("type", value))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(7));
        }
    }

    @Test
    void species_prefixAndTypeCombined() throws Exception {
        mockMvc.perform(get(DEX + "/species").param("prefix", "char").param("type", "fire"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("charizard"));
        // Prefijo de un Pokémon de fuego pero tipo que no tiene -> nada
        mockMvc.perform(get(DEX + "/species").param("prefix", "char").param("type", "water"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void species_blankTypeIsIgnored_likeNoFilter() throws Exception {
        mockMvc.perform(get(DEX + "/species").param("type", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(80));
    }

    @Test
    void species_pagination() throws Exception {
        mockMvc.perform(get(DEX + "/species").param("size", "30").param("page", "0"))
                .andExpect(jsonPath("$.content.length()").value(30))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.totalElements").value(80));
        mockMvc.perform(get(DEX + "/species").param("size", "30").param("page", "2"))
                .andExpect(jsonPath("$.content.length()").value(20))   // 80 = 30 + 30 + 20
                .andExpect(jsonPath("$.page").value(2));
        // Página fuera de rango: vacía, no error
        mockMvc.perform(get(DEX + "/species").param("size", "30").param("page", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
        // Tamaño 1
        mockMvc.perform(get(DEX + "/species").param("size", "1"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalPages").value(80));
    }

    @Test
    void species_pagesDoNotOverlap() throws Exception {
        String first = mockMvc.perform(get(DEX + "/species").param("size", "5").param("page", "0"))
                .andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(get(DEX + "/species").param("size", "5").param("page", "1"))
                .andReturn().getResponse().getContentAsString();

        String idFirstPage = com.jayway.jsonpath.JsonPath.read(first, "$.content[0].id");
        java.util.List<String> idsSecond = com.jayway.jsonpath.JsonPath.read(second, "$.content[*].id");
        org.assertj.core.api.Assertions.assertThat(idsSecond).doesNotContain(idFirstPage).hasSize(5);
    }

    @Test
    void species_invalidParameters() throws Exception {
        // Tamaño fuera de 1..100 -> 422 ; página negativa -> 422
        mockMvc.perform(get(DEX + "/species").param("size", "0")).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(DEX + "/species").param("size", "101")).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(DEX + "/species").param("page", "-1")).andExpect(status().isUnprocessableContent());
        // El máximo (100) vale
        mockMvc.perform(get(DEX + "/species").param("size", "100")).andExpect(status().isOk());
        // Prefijo de más de 50 caracteres -> 422
        mockMvc.perform(get(DEX + "/species").param("prefix", "a".repeat(51)))
                .andExpect(status().isUnprocessableContent());
        // Tipo que no existe -> 400 con la lista de valores válidos en el detalle
        mockMvc.perform(get(DEX + "/species").param("type", "banana"))
                .andExpect(status().isBadRequest());
        // Números que no son números -> 400
        mockMvc.perform(get(DEX + "/species").param("page", "abc")).andExpect(status().isBadRequest());
        mockMvc.perform(get(DEX + "/species").param("size", "x")).andExpect(status().isBadRequest());
    }

    // ======================================================================
    //  GET /dex/species/{id}
    // ======================================================================

    @Test
    void speciesById_returnsFullDetail() throws Exception {
        mockMvc.perform(get(DEX + "/species/{id}", "charizard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("charizard"))
                .andExpect(jsonPath("$.number").value(6))
                .andExpect(jsonPath("$.name").value("Charizard"))
                .andExpect(jsonPath("$.sprites").exists());
    }

    @Test
    void speciesById_isCaseInsensitive() throws Exception {
        mockMvc.perform(get(DEX + "/species/{id}", "CHARIZARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("charizard"));
    }

    @Test
    void speciesById_unknown_returns404() throws Exception {
        mockMvc.perform(get(DEX + "/species/{id}", "missingno"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void speciesById_idLongerThan50_returns422() throws Exception {
        mockMvc.perform(get(DEX + "/species/{id}", "a".repeat(51)))
                .andExpect(status().isUnprocessableContent());
    }

    // ======================================================================
    //  GET /dex/species/{id}/moves
    // ======================================================================

    @Test
    void speciesMoves_returnsTheLearnsetOfThatSpecies() throws Exception {
        // Charizard aprende 15 movimientos en los datos
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(15))
                .andExpect(jsonPath("$[*].id", Matchers.hasItems("flamethrower", "fire-blast", "earthquake", "slash")))
                .andExpect(jsonPath("$[*].id", Matchers.not(Matchers.hasItem("surf"))));
    }

    @Test
    void speciesMoves_filters() throws Exception {
        // Por tipo: de los movimientos de Charizard, solo 2 son de fuego
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard").param("type", "fire"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].id", Matchers.containsInAnyOrder("flamethrower", "fire-blast")));
        // Por categoría: 3 de estado (reflect, swords-dance, toxic)
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard").param("category", "status"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].id", Matchers.containsInAnyOrder("reflect", "swords-dance", "toxic")));
        // Por prefijo
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard").param("prefix", "FIRE"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("fire-blast"));
        // Combinados
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard")
                        .param("type", "fire").param("category", "special").param("prefix", "flame"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("flamethrower"));
        // Filtros que no coinciden con nada -> lista vacía, no error
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard").param("type", "water"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void speciesMoves_unknownSpeciesAndInvalidFilters() throws Exception {
        mockMvc.perform(get(DEX + "/species/{id}/moves", "missingno")).andExpect(status().isNotFound());
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard").param("type", "banana"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard").param("category", "banana"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(DEX + "/species/{id}/moves", "charizard").param("prefix", "a".repeat(51)))
                .andExpect(status().isUnprocessableContent());
    }

    // ======================================================================
    //  GET /dex/moves  y  GET /dex/moves/{id}
    // ======================================================================

    @Test
    void moves_listAndPagination() throws Exception {
        mockMvc.perform(get(DEX + "/moves"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(69))
                .andExpect(jsonPath("$.content.length()").value(69))
                .andExpect(jsonPath("$.size").value(100));
        mockMvc.perform(get(DEX + "/moves").param("size", "20").param("page", "3"))
                .andExpect(jsonPath("$.content.length()").value(9))   // 69 = 20*3 + 9
                .andExpect(jsonPath("$.totalPages").value(4));
    }

    @Test
    void moves_filters() throws Exception {
        mockMvc.perform(get(DEX + "/moves").param("type", "fire"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].id",
                        Matchers.containsInAnyOrder("flamethrower", "fire-blast", "fire-punch")));
        mockMvc.perform(get(DEX + "/moves").param("category", "status"))
                .andExpect(jsonPath("$.totalElements").value(21));
        mockMvc.perform(get(DEX + "/moves").param("prefix", "fire"))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get(DEX + "/moves").param("prefix", "fire").param("category", "special"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("fire-blast"));
    }

    @Test
    void moves_invalidParameters() throws Exception {
        mockMvc.perform(get(DEX + "/moves").param("size", "0")).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(DEX + "/moves").param("size", "101")).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(DEX + "/moves").param("page", "-1")).andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(DEX + "/moves").param("type", "banana")).andExpect(status().isBadRequest());
        mockMvc.perform(get(DEX + "/moves").param("category", "banana")).andExpect(status().isBadRequest());
        mockMvc.perform(get(DEX + "/moves").param("prefix", "a".repeat(51))).andExpect(status().isUnprocessableContent());
    }

    @Test
    void moveById_returnsAllTheFields() throws Exception {
        mockMvc.perform(get(DEX + "/moves/{id}", "flamethrower"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("flamethrower"))
                .andExpect(jsonPath("$.name").value("Flamethrower"))
                .andExpect(jsonPath("$.type").value("fire"))
                .andExpect(jsonPath("$.category").value("special"))
                .andExpect(jsonPath("$.power").value(90))
                .andExpect(jsonPath("$.accuracy").value(100))
                .andExpect(jsonPath("$.pp").value(15))
                .andExpect(jsonPath("$.priority").value(0))
                .andExpect(jsonPath("$.target").value("foe"))
                .andExpect(jsonPath("$.effects").isArray());
    }

    @Test
    void moveById_statusMoveHasNoPower_andUnknownIs404() throws Exception {
        mockMvc.perform(get(DEX + "/moves/{id}", "agility"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("status"))
                .andExpect(jsonPath("$.power").doesNotExist());
        mockMvc.perform(get(DEX + "/moves/{id}", "hadouken")).andExpect(status().isNotFound());
        mockMvc.perform(get(DEX + "/moves/{id}", "a".repeat(51))).andExpect(status().isUnprocessableContent());
    }

    // ======================================================================
    //  Caché HTTP: Cache-Control + ETag + 304
    // ======================================================================

    @Test
    void dexResponses_carryCacheControlAndEtag_andSupportConditionalRequests() throws Exception {
        String[] paths = {DEX + "/species", DEX + "/species/charizard", DEX + "/species/charizard/moves",
                DEX + "/moves", DEX + "/moves/flamethrower"};

        for (String path : paths) {
            MvcResult first = mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", Matchers.containsString("no-cache")))
                    .andExpect(header().string("Cache-Control", Matchers.containsString("public")))
                    .andExpect(header().exists("ETag"))
                    .andReturn();
            String etag = first.getResponse().getHeader("ETag");

            // Con el mismo ETag el servidor responde 304 sin cuerpo
            mockMvc.perform(get(path).header("If-None-Match", etag))
                    .andExpect(status().isNotModified());
            // Con un ETag distinto, el contenido completo
            mockMvc.perform(get(path).header("If-None-Match", "\"otro-etag\""))
                    .andExpect(status().isOk());
        }
    }

    // ======================================================================
    //  GET /avatars  y recursos estáticos
    // ======================================================================

    @Test
    void avatars_isPublic_listsTheCatalogue_withDefaultAvatarAndUrls() throws Exception {
        mockMvc.perform(get("/api/v1/avatars"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(Matchers.greaterThan(1)))
                .andExpect(jsonPath("$[*].id", Matchers.hasItem("red")))
                .andExpect(jsonPath("$[0].id").exists())
                .andExpect(jsonPath("$[0].url").value(Matchers.endsWith(".png")))
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-cache")))
                .andExpect(header().exists("ETag"));
    }

    @Test
    void avatars_isSortedById() throws Exception {
        String body = mockMvc.perform(get("/api/v1/avatars")).andReturn().getResponse().getContentAsString();
        java.util.List<String> ids = com.jayway.jsonpath.JsonPath.read(body, "$[*].id");

        org.assertj.core.api.Assertions.assertThat(ids).isSorted();
        org.assertj.core.api.Assertions.assertThat(ids).doesNotHaveDuplicates();
    }

    @Test
    void avatars_conditionalRequestReturns304() throws Exception {
        String etag = mockMvc.perform(get("/api/v1/avatars")).andReturn().getResponse().getHeader("ETag");

        mockMvc.perform(get("/api/v1/avatars").header("If-None-Match", etag))
                .andExpect(status().isNotModified());
    }

    @Test
    void avatarById_isPublic_hasEtag_andUnknownReturns404() throws Exception {
        String etag = mockMvc.perform(get("/api/v1/avatars/red"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("red"))
                .andExpect(header().exists("ETag"))
                .andReturn().getResponse().getHeader("ETag");

        mockMvc.perform(get("/api/v1/avatars/red").header("If-None-Match", etag))
                .andExpect(status().isNotModified());
        mockMvc.perform(get("/api/v1/avatars/no-existe")).andExpect(status().isNotFound());
    }

    @Test
    void staticResources_areServedWithoutToken_andCachedForADay() throws Exception {
        mockMvc.perform(get("/static/avatars/red.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("Cache-Control", Matchers.containsString("max-age=86400")))
                .andExpect(header().string("Cache-Control", Matchers.containsString("public")));
        mockMvc.perform(get("/static/cries/0006.ogg"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/static/sprites/back/0006.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
    }

    @Test
    void staticResources_unknownFile_returns404() throws Exception {
        mockMvc.perform(get("/static/avatars/no-existe.png")).andExpect(status().isNotFound());
        mockMvc.perform(get("/static/cries/9999.ogg")).andExpect(status().isNotFound());
        // La ruta antigua sin /static ya no es pública ni sirve ficheros
        mockMvc.perform(get("/avatars/red.png")).andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  Rutas privadas siguen protegidas aunque haya rutas públicas
    // ======================================================================

    @Test
    void dexIsPublic_butOnlyForGet() throws Exception {
        // Una ruta que no es del dex ni pública exige token
        mockMvc.perform(get("/api/v1/trainers").param("name", "ab")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/teams")).andExpect(status().isUnauthorized());
        // Escribir en el dex no está permitido sin token
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(DEX + "/species"))
                .andExpect(status().isUnauthorized());
    }

    // ---- Recuperados de trabajo sin commit (blobs huérfanos de git) ----

    @Test
    void typesCategoriesAndAvatarById_haveEtag_andRevalidateWith304() throws Exception {
        for (String path : new String[]{DEX + "/types", DEX + "/move-categories", "/api/v1/avatars/red"}) {
            String etag = mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(header().exists("ETag"))
                    .andReturn().getResponse().getHeader("ETag");

            // Con el mismo ETag el servidor no manda el cuerpo
            mockMvc.perform(get(path).header("If-None-Match", etag))
                    .andExpect(status().isNotModified());
        }
    }

    @Test
    void staticResources_oldPathsWithoutStaticPrefix_areNoLongerPublic() throws Exception {
        // Los archivos solo se sirven bajo /static: la ruta antigua ya no es pública (sin token -> 401)
        mockMvc.perform(get("/avatars/red.png")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/cries/0006.ogg")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/sprites/back/0006.png")).andExpect(status().isUnauthorized());
    }


    @Test
    void types_isPublic_andListsEveryPokemonType() throws Exception {
        mockMvc.perform(get(DEX + "/types"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-cache")))
                .andExpect(header().string("Cache-Control", Matchers.containsString("public")))
                .andExpect(jsonPath("$.length()").value(PokemonType.values().length))
                .andExpect(jsonPath("$").value(Matchers.hasItems("fire", "water", "grass")));
    }

    @Test
    void moveCategories_isPublic_andListsEveryCategory() throws Exception {
        mockMvc.perform(get(DEX + "/move-categories"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-cache")))
                .andExpect(header().string("Cache-Control", Matchers.containsString("public")))
                .andExpect(jsonPath("$.length()").value(MoveClass.values().length))
                .andExpect(jsonPath("$").value(Matchers.hasItems("physical", "special", "status")));
    }

    @Test
    void typesAndCategories_acceptedByTheFilters() throws Exception {
        // Lo que devuelve la lista se puede usar tal cual como filtro
        mockMvc.perform(get(DEX + "/species").param("type", "fire"))
                .andExpect(status().isOk());
        mockMvc.perform(get(DEX + "/moves").param("category", "special"))
                .andExpect(status().isOk());
    }
}
