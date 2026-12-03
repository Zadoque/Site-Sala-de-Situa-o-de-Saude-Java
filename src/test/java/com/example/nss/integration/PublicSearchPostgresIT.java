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
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("fixtures/nss-schema/app.sql");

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
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS bulletins");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS cms.posts (id UUID PRIMARY KEY, slug VARCHAR(150) NOT NULL UNIQUE, created_by BIGINT NOT NULL, title VARCHAR(260) NOT NULL, current_published_revision_id UUID, version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMPTZ DEFAULT now(), updated_at TIMESTAMPTZ DEFAULT now())");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS cms.post_revisions (id UUID PRIMARY KEY, post_id UUID NOT NULL, revision_number INTEGER NOT NULL, title VARCHAR(260) NOT NULL, body_json JSONB NOT NULL, content_sha256 CHAR(64) NOT NULL, state VARCHAR(24) NOT NULL, created_by BIGINT NOT NULL, published_at TIMESTAMPTZ, created_at TIMESTAMPTZ DEFAULT now(), summary VARCHAR(500), subtitle VARCHAR(300), cover_asset_id UUID, credit_mode VARCHAR(40) NOT NULL DEFAULT 'NSS_UENF')");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS bulletins.issues (id UUID PRIMARY KEY, disease_code VARCHAR(12) NOT NULL, scope_type VARCHAR(16) NOT NULL, competence CHAR(7) NOT NULL, scope_code VARCHAR(12) NOT NULL, source_dataset VARCHAR(40) NOT NULL, current_published_revision_id UUID, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), version BIGINT NOT NULL DEFAULT 0)");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS bulletins.revisions (id UUID PRIMARY KEY, issue_id UUID NOT NULL, revision_number INTEGER NOT NULL, state VARCHAR(22) NOT NULL, source_fingerprint CHAR(64) NOT NULL, snapshot_json JSONB NOT NULL, approved_at TIMESTAMPTZ)");
    jdbc.update("DELETE FROM bulletins.revisions");
    jdbc.update("DELETE FROM bulletins.issues");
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
          OffsetDateTime.parse("2026-09-30T12:00:00Z").plusDays(i));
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

  @Test
  void appliesInclusivePublicationDatesToPostsAndBulletins() throws Exception {
    UUID issue = UUID.randomUUID();
    UUID revision = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO bulletins.issues(id,disease_code,scope_type,scope_code,competence,source_dataset) VALUES (?, 'DENG', 'BRAZIL', 'BR', '2026-11', 'GOLD_HUMAN')",
        issue);
    jdbc.update(
        "INSERT INTO bulletins.revisions(id,issue_id,revision_number,source_fingerprint,snapshot_json,state,approved_at) VALUES (?, ?, 1, repeat('b',64), '{\"title\":\"Boletim epidemiológico\",\"total\":1}', 'PUBLISHED', '2026-10-01T12:00:00Z')",
        revision,
        issue);
    jdbc.update(
        "UPDATE bulletins.issues SET current_published_revision_id=? WHERE id=?", revision, issue);
    UUID outsideIssue = UUID.randomUUID();
    UUID outsideRevision = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO bulletins.issues(id,disease_code,scope_type,scope_code,competence,source_dataset) VALUES (?, 'DENG', 'BRAZIL', 'BR', '2026-11', 'GOLD_HUMAN')",
        outsideIssue);
    jdbc.update(
        "INSERT INTO bulletins.revisions(id,issue_id,revision_number,source_fingerprint,snapshot_json,state,approved_at) VALUES (?, ?, 1, repeat('c',64), '{\"title\":\"Boletim epidemiológico fora do intervalo\"}', 'PUBLISHED', '2026-10-02T00:00:00Z')",
        outsideRevision,
        outsideIssue);
    jdbc.update(
        "UPDATE bulletins.issues SET current_published_revision_id=? WHERE id=?",
        outsideRevision,
        outsideIssue);
    UUID pendingIssue = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO bulletins.issues(id,disease_code,scope_type,scope_code,competence,source_dataset) VALUES (?, 'DENG', 'BRAZIL', 'BR', '2026-12', 'GOLD_HUMAN')",
        pendingIssue);
    jdbc.update(
        "INSERT INTO bulletins.revisions(id,issue_id,revision_number,source_fingerprint,snapshot_json,state,approved_at) VALUES (?, ?, 1, repeat('d',64), '{\"title\":\"Boletim epidemiológico pendente\"}', 'PENDING_REVIEW', '2026-10-01T12:00:00Z')",
        UUID.randomUUID(),
        pendingIssue);

    mockMvc
        .perform(
            get("/api/public/search")
                .param("q", "notícia")
                .param("type", "posts")
                .param("from", "2026-10-01")
                .param("to", "2026-10-01"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.posts[0].title").value("Notícia pública 1"));

    mockMvc
        .perform(
            get("/api/public/search")
                .param("q", "boletim")
                .param("type", "bulletins")
                .param("from", "2026-10-01")
                .param("to", "2026-10-01"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.bulletins.length()").value(1))
        .andExpect(jsonPath("$.bulletins[0].id").value(issue.toString()));

    mockMvc
        .perform(
            get("/api/public/search")
                .param("q", "notícia")
                .param("type", "posts")
                .param("from", "2026-10-02")
                .param("to", "2026-10-01"))
        .andExpect(status().isBadRequest());
  }
}
