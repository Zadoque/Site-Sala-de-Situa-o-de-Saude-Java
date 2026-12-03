package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.example.nss.analytics.exception.InvalidFilterException;
import com.example.nss.analytics.service.EpidemiologyService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@Import(OpenApiGenerationIT.ContractMetadata.class)
class OpenApiGenerationIT {
  private static final Path CONTRACT =
      Path.of(
          System.getenv()
              .getOrDefault(
                  "NSS_DEPLOYMENT_CONTRACT", "../nss-deployment/contracts/openapi-nss-v1.7.yaml"));
  private static final Path GENERATED = Path.of("target/generated-openapi/openapi-nss-v1.7.json");

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @MockitoBean private EpidemiologyService epidemiologyService;

  @Test
  void generatesRuntimeContractAndPreservesDocumentedRoutesAndMethods() throws Exception {
    String json =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/v3/api-docs"))
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    JsonNode generated = objectMapper.readTree(json);
    Map<String, Object> baselineDocument =
        new Yaml(loaderOptions()).load(Files.readString(CONTRACT));
    JsonNode baseline = objectMapper.valueToTree(baselineDocument);

    Files.createDirectories(GENERATED.getParent());
    objectMapper.writerWithDefaultPrettyPrinter().writeValue(GENERATED.toFile(), generated);

    assertFalse(generated.path("paths").isEmpty());
    assertEquals("3.1.0", generated.path("openapi").asText());
    assertEquals(
        "NSS/UENF — API contratual consolidada", generated.path("info").path("title").asText());
    assertEquals("1.7.0", generated.path("info").path("version").asText());
    assertEquals(operations(baseline.path("paths")), operations(generated.path("paths")));
    assertEquals("1.7.0", baseline.path("info").path("version").asText());
    assertSchema(baseline, generated, "MunicipalUpload", "MunicipalUploadResponse");
    assertSchema(baseline, generated, "AccessRequestPage", "AccessRequestPageResponse");
    assertSchema(baseline, generated, "BulletinAction", "BulletinDecisionRequest");
    assertSchema(baseline, generated, "BulletinUnpublishAction", "BulletinUnpublishRequest");
    assertSchema(baseline, generated, "PostUnpublishAction", "PostUnpublishRequest");
    assertSchema(baseline, generated, "PostInput", "PostRequest");
    assertSchema(baseline, generated, "Post", "PostResponse");
    assertSchema(baseline, generated, "PublicPost", "PublicPostResponse");
    assertSchema(baseline, generated, "TeamRequest", "TeamRequest");
    assertEquals(
        Set.of("team", "revision"),
        generated
            .path("components")
            .path("schemas")
            .path("TeamResponse")
            .path("properties")
            .properties()
            .stream()
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet()));
    assertEquals(
        Set.of(
            "id", "displayName", "role", "description", "photoAssetId", "socialLinks", "visible"),
        generated
            .path("components")
            .path("schemas")
            .path("TeamMemberResponse")
            .path("properties")
            .properties()
            .stream()
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet()));
    assertParameters(
        baseline,
        generated,
        "/api/public/search",
        "get",
        Set.of("q", "type", "from", "to", "page", "size"));
    assertParameters(
        baseline,
        generated,
        "/api/v1/bulletins/{bulletinId}/decision",
        "post",
        Set.of("bulletinId", "Idempotency-Key"));
    assertParameters(
        baseline,
        generated,
        "/api/v1/bulletins/{bulletinId}/unpublish",
        "post",
        Set.of("bulletinId", "Idempotency-Key"));
    assertEquals(
        baseline.path("components").path("securitySchemes").properties().stream()
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet()),
        generated.path("components").path("securitySchemes").properties().stream()
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet()));
  }

  @Test
  void selectsFeatureHandlerBeforeGlobalCatchAllThroughSpringMvc() throws Exception {
    org.mockito.Mockito.doThrow(new InvalidFilterException("invalid filter"))
        .when(epidemiologyService)
        .query(org.mockito.ArgumentMatchers.eq("REGION"), org.mockito.ArgumentMatchers.any());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("contract-admin", "n/a", "ROLE_ADMINISTRADOR"));
    try {
      mockMvc
          .perform(
              org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                  "/api/v1/epidemiology/region"))
          .andExpect(MockMvcResultMatchers.status().isBadRequest())
          .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("INVALID_FILTER"));
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private Set<String> operations(JsonNode paths) {
    Set<String> result = new HashSet<>();
    paths
        .properties()
        .forEach(
            path ->
                path.getValue()
                    .properties()
                    .forEach(
                        operation -> {
                          try {
                            HttpMethod.valueOf(operation.getKey().toUpperCase());
                            result.add(operation.getKey().toLowerCase() + " " + path.getKey());
                          } catch (IllegalArgumentException ignored) {
                            // OpenAPI path-item metadata such as parameters is not an operation.
                          }
                        }));
    return result;
  }

  private LoaderOptions loaderOptions() {
    LoaderOptions options = new LoaderOptions();
    options.setMaxAliasesForCollections(500);
    return options;
  }

  private void assertSchema(
      JsonNode baseline, JsonNode generated, String baselineName, String generatedName) {
    JsonNode expected = baseline.path("components").path("schemas").path(baselineName);
    JsonNode actual = generated.path("components").path("schemas").path(generatedName);
    assertEquals(
        expected.path("properties").properties().stream()
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet()),
        actual.path("properties").properties().stream()
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet()),
        baselineName + " property set");
    assertEquals(
        expected
            .path("required")
            .valueStream()
            .map(JsonNode::asText)
            .collect(java.util.stream.Collectors.toSet()),
        actual
            .path("required")
            .valueStream()
            .map(JsonNode::asText)
            .collect(java.util.stream.Collectors.toSet()),
        baselineName + " required fields");
  }

  private void assertParameters(
      JsonNode baseline, JsonNode generated, String path, String method, Set<String> expected) {
    assertEquals(expected, parameterNames(baseline.path("paths").path(path).path(method)), path);
    assertEquals(expected, parameterNames(generated.path("paths").path(path).path(method)), path);
  }

  private Set<String> parameterNames(JsonNode operation) {
    return operation
        .path("parameters")
        .valueStream()
        .map(parameter -> parameter.path("name").asText())
        .collect(java.util.stream.Collectors.toSet());
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class ContractMetadata {
    @Bean
    OpenAPI openApiMetadata() {
      return new OpenAPI()
          .info(new Info().title("NSS/UENF — API contratual consolidada").version("1.7.0"))
          .components(
              new Components()
                  .addSecuritySchemes(
                      "BearerJWT",
                      new SecurityScheme()
                          .type(SecurityScheme.Type.HTTP)
                          .scheme("bearer")
                          .bearerFormat("JWT"))
                  .addSecuritySchemes(
                      "RefreshCookie",
                      new SecurityScheme()
                          .type(SecurityScheme.Type.APIKEY)
                          .in(SecurityScheme.In.COOKIE)
                          .name("nss_refresh")));
    }
  }
}
