package com.example.nss.cms.service;

import com.example.nss.cms.repository.CmsAssetRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsAssetGarbageCollector {
  private final CmsAssetRepository repository;

  @Value("${nss.cms-asset-root:/data/cms-assets}")
  private String assetRoot;

  @Value("${nss.cms-orphan-cleanup-enabled:false}")
  private boolean enabled;

  @Value("${nss.cms-orphan-retention-days:30}")
  private int retentionDays;

  @Scheduled(cron = "${nss.cms-orphan-cleanup-cron:0 20 3 * * *}")
  @Transactional
  public void collect() {
    if (!enabled || retentionDays < 30) return;
    repository.lockTeam();
    var assets = repository.findExpiredOrphans(retentionDays);
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    for (var asset : assets) {
      Path file = root.resolve(asset.objectKey()).normalize();
      if (!file.startsWith(root)) continue;
      try {
        Files.deleteIfExists(file);
      } catch (java.io.IOException ignored) {
        continue;
      }
      repository.deleteIfOrphan(asset.id());
    }
  }
}
