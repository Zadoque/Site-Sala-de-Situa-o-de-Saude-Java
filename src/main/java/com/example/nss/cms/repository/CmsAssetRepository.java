package com.example.nss.cms.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CmsAssetRepository {
  private final JdbcTemplate jdbc;

  public CmsAssetRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Long findOwnerId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }

  public void insert(
      UUID id,
      long ownerId,
      String objectKey,
      String hash,
      String mime,
      long size,
      int width,
      int height,
      String altText,
      String license,
      String credit) {
    jdbc.update(
        "INSERT INTO cms.assets(id,owner_user_id,object_key,sha256,mime_type,size_bytes,width_px,height_px,alt_text,license_code,credit_text) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
        id,
        ownerId,
        objectKey,
        hash,
        mime,
        size,
        width,
        height,
        altText,
        license,
        credit);
  }

  public List<OrphanAsset> findExpiredOrphans(int retentionDays) {
    return jdbc.query(
        "SELECT a.id,a.object_key FROM cms.assets a WHERE a.legal_hold=false AND a.created_at < now() - (? * interval '1 day') AND NOT EXISTS (SELECT 1 FROM cms.asset_references r WHERE r.asset_id=a.id) AND NOT EXISTS (SELECT 1 FROM institutional.about_revisions r CROSS JOIN LATERAL jsonb_array_elements(CASE WHEN jsonb_typeof(r.content_json->'team')='array' THEN r.content_json->'team' ELSE '[]'::jsonb END) member(value) WHERE r.state='PUBLISHED' AND member.value->>'photoAssetId'=a.id::text) FOR UPDATE OF a",
        (rs, row) -> new OrphanAsset(rs.getObject(1, UUID.class), rs.getString(2)),
        retentionDays);
  }

  public void lockTeam() {
    jdbc.queryForObject(
        "SELECT pg_advisory_xact_lock(hashtext('nss.institutional.team'))", Object.class);
  }

  public void deleteIfOrphan(UUID id) {
    jdbc.update(
        "DELETE FROM cms.assets a WHERE id=? AND legal_hold=false AND NOT EXISTS (SELECT 1 FROM cms.asset_references WHERE asset_id=?) AND NOT EXISTS (SELECT 1 FROM institutional.about_revisions r CROSS JOIN LATERAL jsonb_array_elements(CASE WHEN jsonb_typeof(r.content_json->'team')='array' THEN r.content_json->'team' ELSE '[]'::jsonb END) member(value) WHERE r.state='PUBLISHED' AND member.value->>'photoAssetId'=a.id::text)",
        id,
        id);
  }

  public record OrphanAsset(UUID id, String objectKey) {}
}
