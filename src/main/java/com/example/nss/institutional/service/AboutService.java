package com.example.nss.institutional.service;

import com.example.nss.institutional.exception.InstitutionalNotFoundException;
import com.example.nss.institutional.exception.InstitutionalVersionConflictException;
import com.example.nss.institutional.repository.InstitutionalAboutRepository;
import com.example.nss.shared.service.CacheEpochService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class AboutService {
  private final InstitutionalAboutRepository repository;
  private final ObjectMapper mapper;
  private final CacheEpochService cacheEpochs;

  public JsonNode published() {
    try {
      var revision = repository.published();
      return withRevision(parse(revision.contentJson()), revision.revisionNumber());
    } catch (EmptyResultDataAccessException e) {
      throw new InstitutionalNotFoundException("página Sobre não publicada", e);
    } catch (Exception e) {
      throw new IllegalStateException("conteúdo institucional inválido", e);
    }
  }

  @Transactional
  @PreAuthorize("hasRole('CHEFE_GERAL')")
  public JsonNode publish(JsonNode content, long expectedRevision) {
    if (!validContent(content)) {
      throw new IllegalArgumentException("página institucional inválida");
    }
    repository.lock();
    Integer current = repository.latestRevision();
    if (current.longValue() != expectedRevision) throw new InstitutionalVersionConflictException();
    long actor = repository.userId(authenticatedPrincipal());
    int revision = current + 1;
    repository.supersedePublished();
    repository.insert(UUID.randomUUID(), revision, content.toString(), actor);
    cacheEpochs.bump("institutional");
    return withRevision(content, revision);
  }

  private String authenticatedPrincipal() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || "anonymousUser".equals(authentication.getPrincipal()))
      throw new org.springframework.security.access.AccessDeniedException(
          "Autenticação necessária para publicar conteúdo institucional");
    return authentication.getName();
  }

  private boolean validContent(JsonNode content) {
    if (content == null
        || !content.isObject()
        || !content.path("mission").isTextual()
        || content.path("mission").asText().isBlank()
        || (content.has("description") && !content.path("description").isTextual())
        || !content.path("institutions").isArray()
        || !content.path("team").isArray()) return false;
    for (JsonNode institution : content.path("institutions")) {
      if (!institution.isObject()
          || !institution.path("name").isTextual()
          || institution.path("name").asText().isBlank()
          || !institution.path("level").isIntegralNumber()
          || (institution.has("logoAssetId") && !institution.path("logoAssetId").isTextual())
          || (institution.has("officialUrl") && !institution.path("officialUrl").isTextual()))
        return false;
    }
    for (JsonNode member : content.path("team")) {
      if (!member.isObject()
          || !member.path("displayName").isTextual()
          || member.path("displayName").asText().isBlank()
          || !member.path("role").isTextual()
          || member.path("role").asText().isBlank()
          || (member.has("bio") && !member.path("bio").isTextual())
          || (member.has("visible") && !member.path("visible").isBoolean())
          || (member.has("socialLinks")
              && (!member.path("socialLinks").isArray()
                  || !java.util.stream.StreamSupport.stream(
                          member.path("socialLinks").spliterator(), false)
                      .allMatch(JsonNode::isTextual)))) return false;
    }
    return true;
  }

  private JsonNode withRevision(JsonNode content, int revision) {
    if (!content.isObject()) throw new IllegalStateException("conteúdo institucional inválido");
    ((tools.jackson.databind.node.ObjectNode) content).put("revision", revision);
    return content;
  }

  private JsonNode parse(String content) {
    try {
      return mapper.readTree(content);
    } catch (Exception e) {
      throw new IllegalStateException("conteúdo institucional inválido", e);
    }
  }
}
