package com.example.nss.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.institutional.dto.request.TeamMemberRequest;
import com.example.nss.institutional.dto.request.TeamRequest;
import com.example.nss.institutional.service.InstitutionalTeamService;
import com.example.nss.institutional.service.LegalService;
import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InstitutionalTeamPostgresIT {
  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("fixtures/nss-schema/app.sql");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbc;
  @Autowired UserRepository users;
  @Autowired InstitutionalTeamService teamService;
  @Autowired LegalService legalService;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("analytics.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("analytics.datasource.username", POSTGRES::getUsername);
    registry.add("analytics.datasource.password", POSTGRES::getPassword);
    registry.add("spring.docker.compose.enabled", () -> false);
  }

  @BeforeEach
  void clean() {
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS institutional");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS institutional.about_revisions (id UUID PRIMARY KEY, revision_number INTEGER NOT NULL UNIQUE, content_json JSONB NOT NULL, created_by BIGINT NOT NULL, published_by BIGINT, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), published_at TIMESTAMPTZ, state VARCHAR(16) NOT NULL)");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS institutional.legal_revisions (id UUID PRIMARY KEY, document_slug VARCHAR(120) NOT NULL, revision_number INTEGER NOT NULL, html TEXT NOT NULL, legal_approval_id VARCHAR(120) NOT NULL, created_by BIGINT NOT NULL, published_at TIMESTAMPTZ NOT NULL DEFAULT now(), state VARCHAR(16) NOT NULL, UNIQUE(document_slug,revision_number))");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS operational");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS operational.cache_epochs (namespace VARCHAR(40) PRIMARY KEY, epoch BIGINT NOT NULL DEFAULT 1, updated_at TIMESTAMPTZ NOT NULL DEFAULT now())");
    jdbc.update(
        "INSERT INTO operational.cache_epochs(namespace, epoch) VALUES ('institutional', 1) ON CONFLICT (namespace) DO NOTHING");
    jdbc.update("DELETE FROM institutional.about_revisions");
    jdbc.update("DELETE FROM institutional.legal_revisions");
    jdbc.update("UPDATE operational.cache_epochs SET epoch=1 WHERE namespace='institutional'");
  }

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void publishesVersionedTeamAndPubliclyExcludesHiddenMembers() throws Exception {
    User chief = persist("team-chief@nss.test", "Team chief");

    mockMvc
        .perform(get("/api/public/team"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.team").isEmpty())
        .andExpect(jsonPath("$.revision").value(0));

    mockMvc
        .perform(
            put("/api/v1/institutional/team")
                .with(user(chief.getEmail()).roles("CHEFE_GERAL"))
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"team\":["
                        + "{\"id\":\"coord\",\"displayName\":\"Ana\",\"role\":\"Coordenação\",\"visible\":true},"
                        + "{\"id\":\"former\",\"displayName\":\"Bia\",\"role\":\"Pesquisadora\",\"visible\":false}]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.team.length()").value(2))
        .andExpect(jsonPath("$.revision").value(1));

    mockMvc
        .perform(get("/api/public/team"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.team.length()").value(1))
        .andExpect(jsonPath("$.team[0].id").value("coord"))
        .andExpect(jsonPath("$.team[?(@.id == 'former')]").doesNotExist())
        .andExpect(jsonPath("$.mission").doesNotExist())
        .andExpect(jsonPath("$.revision").value(1));

    mockMvc
        .perform(get("/api/v1/institutional/team").with(user(chief.getEmail()).roles("CHEFE_GERAL")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.team.length()").value(2))
        .andExpect(jsonPath("$.team[1].id").value("former"));

    mockMvc
        .perform(
            put("/api/v1/institutional/team")
                .with(user(chief.getEmail()).roles("CHEFE_GERAL"))
                .header("If-Match", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"team\":[{\"id\":\"coord\",\"displayName\":\"Ana\",\"role\":\"Coordenação\",\"visible\":true}]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.revision").value(2));

    mockMvc
        .perform(get("/api/public/team"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.revision").value(2));
    org.junit.jupiter.api.Assertions.assertEquals(
        "SUPERSEDED",
        jdbc.queryForObject(
            "SELECT state FROM institutional.about_revisions WHERE revision_number=1",
            String.class));
    org.junit.jupiter.api.Assertions.assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT count(*) FROM institutional.about_revisions WHERE state='PUBLISHED'",
            Integer.class));
    org.junit.jupiter.api.Assertions.assertEquals(
        "PUBLISHED",
        jdbc.queryForObject(
            "SELECT state FROM institutional.about_revisions WHERE revision_number=2",
            String.class));

    mockMvc
        .perform(
            put("/api/v1/institutional/team")
                .with(user(chief.getEmail()).roles("CHEFE_GERAL"))
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"team\":[]}"))
        .andExpect(status().isConflict());

    mockMvc
        .perform(get("/api/public/cache/epochs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.institutional").value(3));
  }

  @Test
  void rejectsUnauthorizedAndMalformedAboutChangesWithoutMutation() throws Exception {
    String valid = "{\"mission\":\"Missão válida\",\"institutions\":[],\"team\":[]}";
    mockMvc
        .perform(
            put("/api/v1/institutional/team")
                .with(user("ordinary@nss.test").roles("USER"))
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"team\":[]}"))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            put("/api/v1/institutional/team")
                .with(user("chief@nss.test").roles("CHEFE_GERAL"))
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"team\":[{}]}"))
        .andExpect(status().isBadRequest());
    mockMvc
        .perform(
            put("/api/v1/institutional/team")
                .with(user("chief@nss.test").roles("CHEFE_GERAL"))
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"team\":[{\"id\":\"same\",\"displayName\":\"Ana\",\"role\":\"Coordenação\",\"visible\":true},{\"id\":\"same\",\"displayName\":\"Bia\",\"role\":\"Pesquisadora\",\"visible\":false}]}"))
        .andExpect(status().isBadRequest());
    org.junit.jupiter.api.Assertions.assertEquals(
        0,
        jdbc.queryForObject("SELECT count(*) FROM institutional.about_revisions", Integer.class));
    org.junit.jupiter.api.Assertions.assertEquals(
        1L,
        jdbc.queryForObject(
            "SELECT epoch FROM operational.cache_epochs WHERE namespace='institutional'",
            Long.class));
  }

  @Test
  void directPublicationServiceCallsRequireChiefRole() {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("ordinary@nss.test", null, "ROLE_USER"));

    org.junit.jupiter.api.Assertions.assertThrows(
        AccessDeniedException.class,
        () -> teamService.publish(new TeamRequest(java.util.List.of()), 0));
    org.junit.jupiter.api.Assertions.assertThrows(
        AccessDeniedException.class,
        () -> legalService.publish("privacy-policy", "<p>Text</p>", "approval"));
    org.junit.jupiter.api.Assertions.assertEquals(
        0,
        jdbc.queryForObject("SELECT count(*) FROM institutional.about_revisions", Integer.class));
    org.junit.jupiter.api.Assertions.assertEquals(
        0,
        jdbc.queryForObject("SELECT count(*) FROM institutional.legal_revisions", Integer.class));
  }

  @Test
  void publishesLegalRevisionsAndServesOnlyTheCurrentDocument() throws Exception {
    User chief = persist("legal-chief@nss.test", "Legal chief");
    mockMvc
        .perform(
            put("/api/v1/institutional/legal/privacy-policy")
                .with(user(chief.getEmail()).roles("CHEFE_GERAL"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"<p>Versão 1</p>\",\"legalApprovalId\":\"approval-1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.revision").value(1));

    mockMvc
        .perform(get("/api/public/legal/privacy-policy"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.html").value("<p>Versão 1</p>"))
        .andExpect(jsonPath("$.revision").value(1));

    mockMvc
        .perform(
            put("/api/v1/institutional/legal/privacy-policy")
                .with(user(chief.getEmail()).roles("CHEFE_GERAL"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"<p>Versão 2</p>\",\"legalApprovalId\":\"approval-2\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.revision").value(2));

    mockMvc
        .perform(get("/api/public/legal/privacy-policy"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.html").value("<p>Versão 2</p>"))
        .andExpect(jsonPath("$.revision").value(2));
    org.junit.jupiter.api.Assertions.assertEquals(
        "SUPERSEDED",
        jdbc.queryForObject(
            "SELECT state FROM institutional.legal_revisions WHERE revision_number=1",
            String.class));
  }

  private User persist(String email, String name) {
    User value = new User();
    value.setEmail(email);
    value.setNome(name);
    value.setAccountType(AccountType.ADMIN);
    value.setAtivo(true);
    return users.saveAndFlush(value);
  }
}
