package com.example.nss.cms.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsAssetReferenceService {
  private final JdbcTemplate jdbc;

  @Transactional
  public void attach(UUID assetId, UUID revisionId, String altText, String caption, String credit, String principal, boolean chief) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    Revision revision = jdbc.queryForObject("SELECT r.created_by,r.state FROM cms.post_revisions r WHERE r.id=?", (rs, row) -> new Revision(rs.getLong(1), rs.getString(2)), revisionId);
    if (!("DRAFT".equals(revision.state()) || "IN_REVIEW".equals(revision.state()) || "CHANGES_REQUESTED".equals(revision.state()))
        || (!chief && revision.createdBy() != actor)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "revisão não editável");
    if (jdbc.queryForObject("SELECT count(*) FROM cms.assets WHERE id=?", Integer.class, assetId) == 0) {
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "mídia não encontrada");
    }
    jdbc.update("INSERT INTO cms.asset_references(asset_id,revision_id,credit_text,caption,alt_text) VALUES(?,?,?,?,?) ON CONFLICT(asset_id,revision_id) DO UPDATE SET credit_text=EXCLUDED.credit_text,caption=EXCLUDED.caption,alt_text=EXCLUDED.alt_text",
        assetId, revisionId, clean(credit), clean(caption), clean(altText));
  }

  private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
  record Revision(long createdBy, String state) {}
}
