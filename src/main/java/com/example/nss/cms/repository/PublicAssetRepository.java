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
          "SELECT a.object_key,a.mime_type FROM cms.assets a WHERE a.id=? AND (EXISTS (SELECT 1 FROM cms.asset_references ar JOIN cms.post_revisions r ON r.id=ar.revision_id WHERE ar.asset_id=a.id AND r.state='PUBLISHED') OR EXISTS (SELECT 1 FROM institutional.about_revisions r CROSS JOIN LATERAL jsonb_array_elements(CASE WHEN jsonb_typeof(r.content_json->'team')='array' THEN r.content_json->'team' ELSE '[]'::jsonb END) member(value) WHERE r.state='PUBLISHED' AND member.value->>'visible'='true' AND member.value->>'photoAssetId'=a.id::text))",
          (rs, row) -> new AssetMetadata(rs.getString("object_key"), rs.getString("mime_type")),
          assetId);
    } catch (EmptyResultDataAccessException e) {
      return null;
    }
  }

  public record AssetMetadata(String objectKey, String mimeType) {}
}
