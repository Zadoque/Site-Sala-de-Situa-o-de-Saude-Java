package com.example.nss.cms.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.nss.cms.repository.CmsAssetRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

class CmsAssetGarbageCollectorTest {
  @TempDir Path root;

  @Test
  void cleanupIsDisabledByDefault() {
    CmsAssetRepository repository = mock(CmsAssetRepository.class);
    var collector = new CmsAssetGarbageCollector(repository);

    collector.collect();

    verifyNoInteractions(repository);
  }

  @Test
  void deletesExpiredOrphanFileAndThenItsDatabaseRow() throws Exception {
    CmsAssetRepository repository = mock(CmsAssetRepository.class);
    UUID id = UUID.randomUUID();
    Path file = Files.writeString(root.resolve("orphan.png"), "asset");
    when(repository.findExpiredOrphans(30))
        .thenReturn(List.of(new CmsAssetRepository.OrphanAsset(id, "orphan.png")));
    var collector = collector(repository, true, 30);

    collector.collect();

    org.junit.jupiter.api.Assertions.assertFalse(Files.exists(file));
    verify(repository).deleteIfOrphan(id);
  }

  @Test
  void skipsPathsOutsideTheAssetRoot() {
    CmsAssetRepository repository = mock(CmsAssetRepository.class);
    UUID id = UUID.randomUUID();
    when(repository.findExpiredOrphans(30))
        .thenReturn(List.of(new CmsAssetRepository.OrphanAsset(id, "../outside.png")));

    collector(repository, true, 30).collect();

    verify(repository, never()).deleteIfOrphan(id);
  }

  @Test
  void retainsDatabaseRowWhenFileCannotBeDeleted() throws Exception {
    CmsAssetRepository repository = mock(CmsAssetRepository.class);
    UUID id = UUID.randomUUID();
    Path directory = Files.createDirectory(root.resolve("non-empty"));
    Files.writeString(directory.resolve("child"), "keep");
    when(repository.findExpiredOrphans(30))
        .thenReturn(List.of(new CmsAssetRepository.OrphanAsset(id, "non-empty")));

    collector(repository, true, 30).collect();

    verify(repository, never()).deleteIfOrphan(id);
  }

  @Test
  void doesNotQueryRepositoryWhenRetentionIsBelowMinimum() {
    CmsAssetRepository repository = mock(CmsAssetRepository.class);

    collector(repository, true, 29).collect();

    verifyNoInteractions(repository);
  }

  private CmsAssetGarbageCollector collector(
      CmsAssetRepository repository, boolean enabled, int retentionDays) {
    var collector = new CmsAssetGarbageCollector(repository);
    ReflectionTestUtils.setField(collector, "assetRoot", root.toString());
    ReflectionTestUtils.setField(collector, "enabled", enabled);
    ReflectionTestUtils.setField(collector, "retentionDays", retentionDays);
    return collector;
  }
}
