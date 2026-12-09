package com.example.nss.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
class CmsSharedAssetPostgresIT {
  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine").withInitScript("fixtures/nss-schema/app.sql");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbc;
  @TempDir static Path assetRoot;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("analytics.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("analytics.datasource.username", POSTGRES::getUsername);
    registry.add("analytics.datasource.password", POSTGRES::getPassword);
    registry.add("nss.cms-asset-root", () -> assetRoot.toString());
    registry.add("spring.docker.compose.enabled", () -> false);
  }

  @BeforeEach
  void schema() {
    jdbc.execute("CREATE SCHEMA IF NOT EXISTS cms");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS cms.assets (id UUID PRIMARY KEY, object_key VARCHAR(255) NOT NULL, mime_type VARCHAR(100), owner_user_id BIGINT, sha256 CHAR(64), size_bytes BIGINT, width_px INTEGER, height_px INTEGER, alt_text TEXT, license_code VARCHAR(100), credit_text TEXT, created_at TIMESTAMPTZ DEFAULT now(), legal_hold BOOLEAN NOT NULL DEFAULT false)");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS cms.post_revisions (id UUID PRIMARY KEY, post_id UUID NOT NULL, revision_number INTEGER NOT NULL, title VARCHAR(260) NOT NULL, body_json JSONB NOT NULL, content_sha256 CHAR(64) NOT NULL, state VARCHAR(24) NOT NULL, created_by BIGINT NOT NULL, reviewed_by BIGINT, published_by BIGINT, created_at TIMESTAMPTZ DEFAULT now(), reviewed_at TIMESTAMPTZ, published_at TIMESTAMPTZ, reason TEXT, version BIGINT NOT NULL DEFAULT 0)");
    jdbc.execute(
        "CREATE TABLE IF NOT EXISTS cms.asset_references (asset_id UUID NOT NULL, revision_id UUID NOT NULL, credit_text TEXT, caption TEXT, alt_text TEXT, PRIMARY KEY(asset_id, revision_id))");
    jdbc.update("DELETE FROM cms.asset_references");
    jdbc.update("DELETE FROM cms.post_revisions");
    jdbc.update("DELETE FROM cms.assets");
  }

  @Test
  void sharedAssetRemainsPublicUntilTheLastPublishedReferenceIsRemoved() throws Exception {
    UUID asset = UUID.randomUUID();
    UUID firstRevision = UUID.randomUUID();
    UUID secondRevision = UUID.randomUUID();
    String objectKey = asset + ".png";
    byte[] png = new byte[] {(byte) 137, 80, 78, 71};
    Files.write(assetRoot.resolve(objectKey), png);

    jdbc.update(
        "INSERT INTO cms.assets(id,object_key,mime_type,size_bytes) VALUES(?,?,?,?)",
        asset,
        objectKey,
        "image/png",
        png.length);
    insertRevision(firstRevision, "PUBLISHED");
    insertRevision(secondRevision, "PUBLISHED");
    jdbc.update(
        "INSERT INTO cms.asset_references(asset_id,revision_id) VALUES (?,?),(?,?)",
        asset,
        firstRevision,
        asset,
        secondRevision);

    mockMvc
        .perform(get("/api/public/media/" + asset))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(content().contentType("image/png"))
        .andExpect(content().bytes(png));

    jdbc.update("UPDATE cms.post_revisions SET state='UNPUBLISHED' WHERE id=?", firstRevision);
    mockMvc.perform(get("/api/public/media/" + asset)).andExpect(status().isOk());

    jdbc.update("UPDATE cms.post_revisions SET state='UNPUBLISHED' WHERE id=?", secondRevision);
    mockMvc.perform(get("/api/public/media/" + asset)).andExpect(status().isNotFound());
  }

  private void insertRevision(UUID id, String state) {
    jdbc.update(
        "INSERT INTO cms.post_revisions(id,post_id,revision_number,title,body_json,content_sha256,state,created_by) VALUES (?,?,1,'post','{}'::jsonb,repeat('a',64),?,1)",
        id,
        UUID.randomUUID(),
        state);
  }
}
