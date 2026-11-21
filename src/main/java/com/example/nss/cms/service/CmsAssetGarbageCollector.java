package com.example.nss.cms.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsAssetGarbageCollector {
  private final JdbcTemplate jdbc;
  @Value("${nss.cms-asset-root:/data/cms-assets}") private String assetRoot;
  @Value("${nss.cms-orphan-cleanup-enabled:false}") private boolean enabled;
  @Value("${nss.cms-orphan-retention-days:30}") private int retentionDays;

  @Scheduled(cron = "${nss.cms-orphan-cleanup-cron:0 20 3 * * *}")
  @Transactional
  public void collect() {
    if (!enabled || retentionDays < 30) return;
    List<Asset> assets = jdbc.query("SELECT a.id,a.object_key FROM cms.assets a WHERE a.legal_hold=false AND a.created_at < now() - (? * interval '1 day') AND NOT EXISTS (SELECT 1 FROM cms.asset_references r WHERE r.asset_id=a.id)",
        (rs, row) -> new Asset(rs.getObject(1, UUID.class), rs.getString(2)), retentionDays);
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    for (Asset asset : assets) {
      Path file = root.resolve(asset.objectKey()).normalize();
      if (!file.startsWith(root)) continue;
      try { Files.deleteIfExists(file); } catch (java.io.IOException ignored) { continue; }
      jdbc.update("DELETE FROM cms.assets WHERE id=? AND legal_hold=false AND NOT EXISTS (SELECT 1 FROM cms.asset_references WHERE asset_id=?)", asset.id(), asset.id());
    }
  }

  private record Asset(UUID id, String objectKey) {}
}
