package gal.usc.etse.es.servicios.ratelimit;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Limitación de peticiones (Bucket4j): la clave es IP + endpoint, así que cada endpoint tiene su propio cubo.
// Límites: register 5/min, login 5/min, refresh 30/min, logout 30/min, PATCH /me 5/min, DELETE /me 5/min,
// búsqueda de entrenadores 20/min. ApiTestBase vacía los cubos antes y después de cada test.
class RateLimitingIntegrationTest extends ApiTestBase {

    private static final String AUTH = API + "/auth";
    private static final String ME = API + "/me";

    // Cuerpo de registro inválido a propósito: responde 422 sin crear cuentas, pero gasta una ficha del cubo
    private static final String BAD_REGISTER = "{\"username\":\"x\",\"mail\":\"mal\",\"password\":\"1\"}";

    // ======================================================================
    //  El límite salta en la petición n+1 y avisa bien
    // ======================================================================

    @Test
    void register_sixthRequestInAMinute_returns429WithRetryAfter() throws Exception {
        for (int i = 0; i < 5; i++) {
            register(BAD_REGISTER).andExpect(status().isUnprocessableContent());
        }

        register(BAD_REGISTER)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(header().exists("Retry-After"))
                // Cuánto esperar: entre 1 y 60 segundos
                .andExpect(header().string("Retry-After", Matchers.matchesPattern("([1-9]|[1-5][0-9]|60)")));
    }

