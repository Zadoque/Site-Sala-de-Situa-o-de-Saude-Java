package com.example.nss.cms.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class CmsAssetRepositoryPostgresIT {
  @Container
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

  @TempDir Path root;
  private DriverManagerDataSource dataSource;
  private JdbcTemplate jdbc;
  private CmsAssetRepository repository;
  private TransactionTemplate transactions;

  @BeforeEach
  void schema() {
    dataSource =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    jdbc = new JdbcTemplate(dataSource);
    jdbc.execute("DROP SCHEMA IF EXISTS cms CASCADE");
    jdbc.execute("DROP SCHEMA IF EXISTS institutional CASCADE");
    jdbc.execute("CREATE SCHEMA cms");
    jdbc.execute(
        "CREATE TABLE cms.assets (id UUID PRIMARY KEY, object_key TEXT NOT NULL, mime_type TEXT NOT NULL DEFAULT 'image/png', created_at TIMESTAMPTZ NOT NULL, legal_hold BOOLEAN NOT NULL DEFAULT false)");
    jdbc.execute(
        "CREATE TABLE cms.post_revisions (id UUID PRIMARY KEY, state VARCHAR(24) NOT NULL, created_by BIGINT NOT NULL DEFAULT 1)");
    jdbc.execute(
        "CREATE TABLE cms.asset_references (asset_id UUID NOT NULL REFERENCES cms.assets(id) ON DELETE RESTRICT, revision_id UUID)");
    jdbc.execute("CREATE SCHEMA institutional");
    jdbc.execute(
        "CREATE TABLE institutional.about_revisions (content_json JSONB NOT NULL, state VARCHAR(16) NOT NULL)");
    repository = new CmsAssetRepository(jdbc);
    transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
  }

  @Test
  @Timeout(20)
  void orphanLockPreventsReferenceAttachmentWhileTheFileIsRemoved() throws Exception {
    UUID asset = UUID.randomUUID();
    Path file = Files.writeString(root.resolve("orphan.png"), "asset");
    jdbc.update(
        "INSERT INTO cms.assets(id,object_key,created_at,legal_hold) VALUES (?, 'orphan.png', now() - interval '31 days', false)",
        asset);
    CountDownLatch locked = new CountDownLatch(1);
    CountDownLatch deleteFile = new CountDownLatch(1);

    try (var executor = Executors.newFixedThreadPool(2)) {
      var cleanup =
          executor.submit(
              () ->
                  transactions.executeWithoutResult(
                      status -> {
                        repository.lockTeam();
                        assertEquals(1, repository.findExpiredOrphans(30).size());
                        locked.countDown();
                        try {
                          if (!deleteFile.await(5, TimeUnit.SECONDS))
                            throw new IllegalStateException("attachment did not block");
                          Files.deleteIfExists(file);
                        } catch (Exception exception) {
                          throw new IllegalStateException(exception);
                        }
                        repository.deleteIfOrphan(asset);
                      }));
      assertTrue(locked.await(5, TimeUnit.SECONDS));
      CountDownLatch attaching = new CountDownLatch(1);
      AtomicInteger attachingPid = new AtomicInteger();
      var reference =
          executor.submit(
              () -> {
                try (var connection = dataSource.getConnection()) {
                  connection.setAutoCommit(false);
                  try (var statement = connection.createStatement()) {
                    var pid = statement.executeQuery("SELECT pg_backend_pid()");
                    pid.next();
                    attachingPid.set(pid.getInt(1));
                  }
                  attaching.countDown();
                  try (var statement =
                      connection.prepareStatement(
                          "INSERT INTO cms.asset_references(asset_id) VALUES (?)")) {
                    statement.setObject(1, asset);
                    int inserted = statement.executeUpdate();
                    connection.commit();
                    return inserted;
                  }
                }
              });
      assertTrue(attaching.await(2, TimeUnit.SECONDS));
      long waitUntil = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      boolean blockedByAssetLock = false;
      while (System.nanoTime() < waitUntil && !blockedByAssetLock) {
        blockedByAssetLock =
            Boolean.TRUE.equals(
                jdbc.queryForObject(
                    "SELECT wait_event_type = 'Lock' FROM pg_stat_activity WHERE pid = ?",
                    Boolean.class,
                    attachingPid.get()));
        if (!blockedByAssetLock) Thread.sleep(20);
      }
      assertTrue(blockedByAssetLock, "reference insert must wait on the locked asset row");
      deleteFile.countDown();
      cleanup.get(5, TimeUnit.SECONDS);
      assertThrows(ExecutionException.class, () -> reference.get(5, TimeUnit.SECONDS));
      assertFalse(Files.exists(file));
      assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM cms.assets", Integer.class));
      assertEquals(
          0, jdbc.queryForObject("SELECT count(*) FROM cms.asset_references", Integer.class));
    }
  }

  @Test
  void teamPhotosAreRetainedAndPublicOnlyWhenMemberIsVisible() throws Exception {
    UUID visible = UUID.randomUUID();
    UUID hidden = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO cms.assets(id,object_key,created_at,legal_hold) VALUES (?, 'visible.png', now() - interval '31 days', false), (?, 'hidden.png', now() - interval '31 days', false)",
        visible,
        hidden);
    jdbc.update(
        "INSERT INTO institutional.about_revisions(content_json,state) VALUES (?::jsonb,'PUBLISHED')",
        "{\"team\":[{\"id\":\"shown\",\"photoAssetId\":\""
            + visible
            + "\",\"visible\":true},{\"id\":\"hidden\",\"photoAssetId\":\""
            + hidden
            + "\",\"visible\":false}]}");

    assertEquals(0, repository.findExpiredOrphans(30).size());
    var publicAssets = new PublicAssetRepository(jdbc);
    var privateAssets = new PrivateAssetRepository(jdbc);
    Files.writeString(root.resolve("visible.png"), "image");
    Files.writeString(root.resolve("hidden.png"), "image");
    var publicService = new com.example.nss.cms.service.PublicAssetService(publicAssets);
    org.springframework.test.util.ReflectionTestUtils.setField(
        publicService, "assetRoot", root.toString());
    assertEquals("image/png", publicService.resource(visible).contentType());
    assertEquals(null, publicAssets.findPublishedAsset(hidden));
    assertThrows(
        com.example.nss.shared.exception.ServiceFailure.class,
        () -> publicService.resource(hidden));
    assertTrue(privateAssets.findAuthorized(hidden, 4L, false, true) != null);
    assertEquals(null, privateAssets.findAuthorized(hidden, 4L, false, false));
  }
}
