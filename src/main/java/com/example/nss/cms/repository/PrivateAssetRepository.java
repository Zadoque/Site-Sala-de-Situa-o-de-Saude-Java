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
      UUID assetId, long actor, boolean elevated) {
    try {
      return jdbc.queryForObject(
          "SELECT a.object_key,a.mime_type FROM cms.assets a JOIN cms.asset_references ar ON ar.asset_id=a.id JOIN cms.post_revisions r ON r.id=ar.revision_id "
              + "WHERE a.id=? AND r.state IN ('DRAFT','IN_REVIEW','CHANGES_REQUESTED') AND (? OR r.created_by=?) LIMIT 1",
          (rs, row) ->
              new PublicAssetRepository.AssetMetadata(
                  rs.getString("object_key"), rs.getString("mime_type")),
          assetId,
          elevated,
          actor);
    } catch (EmptyResultDataAccessException exception) {
      return null;
    }
  }

  public Long actorId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }
}
