package gal.usc.etse.es.servicios.config.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

// Test de humo de la documentación OpenAPI: se pide SIN token y se comprueba lo que el front
// necesita
// para generar su cliente (rutas /api/v1, seguridad, errores, enums en slug y polimorfismo)
@SpringBootTest
class OpenApiIntegrationTest {

  @Autowired private WebApplicationContext context;

  private MockMvc mockMvc;
  private DocumentContext doc;

  @BeforeEach
  void setUp() throws Exception {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    String json =
        mockMvc
            .perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    doc = JsonPath.parse(json);
  }

  @Test
  void paths_useTheShortVersionPrefix() {
    Map<String, Object> paths = doc.read("$.paths");
    assertThat(paths)
        .containsKeys("/api/v1/me", "/api/v1/auth/login", "/api/v1/battles/{battleId}");
    assertThat(paths.keySet()).allMatch(p -> p.startsWith("/api/v1/"));
  }

  @Test
  void privateEndpointsNeedTheToken_publicOnesDoNot() {
    assertThat(doc.<List<?>>read("$.security")).hasSize(1); // global: bearerAuth
    assertThat(doc.<List<?>>read("$.paths['/api/v1/auth/login'].post.security")).isEmpty();
    assertThat(doc.<List<?>>read("$.paths['/api/v1/dex/species'].get.security")).isEmpty();
    assertThat(doc.<List<?>>read("$.paths['/api/v1/avatars'].get.security")).isEmpty();

    // 401 solo donde hace falta token
    assertThat(doc.<Map<String, Object>>read("$.paths['/api/v1/me'].get.responses"))
        .containsKey("401");
    assertThat(doc.<Map<String, Object>>read("$.paths['/api/v1/dex/types'].get.responses"))
        .doesNotContainKey("401");
  }

  @Test
  void errors_areProblemDetailsWithTheExtendedSchema() {
    assertThat(
            doc.<String>read(
                "$.paths['/api/v1/me/teams'].post.responses['422'].content['application/problem+json'].schema.$ref"))
        .isEqualTo("#/components/schemas/Problem");
    Map<String, Object> problem = doc.read("$.components.schemas.Problem.properties");
    assertThat(problem)
        .containsKeys(
            "type",
            "title",
            "status",
            "detail",
            "timestamp",
            "invalidFields",
            "invalidParams",
            "errors");
    assertThat(doc.<Map<String, Object>>read("$.components.schemas"))
        .doesNotContainKey("ProblemDetail");
  }

  @Test
  void rateLimitedEndpoints_document429AndTheirHeaders() {
    assertThat(
            doc.<Map<String, Object>>read(
                "$.paths['/api/v1/auth/login'].post.responses['429'].headers"))
        .containsKey("Retry-After");
    assertThat(
            doc.<Map<String, Object>>read(
                "$.paths['/api/v1/auth/login'].post.responses['200'].headers"))
        .containsKey("X-Rate-Limit-Remaining");
    // by-username no está limitado
    assertThat(
            doc.<Map<String, Object>>read(
                "$.paths['/api/v1/trainers/by-username/{username}'].get.responses"))
        .doesNotContainKey("429");
  }

  @Test
  void publicCatalog_documentsEtagAnd304() {
    assertThat(doc.<Map<String, Object>>read("$.paths['/api/v1/dex/species'].get.responses"))
        .containsKey("304");
    assertThat(doc.<List<String>>read("$.paths['/api/v1/dex/species'].get.parameters[*].name"))
        .contains("If-None-Match");
  }

  @Test
  void enums_areDocumentedAsSlugs_inSchemasParametersAndResponses() {
    assertThat(
            doc.<List<String>>read("$.components.schemas.BattleActionRequest.properties.type.enum"))
        .containsExactly("move", "switch");
    assertThat(
            doc.<List<String>>read(
                "$.paths['/api/v1/me/battle-invites'].get.parameters[?(@.name =="
                    + " 'direction')].schema.default"))
        .containsExactly("in");
    assertThat(
            doc.<List<String>>read(
                "$.paths['/api/v1/dex/types'].get.responses['200'].content['application/json'].schema.items.enum"))
        .contains("fire")
        .doesNotContain("FIRE");
    assertThat(doc.jsonString()).doesNotContain("\"USER_TEAMS\"").doesNotContain("\"LEECH_SEED\"");
  }

  @Test
  void polymorphicTypes_haveADiscriminatorWithEveryVariant() {
    Map<String, String> events = doc.read("$.components.schemas.BattleEvent.discriminator.mapping");
    assertThat(events).hasSize(23).containsKeys("battle-started", "move-used", "battle-ended");
    Map<String, String> effects = doc.read("$.components.schemas.MoveEffect.discriminator.mapping");
    assertThat(effects).hasSize(15).containsKeys("stat-change", "primary-status", "self-faint");

    // Cada variante fija su "type" y conserva los nulos
    assertThat(doc.<List<String>>read("$.components.schemas.BattleEnded.properties.type.enum"))
        .containsExactly("battle-ended");
    assertThat(doc.<List<String>>read("$.components.schemas.BattleEnded.required"))
        .doesNotContain("winner");
  }

  @Test
  void nullableResponseFields_areOptional_andTheRestRequired() {
    List<String> required = doc.read("$.components.schemas.BattleInviteResponse.required");
    assertThat(required).contains("id", "status", "expiresAt").doesNotContain("battleId");
    assertThat(doc.<List<String>>read("$.components.schemas.BattleView.required"))
        .doesNotContain("winner");
  }

  @Test
  void swaggerUi_isAccessibleWithoutAuthentication() throws Exception {
    mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
  }
}
