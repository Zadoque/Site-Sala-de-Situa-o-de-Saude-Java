package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class CmsPublicationPostgresIT {
  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("nss-schema/app.sql");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbc;
  @Autowired UserRepository users;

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
  void schema() {
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS operational");
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS cms");
    jdbc.execute("CREATE TABLE IF NOT EXISTS operational.cache_epochs (namespace VARCHAR(40) PRIMARY KEY, epoch BIGINT NOT NULL DEFAULT 0, updated_at TIMESTAMPTZ NOT NULL DEFAULT now())");
    jdbc.execute("CREATE TABLE IF NOT EXISTS cms.posts (id UUID PRIMARY KEY, slug VARCHAR(150) NOT NULL UNIQUE, created_by BIGINT NOT NULL, title VARCHAR(260) NOT NULL, current_draft_revision_id UUID, current_published_revision_id UUID, version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now())");
    jdbc.execute("CREATE TABLE IF NOT EXISTS cms.post_revisions (id UUID PRIMARY KEY, post_id UUID NOT NULL, revision_number INTEGER NOT NULL, title VARCHAR(260) NOT NULL, body_json JSONB NOT NULL, content_sha256 CHAR(64) NOT NULL, state VARCHAR(24) NOT NULL, created_by BIGINT NOT NULL, reviewed_by BIGINT, published_by BIGINT, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), reviewed_at TIMESTAMPTZ, published_at TIMESTAMPTZ, reason TEXT, version BIGINT NOT NULL DEFAULT 0)");
    jdbc.update("INSERT INTO operational.cache_epochs(namespace, epoch) VALUES ('posts', 0) ON CONFLICT (namespace) DO NOTHING");
    jdbc.update("DELETE FROM cms.post_revisions");
    jdbc.update("DELETE FROM cms.posts");
  }

  @Test
  void onlyPublishedContentIsPublicAndUnpublishRemovesIt() throws Exception {
    User writer = persist("writer@nss.test", "Writer");
    User reviewer = persist("chief@nss.test", "Chief");
    String body = "{\"title\":\"Boletim editorial\",\"slug\":\"boletim-editorial\",\"content\":{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"Conteúdo público\"}]}]}}";

    var created = mockMvc.perform(post("/api/v1/posts")
            .with(user(writer.getEmail()).roles("ESCRITOR"))
            .contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.state").value("DRAFT"))
        .andReturn();
    UUID postId = UUID.fromString(com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id"));
    long draftVersion = ((Number) com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.version")).longValue();

    mockMvc.perform(get("/api/public/posts/boletim-editorial"))
        .andExpect(status().isNotFound());

    var submitted = mockMvc.perform(post("/api/v1/posts/" + postId + "/submit")
            .with(user(writer.getEmail()).roles("ESCRITOR"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"version\":" + draftVersion + "}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("IN_REVIEW"))
        .andReturn();
    long reviewVersion = ((Number) com.jayway.jsonpath.JsonPath.read(submitted.getResponse().getContentAsString(), "$.version")).longValue();

    var published = mockMvc.perform(post("/api/v1/posts/" + postId + "/review")
            .with(user(reviewer.getEmail()).roles("ESCRITOR_CHEFE"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"version\":" + reviewVersion + ",\"decision\":\"PUBLISH\",\"reason\":\"aprovado\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("PUBLISHED"))
        .andReturn();
    long publishedVersion = ((Number) com.jayway.jsonpath.JsonPath.read(published.getResponse().getContentAsString(), "$.version")).longValue();

    mockMvc.perform(get("/api/public/posts/boletim-editorial"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Boletim editorial"));

    mockMvc.perform(post("/api/v1/posts/" + postId + "/unpublish")
            .with(user(reviewer.getEmail()).roles("ESCRITOR_CHEFE"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"version\":" + publishedVersion + "}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("UNPUBLISHED"));

    mockMvc.perform(get("/api/public/posts/boletim-editorial"))
        .andExpect(status().isNotFound());
    assertEquals(2, jdbc.queryForObject("SELECT epoch FROM operational.cache_epochs WHERE namespace='posts'", Long.class));
  }

  private User persist(String email, String name) {
    User value = new User();
    value.setEmail(email);
    value.setNome(name);
    value.setAccountType(AccountType.USER);
    value.setAtivo(true);
    return users.saveAndFlush(value);
  }
}