    @Test
    void login_sixthRequest_returns429_evenWithCorrectCredentials() throws Exception {
        Trainer t = newTrainer();
        for (int i = 0; i < 5; i++) {
            login(t.getUsername(), PASSWORD).andExpect(status().isOk());
        }

        login(t.getUsername(), PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void login_wrongPasswordsAlsoConsumeTokens_soBruteForceIsStopped() throws Exception {
        Trainer t = newTrainer();
        for (int i = 0; i < 5; i++) {
            login(t.getUsername(), "Incorrecta" + i).andExpect(status().isUnauthorized());
        }

        // Ya con la contraseña buena no entra: hay que esperar
        login(t.getUsername(), PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void remainingTokensHeader_countsDown_onSuccessfulResponses() throws Exception {
        Trainer t = newTrainer();

        // Búsqueda: capacidad 20
        search(t, "ab").andExpect(status().isOk()).andExpect(header().string("X-Rate-Limit-Remaining", "19"));
        search(t, "ab").andExpect(status().isOk()).andExpect(header().string("X-Rate-Limit-Remaining", "18"));
        search(t, "ab").andExpect(status().isOk()).andExpect(header().string("X-Rate-Limit-Remaining", "17"));
    }

    @Test
    void search_twentyOneRequests_theLastOneIs429() throws Exception {
        Trainer t = newTrainer();
        for (int i = 0; i < 20; i++) {
            search(t, "ab").andExpect(status().isOk());
        }

        search(t, "ab").andExpect(status().isTooManyRequests());
    }

    @Test
    void patchMe_sixthRequest_returns429() throws Exception {
        Trainer t = newTrainer();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(patch(ME).with(as(t)).contentType(JSON).content("{}")).andExpect(status().isOk());
        }

        mockMvc.perform(patch(ME).with(as(t)).contentType(JSON).content("{}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void deleteMe_wrongPasswordAttempts_areLimitedToFivePerMinute() throws Exception {
        Trainer t = newTrainer();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post(ME + "/delete").with(as(t)).contentType(JSON).content("{\"password\":\"Incorrecta999\"}"))
                    .andExpect(status().isBadRequest());
        }

        // La sexta ya no llega ni a comprobar la contraseña, aunque fuera la buena
        mockMvc.perform(post(ME + "/delete").with(as(t)).contentType(JSON).content("{\"password\":\"%s\"}".formatted(PASSWORD)))
                .andExpect(status().isTooManyRequests());
        // La cuenta sigue existiendo
        mockMvc.perform(get(ME).with(as(t))).andExpect(status().isOk());
    }

    @Test
    void refreshAndLogout_allow30PerMinute_the31stIs429() throws Exception {
        for (int i = 0; i < 30; i++) {
            mockMvc.perform(post(AUTH + "/refresh").contentType(JSON).content("{\"refreshToken\":\"basura\"}"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post(AUTH + "/logout").contentType(JSON).content("{\"refreshToken\":\"basura\"}"))
                    .andExpect(status().isNoContent());
        }

        mockMvc.perform(post(AUTH + "/refresh").contentType(JSON).content("{\"refreshToken\":\"basura\"}"))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(post(AUTH + "/logout").contentType(JSON).content("{\"refreshToken\":\"basura\"}"))
                .andExpect(status().isTooManyRequests());
    }

    // ======================================================================
    //  Los cubos son independientes
    // ======================================================================

    @Test
    void eachEndpointHasItsOwnBucket() throws Exception {
        Trainer t = newTrainer();
        for (int i = 0; i < 5; i++) {
            login(t.getUsername(), PASSWORD).andExpect(status().isOk());
        }
        login(t.getUsername(), PASSWORD).andExpect(status().isTooManyRequests());

        // Login agotado, pero registro, búsqueda y refresh siguen disponibles
        register(BAD_REGISTER).andExpect(status().isUnprocessableContent());
        search(t, "ab").andExpect(status().isOk());
        mockMvc.perform(post(AUTH + "/refresh").contentType(JSON).content("{\"refreshToken\":\"basura\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bucketsArePerIpAddress() throws Exception {
        for (int i = 0; i < 5; i++) {
            register(BAD_REGISTER).andExpect(status().isUnprocessableContent());
        }
        register(BAD_REGISTER).andExpect(status().isTooManyRequests());

        // Otra IP tiene su propio cubo
        mockMvc.perform(post(AUTH + "/register").contentType(JSON).content(BAD_REGISTER).with(fromIp("10.20.30.40")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void reset_refillsAllBuckets() throws Exception {
        for (int i = 0; i < 5; i++) {
            register(BAD_REGISTER).andExpect(status().isUnprocessableContent());
        }
        register(BAD_REGISTER).andExpect(status().isTooManyRequests());

        rateLimitingInterceptor.reset();

        register(BAD_REGISTER).andExpect(status().isUnprocessableContent());
    }

    // ======================================================================
    //  Endpoints sin límite
    // ======================================================================

    @Test
    void endpointsWithoutRateLimit_neverReturn429() throws Exception {
        Trainer t = newTrainer();

        for (int i = 0; i < 40; i++) {
            mockMvc.perform(get(ME).with(as(t))).andExpect(status().isOk());
            mockMvc.perform(get(API + "/trainers/{id}", t.getId()).with(as(t))).andExpect(status().isOk());
            mockMvc.perform(get(API + "/dex/species/charizard")).andExpect(status().isOk());
            mockMvc.perform(get(API + "/me/teams").with(as(t))).andExpect(status().isOk());
        }
    }

    @Test
    void rateLimitedResponseIsAProblemDetailJson() throws Exception {
        for (int i = 0; i < 5; i++) {
            register(BAD_REGISTER);
        }

        register(BAD_REGISTER)
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.title").exists())
                .andExpect(jsonPath("$.detail").exists());
    }

    // ======================================================================
    //  Auxiliares
    // ======================================================================

    private ResultActions register(String json) throws Exception {
        return mockMvc.perform(post(AUTH + "/register").contentType(JSON).content(json));
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return mockMvc.perform(post(AUTH + "/login").contentType(JSON)
                .content("{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(identifier, password)));
    }

    private ResultActions search(Trainer t, String name) throws Exception {
        return mockMvc.perform(get(API + "/trainers").param("name", name).with(as(t)));
    }

    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
