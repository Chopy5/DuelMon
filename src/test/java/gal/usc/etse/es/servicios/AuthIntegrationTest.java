package gal.usc.etse.es.servicios;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import gal.usc.etse.es.servicios.model.entity.RefreshToken;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.repository.RefreshTokenRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Tests de integración de la seguridad: usan la BD real (como los otros tests) y la cadena de filtros completa
@SpringBootTest
class AuthIntegrationTest {

    private static final String AUTH = "/api/v1/auth";
    private static final String ME = "/api/v1/trainers/me";
    private static final String PASSWORD = "Password123";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private TrainerRepository trainerRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Value("${duelmon.jwt.secret}")
    private String jwtSecret;

    private MockMvc mockMvc;

    // Cuentas creadas en cada test -> se dan de baja al terminar
    private final List<Account> accounts = new ArrayList<>();

    private record Account(UUID id, String username, String mail, String password) {}

    @BeforeEach
    void setUp() {
        // springSecurity() -> añade la cadena de filtros; sin ella no se probaría la seguridad
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void tearDown() throws Exception {
        // Baja de las cuentas de prueba (anonimiza y borra sus refresh tokens) para liberar el nombre
        for (Account a : accounts) {
            try {
                String access = login(a.username(), a.password()).accessToken();
                mockMvc.perform(delete(ME)
                        .header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"%s\"}".formatted(a.password())));
            } catch (Exception | AssertionError ignored) {
                // La cuenta ya estaba dada de baja o la contraseña cambió: nada que limpiar
            }
        }
        accounts.clear();
    }

    // ---------- Registro ----------

