package gal.usc.etse.es.servicios;

import com.jayway.jsonpath.JsonPath;
import gal.usc.etse.es.servicios.config.RateLimitingInterceptor;
import gal.usc.etse.es.servicios.model.battle.BattleSession;
import gal.usc.etse.es.servicios.model.dto.DeleteAccountRequest;
import gal.usc.etse.es.servicios.model.entity.Avatar;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import gal.usc.etse.es.servicios.repository.AvatarRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import gal.usc.etse.es.servicios.service.AvatarService;
import gal.usc.etse.es.servicios.service.BattleRegistry;
import gal.usc.etse.es.servicios.service.BattleService;
import gal.usc.etse.es.servicios.service.TrainerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Base común de los tests de integración nuevos.
//  - Usa la BD real (igual que los demás tests) y la cadena de filtros de seguridad completa.
//  - Crea entrenadores REALES directamente en la BD (sin pasar por /auth/register -> no gasta el límite de 5/min).
//  - Antes de cada test vacía el limitador de peticiones (si no, los tests se pisan entre sí con 429).
//  - Después de cada test limpia combates en memoria y da de baja las cuentas creadas.
@SpringBootTest
abstract class ApiTestBase {

    protected static final String API = "/api/v1";
    protected static final String PASSWORD = "Password123";
    protected static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    // Equipos legales que ya usan los otros tests (Gen 1)
    protected static final String TEAM_CHARIZARD = """
            {"name":"Fuego","pokemon":[{"speciesId":"charizard","moves":["flamethrower","earthquake","slash","fire-blast"]}]}""";
    protected static final String TEAM_BLASTOISE = """
            {"name":"Agua","pokemon":[{"speciesId":"blastoise","moves":["surf","ice-beam","earthquake","body-slam"]}]}""";
    protected static final String TEAM_VENUSAUR = """
            {"name":"Planta","pokemon":[{"speciesId":"venusaur","moves":["razor-leaf","sleep-powder","leech-seed","body-slam"]}]}""";

    // BCrypt es lento: se calcula una sola vez para todos los entrenadores de prueba
    private static String passwordHash;

    @Autowired protected WebApplicationContext context;
    @Autowired protected TrainerRepository trainerRepository;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected AvatarService avatarService;
    @Autowired protected AvatarRepository avatarRepository;
    @Autowired protected TrainerService trainerService;
    @Autowired protected BattleService battleService;
    @Autowired protected BattleRegistry battleRegistry;
    @Autowired protected RateLimitingInterceptor rateLimitingInterceptor;

    protected MockMvc mockMvc;
    private final List<Trainer> trainers = new ArrayList<>();

    @BeforeEach
    void baseSetUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        rateLimitingInterceptor.reset();
    }

    @AfterEach
    void baseTearDown() {
        for (Trainer t : trainers) {
            // 1) Combates en memoria fuera (si no, deleteTrainer rechaza el borrado con 409)
            for (BattleSession s : battleRegistry.activeOf(t.getId())) {
                battleRegistry.remove(s.getId());
            }
            // 2) Baja de la cuenta: anonimiza y borra equipos, amistades y tokens
            try {
                trainerService.deleteTrainer(t.getId(), new DeleteAccountRequest(PASSWORD));
            } catch (Exception ignored) {
                // Ya estaba borrada o el test le cambió la contraseña: nada que limpiar
            }
        }
        trainers.clear();
        rateLimitingInterceptor.reset();
    }

    // ---------- Entrenadores ----------

    protected Trainer newTrainer() {
        return newTrainer("t" + shortId());
    }

    protected Trainer newTrainer(String username) {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        Trainer t = trainerRepository.saveAndFlush(new Trainer(
                username, username.toLowerCase() + "@test.local", passwordHash, avatarRepository.findById(Avatar.DEFAULT_ID).orElseThrow()));
        trainers.add(t);
        return t;
    }

    protected List<Trainer> newTrainers(int count) {
        List<Trainer> list = new ArrayList<>();
        for (int i = 0; i < count; i++) list.add(newTrainer());
        return list;
    }

    protected static String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    // Petición autenticada como ese entrenador (el sub del JWT es su UUID, como en producción)
    protected static RequestPostProcessor as(Trainer t) {
        return jwt().jwt(j -> j.subject(t.getId().toString()));
    }

    // Petición autenticada con un UUID cualquiera (para probar cuentas que no existen)
    protected static RequestPostProcessor asId(UUID id) {
        return jwt().jwt(j -> j.subject(id.toString()));
    }

    // ---------- Equipos y combates ----------

    protected UUID createTeam(Trainer owner, String teamJson) throws Exception {
        String body = mockMvc.perform(post(API + "/me/teams").with(as(owner))
                        .contentType(JSON).content(teamJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    protected UUID startBattle(Trainer p1, UUID team1, Trainer p2, UUID team2) {
        return battleService.createBattle(BattleMode.USER_TEAMS, p1.getId(), team1, p2.getId(), team2);
    }

    // ---------- Utilidades de respuesta ----------

    protected static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    protected static <T> T read(String json, String path) {
        return JsonPath.read(json, path);
    }

    protected static String quote(String s) {
        return "\"" + s + "\"";
    }
}
