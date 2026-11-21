package com.example.nss.institutional.service;

import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.example.nss.shared.service.CacheEpochService;

@Service
@RequiredArgsConstructor
public class LegalService {
  private final JdbcTemplate jdbc;
  private final CacheEpochService cacheEpochs;
  public Map<String,Object> get(String slug) {
    try { return jdbc.queryForObject("SELECT document_slug,html,revision_number,published_at FROM institutional.legal_revisions WHERE document_slug=? AND state='PUBLISHED'", (rs,row) -> Map.of("slug",rs.getString(1),"html",rs.getString(2),"revision",rs.getInt(3),"publishedAt",rs.getObject(4)), slug); }
    catch (EmptyResultDataAccessException e) { throw new ResponseStatusException(HttpStatus.NOT_FOUND, "documento não encontrado"); }
  }
  @Transactional
  public Map<String,Object> publish(String slug, String html, String approval, String principal) {
    if (slug == null || !slug.matches("[a-z0-9-]{2,120}") || html == null || html.isBlank() || approval == null || approval.isBlank()) throw new IllegalArgumentException("documento legal inválido");
    jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtext(?))", Object.class, "nss.legal." + slug);
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    Integer next = jdbc.queryForObject("SELECT COALESCE(MAX(revision_number),0)+1 FROM institutional.legal_revisions WHERE document_slug=?", Integer.class, slug);
    jdbc.update("UPDATE institutional.legal_revisions SET state='SUPERSEDED' WHERE document_slug=? AND state='PUBLISHED'", slug);
    jdbc.update("INSERT INTO institutional.legal_revisions(id,document_slug,revision_number,html,legal_approval_id,created_by,state) VALUES(?,?,?,?,?,?, 'PUBLISHED')", UUID.randomUUID(),slug,next,html,approval,actor);
    cacheEpochs.bump("legal");
    return Map.of("accepted", true, "revision", next);
  }
}