    @Test
    void register_returns201WithLocationAndNoTokens() throws Exception {
        String username = uniqueName();
        String mail = username + "@test.local";

        MvcResult result = mockMvc.perform(post(AUTH + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(username, mail, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.mail").value(mail))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        UUID id = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
        accounts.add(new Account(id, username, mail, PASSWORD));
        assertThat(result.getResponse().getHeader("Location")).endsWith("/api/v1/trainers/" + id);

        // En la BD se guarda el hash BCrypt, nunca la contraseña
        Trainer saved = trainerRepository.findById(id).orElseThrow();
        assertThat(saved.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
    }

    @Test
    void register_duplicateMailOrUsername_returns409() throws Exception {
        Account a = register();

        mockMvc.perform(post(AUTH + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(uniqueName(), a.mail(), PASSWORD)))
                .andExpect(status().isConflict());

        // El nombre se compara sin distinguir mayúsculas
        mockMvc.perform(post(AUTH + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(a.username().toUpperCase(), uniqueName() + "@test.local", PASSWORD)))
                .andExpect(status().isConflict());
    }

    @Test
    void register_invalidBody_returns422() throws Exception {
        mockMvc.perform(post(AUTH + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("x", "no-es-un-correo", "corta")))
                .andExpect(status().isUnprocessableContent());
    }

    // ---------- Login ----------

    @Test
    void login_byUsernameAndByMail_returnsTokens() throws Exception {
        Account a = register();

        for (String identifier : List.of(a.username(), a.mail())) {
            mockMvc.perform(post(AUTH + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody(identifier, PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty())
                    .andExpect(jsonPath("$.refreshToken").isNotEmpty());
        }
    }

    @Test
    void login_wrongPasswordAndUnknownUser_giveSameGenericError() throws Exception {
        Account a = register();

        MvcResult wrongPassword = mockMvc.perform(post(AUTH + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(a.username(), "otraContraseña1")))
                .andExpect(status().isUnauthorized())
                .andReturn();

        MvcResult unknownUser = mockMvc.perform(post(AUTH + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("no_existe_" + uniqueName(), PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andReturn();

        // Mismo mensaje -> no se revela qué cuentas existen
        String detail1 = JsonPath.read(wrongPassword.getResponse().getContentAsString(), "$.detail");
        String detail2 = JsonPath.read(unknownUser.getResponse().getContentAsString(), "$.detail");
        assertThat(detail1).isEqualTo(detail2);
    }

    // ---------- Petición protegida: 401 con cuerpo (RestAuthenticationEntryPoint) ----------

    @Test
    void protectedRoute_withoutToken_returns401WithProblemDetail() throws Exception {
        mockMvc.perform(get(ME))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("No autenticado"));
    }

    @Test
    void protectedRoute_withGarbageToken_returns401WithProblemDetail() throws Exception {
        // Camino 2: token presente pero inválido -> entry point de oauth2ResourceServer
        mockMvc.perform(get(ME).header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void protectedRoute_withExpiredToken_returns401WithProblemDetail() throws Exception {
        Account a = register();
        // Caducó hace 10 minutos (el decoder admite 60 s de margen)
        String expired = signedToken(a.id(), Instant.now().minusSeconds(3600), Instant.now().minusSeconds(600), jwtSecret);

        mockMvc.perform(get(ME).header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void protectedRoute_withTokenSignedWithOtherSecret_returns401() throws Exception {
        Account a = register();
        String forged = signedToken(a.id(), Instant.now(), Instant.now().plusSeconds(3600),
                "otra-clave-distinta-de-al-menos-32-bytes-0123456789");

        mockMvc.perform(get(ME).header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_withValidToken_returnsOwnProfile() throws Exception {
        Account a = register();
        Tokens t = login(a.username(), PASSWORD);

        mockMvc.perform(get(ME).header("Authorization", "Bearer " + t.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(a.id().toString()))
                .andExpect(jsonPath("$.username").value(a.username()));
    }

    @Test
    void teamsRoute_withoutToken_returns401() throws Exception {
        // Las rutas privadas exigen token
        mockMvc.perform(get("/api/v1/teams")).andExpect(status().isUnauthorized());
    }

    // ---------- Refresh ----------

    @Test
    void refresh_rotatesTokens_andOldRefreshTokenStopsWorking() throws Exception {
        Account a = register();
        Tokens first = login(a.username(), PASSWORD);

        MvcResult result = mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(first.refreshToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();
        String newRefresh = JsonPath.read(result.getResponse().getContentAsString(), "$.refreshToken");
        String newAccess = JsonPath.read(result.getResponse().getContentAsString(), "$.token");

        assertThat(newRefresh).isNotEqualTo(first.refreshToken());

        // El refresh token viejo ya no existe -> 401 (rotación)
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(first.refreshToken())))
                .andExpect(status().isUnauthorized());

        // En la BD el viejo se borró (delete, no revoke)
        assertThat(refreshTokenRepository.findByTokenAndRevokedFalse(first.refreshToken())).isEmpty();

        // El access token nuevo funciona
        mockMvc.perform(get(ME).header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk());
    }

    @Test
    void refresh_unknownToken_returns401() throws Exception {
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(UUID.randomUUID().toString())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_blankToken_returns422() throws Exception {
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody("")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void refresh_expiredToken_returns401() throws Exception {
        Account a = register();
        Trainer trainer = trainerRepository.findById(a.id()).orElseThrow();
        String expired = UUID.randomUUID().toString();
        refreshTokenRepository.save(new RefreshToken(expired, trainer, Instant.now().minusSeconds(60)));

        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(expired)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void severalDevices_haveIndependentRefreshTokens() throws Exception {
        Account a = register();
        Tokens device1 = login(a.username(), PASSWORD);
        Tokens device2 = login(a.username(), PASSWORD);

        // Renovar en el dispositivo 1 no afecta al 2 (no hay sesión única)
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(device1.refreshToken())))
                .andExpect(status().isOk());
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(device2.refreshToken())))
                .andExpect(status().isOk());
    }

    // ---------- Logout ----------

    @Test
    void logout_deletesRefreshToken_andIsIdempotent() throws Exception {
        Account a = register();
        Tokens t = login(a.username(), PASSWORD);

        mockMvc.perform(post(AUTH + "/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(t.refreshToken())))
                .andExpect(status().isNoContent());

        // Ya no se puede renovar con él
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(t.refreshToken())))
                .andExpect(status().isUnauthorized());

        // Repetir el logout sigue dando 204
        mockMvc.perform(post(AUTH + "/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(t.refreshToken())))
                .andExpect(status().isNoContent());
    }

    // ---------- Operaciones delicadas: contraseña actual ----------

    @Test
    void changePassword_needsCurrentPassword_andInvalidatesRefreshTokens() throws Exception {
        Account a = register();
        Tokens t = login(a.username(), PASSWORD);
        String auth = "Bearer " + t.accessToken();

        // Contraseña actual incorrecta -> 400 (WrongPasswordException), no 401
        mockMvc.perform(patch(ME).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"incorrecta1\",\"newPassword\":\"NuevaPassword1\"}"))
                .andExpect(status().isBadRequest());

        // Sin contraseña actual -> también 400
        mockMvc.perform(patch(ME).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"NuevaPassword1\"}"))
                .andExpect(status().isBadRequest());

        // Con la correcta -> 200
        mockMvc.perform(patch(ME).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"%s\",\"newPassword\":\"NuevaPassword1\"}".formatted(PASSWORD)))
                .andExpect(status().isOk());

        // Todos los refresh tokens del entrenador se borraron
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(t.refreshToken())))
                .andExpect(status().isUnauthorized());

        // La contraseña vieja ya no sirve y la nueva sí
        mockMvc.perform(post(AUTH + "/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(a.username(), PASSWORD)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(AUTH + "/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(a.username(), "NuevaPassword1")))
                .andExpect(status().isOk());

        // Para que tearDown pueda dar de baja la cuenta
        accounts.set(accounts.indexOf(a), new Account(a.id(), a.username(), a.mail(), "NuevaPassword1"));
    }

    @Test
    void changePassword_over72Characters_isRejected() throws Exception {
        Account a = register();
        Tokens t = login(a.username(), PASSWORD);

        // Arreglo 1 del Paso 4: newPassword limitado a 72
        mockMvc.perform(patch(ME).header("Authorization", "Bearer " + t.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(PASSWORD, "a".repeat(73))))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void changeMail_needsCurrentPassword() throws Exception {
        Account a = register();
        Tokens t = login(a.username(), PASSWORD);
        String auth = "Bearer " + t.accessToken();

        mockMvc.perform(patch(ME).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mail\":\"nuevo_%s@test.local\"}".formatted(uniqueName())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch(ME).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mail\":\"nuevo_%s@test.local\",\"currentPassword\":\"%s\"}".formatted(uniqueName(), PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void changeUsername_doesNotNeedPassword() throws Exception {
        Account a = register();
        Tokens t = login(a.username(), PASSWORD);

        String newName = uniqueName();
        mockMvc.perform(patch(ME).header("Authorization", "Bearer " + t.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\"}".formatted(newName)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(newName));

        accounts.set(accounts.indexOf(a), new Account(a.id(), newName, a.mail(), PASSWORD));
    }

    @Test
    void deleteAccount_needsPassword_andKillsSession() throws Exception {
        Account a = register();
        Tokens t = login(a.username(), PASSWORD);
        String auth = "Bearer " + t.accessToken();

        mockMvc.perform(delete(ME).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"incorrecta1\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete(ME).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"%s\"}".formatted(PASSWORD)))
                .andExpect(status().isNoContent());

        // Sin refresh tokens y sin poder volver a entrar
        mockMvc.perform(post(AUTH + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(t.refreshToken())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(AUTH + "/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(a.username(), PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    // ---------- Auxiliares ----------

    private record Tokens(String accessToken, String refreshToken) {}

    private Account register() throws Exception {
        String username = uniqueName();
        String mail = username + "@test.local";
        MvcResult result = mockMvc.perform(post(AUTH + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(username, mail, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
        Account account = new Account(id, username, mail, PASSWORD);
        accounts.add(account);
        return account;
    }

    private Tokens login(String identifier, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(AUTH + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(identifier, password)))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return new Tokens(JsonPath.read(body, "$.token"), JsonPath.read(body, "$.refreshToken"));
    }

    // Fabrica un JWT con el mismo formato que JwtService pero con las fechas y la clave que queramos
    private String signedToken(UUID trainerId, Instant issuedAt, Instant expiresAt, String secret) {
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("duelmon-api")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject(trainerId.toString())
                .claim("roles", List.of("USER"))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    // Nombre único por ejecución (solo letras, números y _ -> cumple el @Pattern de RegisterRequest)
    private static String uniqueName() {
        return "t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static String registerBody(String username, String mail, String password) {
        return "{\"username\":\"%s\",\"mail\":\"%s\",\"password\":\"%s\"}".formatted(username, mail, password);
    }

    private static String loginBody(String identifier, String password) {
        return "{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(identifier, password);
    }

    private static String refreshBody(String refreshToken) {
        return "{\"refreshToken\":\"%s\"}".formatted(refreshToken);
    }
}
