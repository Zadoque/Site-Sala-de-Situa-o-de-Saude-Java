package com.example.nss.institutional.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import com.example.nss.shared.service.CacheEpochService;

@Service
@RequiredArgsConstructor
public class AboutService {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  private final CacheEpochService cacheEpochs;

  public JsonNode published() {
    try {
      return jdbc.queryForObject("SELECT content_json::text, revision_number FROM institutional.about_revisions "
          + "WHERE state='PUBLISHED' ORDER BY revision_number DESC LIMIT 1", (rs, row) -> withRevision(parse(rs.getString(1)), rs.getInt(2)));
    } catch (EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "página Sobre não publicada");
    } catch (Exception e) { throw new IllegalStateException("conteúdo institucional inválido", e); }
  }

  @Transactional
  public JsonNode publish(JsonNode content, long expectedRevision, String principal) {
    if (content == null || !content.isObject() || !content.hasNonNull("mission")
        || !content.path("institutions").isArray() || !content.path("team").isArray()) {
      throw new IllegalArgumentException("página institucional inválida");
    }
    jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtext('nss.institutional.about'))", Object.class);
    Integer current = jdbc.queryForObject("SELECT COALESCE(MAX(revision_number),0) FROM institutional.about_revisions", Integer.class);
    if (current.longValue() != expectedRevision) throw new com.example.nss.cms.exception.CmsVersionConflictException();
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    int revision = current + 1;
    jdbc.update("UPDATE institutional.about_revisions SET state='SUPERSEDED' WHERE state='PUBLISHED'");
    jdbc.update("INSERT INTO institutional.about_revisions(id, revision_number, content_json, created_by, published_by, published_at, state) "
        + "VALUES (?, ?, ?::jsonb, ?, ?, now(), 'PUBLISHED')", UUID.randomUUID(), revision, content.toString(), actor, actor);
    cacheEpochs.bump("institutional");
    return withRevision(content, revision);
  }

  private JsonNode withRevision(JsonNode content, int revision) {
    if (!content.isObject()) throw new IllegalStateException("conteúdo institucional inválido");
    ((com.fasterxml.jackson.databind.node.ObjectNode) content).put("revision", revision);
    return content;
  }

  private JsonNode parse(String content) {
    try { return mapper.readTree(content); }
    catch (Exception e) { throw new IllegalStateException("conteúdo institucional inválido", e); }
  }
}
