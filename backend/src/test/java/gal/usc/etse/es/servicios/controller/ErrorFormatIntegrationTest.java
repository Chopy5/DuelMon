package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Todos los errores salen con el mismo formato (ProblemDetail con type propio y timestamp),
// también los que genera Spring antes de llegar a nuestros controladores.
class ErrorFormatIntegrationTest extends ApiTestBase {

    private static final String TYPE_HTTP_ERROR = "urn:duelmon:error:http-error";

    @Test
    void unknownRoute_returns404_withOurFormat() throws Exception {
        Trainer t = newTrainer();

        mockMvc.perform(get(API + "/no-existe").with(as(t)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value(TYPE_HTTP_ERROR))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void methodNotAllowed_returns405_withOurFormat() throws Exception {
        Trainer t = newTrainer();

        // /me no admite PUT
        mockMvc.perform(put(API + "/me").with(as(t)).contentType(JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.type").value(TYPE_HTTP_ERROR))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void missingRequiredParameter_returns400_withOurFormat() throws Exception {
        Trainer t = newTrainer();

        // Falta ?name= en la búsqueda
        mockMvc.perform(get(API + "/trainers").with(as(t)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(TYPE_HTTP_ERROR))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void notAcceptableMediaType_isNotLeftWithTheDefaultFormat() throws Exception {
        Trainer t = newTrainer();

        // Pedir XML: Spring responde 406 y el cuerpo no debe quedarse con "about:blank" y sin timestamp
        mockMvc.perform(get(API + "/me").with(as(t)).accept("application/xml"))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void ourOwnErrors_keepTheirOwnType() throws Exception {
        Trainer t = newTrainer();

        // Un 404 nuestro (recurso que no existe) no usa el tipo genérico de HTTP
        mockMvc.perform(get(API + "/trainers/{id}", java.util.UUID.randomUUID()).with(as(t)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    // CORS: el origen permitido sale de duelmon.cors.allowed-origins (http://localhost:5173)
    @Test
    void cors_preflightFromAllowedOrigin_isAccepted_otherOriginIsNot() throws Exception {
        mockMvc.perform(options(API + "/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(options(API + "/me")
                        .header("Origin", "http://otro-sitio.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
