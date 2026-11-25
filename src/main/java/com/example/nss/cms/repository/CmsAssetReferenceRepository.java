package com.example.nss.cms.repository;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CmsAssetReferenceRepository {
  private final JdbcTemplate jdbc;

  public CmsAssetReferenceRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Long findActorId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }

  public Revision findRevision(UUID revisionId) {
    return jdbc.queryForObject(
        "SELECT r.created_by,r.state FROM cms.post_revisions r WHERE r.id=?",
        (rs, row) -> new Revision(rs.getLong(1), rs.getString(2)),
        revisionId);
  }

  public boolean assetExists(UUID assetId) {
    return jdbc.queryForObject("SELECT count(*) FROM cms.assets WHERE id=?", Integer.class, assetId)
        > 0;
  }

  public void attach(UUID assetId, UUID revisionId, String credit, String caption, String altText) {
    jdbc.update(
        "INSERT INTO cms.asset_references(asset_id,revision_id,credit_text,caption,alt_text) VALUES(?,?,?,?,?) ON CONFLICT(asset_id,revision_id) DO UPDATE SET credit_text=EXCLUDED.credit_text,caption=EXCLUDED.caption,alt_text=EXCLUDED.alt_text",
        assetId,
        revisionId,
        credit,
        caption,
        altText);
  }

  public record Revision(long createdBy, String state) {}
}
