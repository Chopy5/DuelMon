package gal.usc.etse.es.servicios;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class OpenApiIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void apiDocs_isPublicAndContainsOpenApiMetadata() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();
        assertThat(json).contains("DuelMon API");
        assertThat(json).contains("bearerAuth");
        assertThat(json).contains("/trainers/me");
        assertThat(json).contains("/auth/login");
        assertThat(json).contains("/battles/{battleId}");
        assertThat(json).contains("\"leech-seed\"");
        assertThat(json).contains("\"user-teams\"");
        assertThat(json).doesNotContain("\"LEECH_SEED\"");
        assertThat(json).doesNotContain("\"USER_TEAMS\"");
    }

    @Test
    void versionedEndpointFromOpenApiPath_worksInMockMvc() throws Exception {
        mockMvc.perform(get("/api/v1.0/avatars"))
                .andExpect(status().isOk());
    }

    @Test
    void swaggerUi_isAccessibleWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
