package com.example.nss.cms.repository;

import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PrivateAssetRepository {
  private final JdbcTemplate jdbc;

  public PrivateAssetRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public PublicAssetRepository.AssetMetadata findAuthorized(
      UUID assetId, long actor, boolean elevated, boolean teamManager) {
    try {
      return jdbc.queryForObject(
          "SELECT a.object_key,a.mime_type FROM cms.assets a WHERE a.id=? AND (EXISTS (SELECT 1 FROM cms.asset_references ar JOIN cms.post_revisions r ON r.id=ar.revision_id WHERE ar.asset_id=a.id AND r.state IN ('DRAFT','IN_REVIEW','CHANGES_REQUESTED') AND (? OR r.created_by=?)) OR (? AND EXISTS (SELECT 1 FROM institutional.about_revisions r CROSS JOIN LATERAL jsonb_array_elements(CASE WHEN jsonb_typeof(r.content_json->'team')='array' THEN r.content_json->'team' ELSE '[]'::jsonb END) member(value) WHERE r.state='PUBLISHED' AND member.value->>'photoAssetId'=a.id::text)))",
          (rs, row) ->
              new PublicAssetRepository.AssetMetadata(
                  rs.getString("object_key"), rs.getString("mime_type")),
          assetId,
          elevated,
          actor,
          teamManager);
    } catch (EmptyResultDataAccessException exception) {
      return null;
    }
  }

  public Long actorId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }
}
