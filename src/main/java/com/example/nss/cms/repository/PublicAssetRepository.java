package com.example.nss.cms.repository;

import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PublicAssetRepository {
  private final JdbcTemplate jdbc;

  public PublicAssetRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public AssetMetadata findPublishedAsset(UUID assetId) {
    try {
      return jdbc.queryForObject(
          "SELECT a.object_key,a.mime_type FROM cms.assets a JOIN cms.asset_references ar ON ar.asset_id=a.id JOIN cms.post_revisions r ON r.id=ar.revision_id WHERE a.id=? AND r.state='PUBLISHED' LIMIT 1",
          (rs, row) -> new AssetMetadata(rs.getString("object_key"), rs.getString("mime_type")),
          assetId);
    } catch (EmptyResultDataAccessException e) {
      return null;
    }
  }

  public record AssetMetadata(String objectKey, String mimeType) {}
}
