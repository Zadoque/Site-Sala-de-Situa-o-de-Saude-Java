package com.example.nss.institutional.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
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
    if (!validContent(content)) {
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

  private boolean validContent(JsonNode content) {
    if (content == null || !content.isObject() || !content.path("mission").isTextual()
        || content.path("mission").asText().isBlank()
        || (content.has("description") && !content.path("description").isTextual())
        || !content.path("institutions").isArray() || !content.path("team").isArray()) return false;
    for (JsonNode institution : content.path("institutions")) {
      if (!institution.isObject() || !institution.path("name").isTextual()
          || institution.path("name").asText().isBlank() || !institution.path("level").isIntegralNumber()
          || (institution.has("logoAssetId") && !institution.path("logoAssetId").isTextual())
          || (institution.has("officialUrl") && !institution.path("officialUrl").isTextual())) return false;
    }
    for (JsonNode member : content.path("team")) {
      if (!member.isObject() || !member.path("displayName").isTextual()
          || member.path("displayName").asText().isBlank() || !member.path("role").isTextual()
          || member.path("role").asText().isBlank()
          || (member.has("bio") && !member.path("bio").isTextual())
          || (member.has("visible") && !member.path("visible").isBoolean())
          || (member.has("socialLinks") && (!member.path("socialLinks").isArray()
              || !java.util.stream.StreamSupport.stream(member.path("socialLinks").spliterator(), false).allMatch(JsonNode::isTextual)))) return false;
    }
    return true;
  }

  private JsonNode withRevision(JsonNode content, int revision) {
    if (!content.isObject()) throw new IllegalStateException("conteúdo institucional inválido");
    ((tools.jackson.databind.node.ObjectNode) content).put("revision", revision);
    return content;
  }

  private JsonNode parse(String content) {
    try { return mapper.readTree(content); }
    catch (Exception e) { throw new IllegalStateException("conteúdo institucional inválido", e); }
  }
}
