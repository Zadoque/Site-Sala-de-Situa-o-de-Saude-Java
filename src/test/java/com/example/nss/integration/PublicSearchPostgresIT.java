package com.example.nss.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
class PublicSearchPostgresIT {
  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("nss-schema/app.sql");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbc;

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
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS cms");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS cms.posts (id UUID PRIMARY KEY, slug VARCHAR(150) NOT NULL UNIQUE, created_by BIGINT NOT NULL, title VARCHAR(260) NOT NULL, current_published_revision_id UUID, version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMPTZ DEFAULT now(), updated_at TIMESTAMPTZ DEFAULT now())");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS cms.post_revisions (id UUID PRIMARY KEY, post_id UUID NOT NULL, revision_number INTEGER NOT NULL, title VARCHAR(260) NOT NULL, body_json JSONB NOT NULL, content_sha256 CHAR(64) NOT NULL, state VARCHAR(24) NOT NULL, created_by BIGINT NOT NULL, published_at TIMESTAMPTZ, created_at TIMESTAMPTZ DEFAULT now())");
    jdbc.update("DELETE FROM cms.post_revisions");
    jdbc.update("DELETE FROM cms.posts");
    for (int i = 0; i < 45; i++) {
      UUID post = UUID.randomUUID();
      UUID revision = UUID.randomUUID();
      String title = i == 0 ? "Ação de saúde" : "Notícia pública " + i;
      jdbc.update(
          "INSERT INTO cms.posts(id,slug,created_by,title,current_published_revision_id,version) VALUES(?,?,?,?,?,1)",
          post,
          "noticia-publica-" + i,
          1,
          title,
          revision);
      jdbc.update(
          "INSERT INTO cms.post_revisions(id,post_id,revision_number,title,body_json,content_sha256,state,created_by,published_at) VALUES(?,?,1,?,?::jsonb,repeat('a',64),'PUBLISHED',1,?)",
          revision,
          post,
          title,
          "{\"content\":\"texto\"}",
          OffsetDateTime.now().minusMinutes(i));
    }
  }

  @Test
  void searchesAccentedPortugueseContentAndUsesStableCappedPagination() throws Exception {
    mockMvc
        .perform(
            get("/api/public/search").param("q", "ação").param("type", "posts").param("size", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.totalPages").value(1))
        .andExpect(jsonPath("$.posts[0].title").value("Ação de saúde"));

    mockMvc
        .perform(
            get("/api/public/search")
                .param("q", "notícia")
                .param("type", "posts")
                .param("size", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(44));

    mockMvc
        .perform(get("/api/public/search").param("q", "x").param("type", "posts"))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            get("/api/public/search")
                .param("q", "notícia")
                .param("type", "posts")
                .param("size", "21"))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            get("/api/public/search")
                .param("q", "notícia")
                .param("type", "posts")
                .param("size", "20")
                .param("page", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.posts.length()").value(4))
        .andExpect(jsonPath("$.totalPages").value(3))
        .andExpect(jsonPath("$.hasNext").value(false));
  }
}
