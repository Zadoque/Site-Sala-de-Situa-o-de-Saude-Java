package com.example.nss.bulletin.service;

import com.example.nss.bulletin.dto.mapper.PublicBulletinMapper;
import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.repository.BulletinAdminRepository;
import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.shared.exception.ServiceFailure;
import com.example.nss.shared.service.CacheEpochService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
public class BulletinAdminService {
  private final BulletinAdminRepository repository;
  private final CacheEpochService cacheEpochs;
  private final PublicBulletinMapper mapper;
  private final ObjectMapper objectMapper;

  public PublicBulletinPageResponse page(String disease, String competence, int page, int size) {
    if (page < 0 || size < 1 || size > 20)
      throw new IllegalArgumentException("page/size inválidos");
    Authentication reviewer = reviewer();
    long actor = repository.userId(reviewer.getName());
    String d = disease == null || disease.isBlank() ? null : disease.trim();
    String c = competence == null || competence.isBlank() ? null : competence.trim();
    long total = repository.count(d, c, actor);
    List<PublicBulletinResponse> items =
        repository.page(d, c, size, (long) page * size, actor).stream()
            .map(mapper::toResponse)
            .toList();
    int pages = (int) Math.ceil(total / (double) size);
    return new PublicBulletinPageResponse(items, page, size, total, pages, (long) page + 1 < pages);
  }

  @Transactional
  public PublicBulletinResponse decision(
      UUID id, String decision, String reason, long expectedVersion, String idempotencyKey) {
    long actor = repository.userId(reviewer().getName());
    String normalized = decision == null ? "" : decision.trim().toUpperCase(Locale.ROOT);
    if (!List.of("APPROVE", "REJECT").contains(normalized))
      throw new IllegalArgumentException("decisão inválida");
    String effectiveReason = reason == null ? null : reason.trim();
    String route = "POST:/api/v1/bulletins/" + id + "/decision";
    String fingerprint = normalized + "\u0000" + expectedVersion + "\u0000" + effectiveReason;
    if (!repository.canApprove(actor, id))
      throw new AccessDeniedException("sem delegação vigente para aprovar boletim");
    UUID key = parseIdempotencyKey(idempotencyKey);
    PublicBulletinResponse replay = claim(actor, route, key, fingerprint);
    if (replay != null) return replay;
    try {
      repository.lockIssue(id, expectedVersion);
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw new ServiceFailure(
          ServiceFailure.Kind.STATE_CONFLICT, "versão do boletim conflitante", exception);
    }
    if (!repository.canApprove(actor, id))
      throw new AccessDeniedException("sem delegação vigente para aprovar boletim");
    UUID revision = repository.latestRevision(id);
    if ("APPROVE".equals(normalized)) {
      repository.publish(id, revision, actor, expectedVersion, effectiveReason);
      afterCommit(() -> cacheEpochs.bump("bulletins"));
    } else {
      repository.reject(id, revision, actor, expectedVersion, effectiveReason);
    }
    PublicBulletinResponse response = current(id);
    repository.completeIdempotency(actor, route, key, writeResponse(response));
    return response;
  }

  @Transactional
  public PublicBulletinResponse unpublish(
      UUID id, long version, String reason, String idempotencyKey) {
    Authentication authentication = authenticated();
    if (authentication.getAuthorities().stream()
        .noneMatch(authority -> "ROLE_CHEFE_GERAL".equals(authority.getAuthority())))
      throw new AccessDeniedException("Somente Chefe Geral pode retirar boletins publicados");
    long actor = repository.userId(authentication.getName());
    String effectiveReason = reason == null ? "" : reason.trim();
    String route = "POST:/api/v1/bulletins/" + id + "/unpublish";
    UUID key = parseIdempotencyKey(idempotencyKey);
    PublicBulletinResponse replay = claim(actor, route, key, version + "\u0000" + effectiveReason);
    if (replay != null) return replay;
    try {
      repository.lockIssue(id, version);
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw new ServiceFailure(
          ServiceFailure.Kind.STATE_CONFLICT, "versão do boletim conflitante", exception);
    }
    int changed = repository.unpublish(id);
    if (changed != 1)
      throw new ServiceFailure(ServiceFailure.Kind.STATE_CONFLICT, "boletim não publicado");
    repository.recordUnpublished(actor, id, version, effectiveReason);
    repository.clearPublishedRevision(id, version);
    afterCommit(() -> cacheEpochs.bump("bulletins"));
    PublicBulletinResponse response = current(id);
    repository.completeIdempotency(actor, route, key, writeResponse(response));
    return response;
  }

  private UUID parseIdempotencyKey(String value) {
    try {
      return UUID.fromString(value);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID", exception);
    }
  }

  private PublicBulletinResponse claim(long actor, String route, UUID key, String fingerprint) {
    String hash;
    try {
      hash =
          HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(fingerprint.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponível", exception);
    }
    if (repository.insertIdempotency(actor, route, key, hash)) return null;
    String response = repository.completedIdempotencyResponse(actor, route, key, hash);
    if (response == null) throw new IdempotencyConflictException();
    try {
      return objectMapper.readValue(response, PublicBulletinResponse.class);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("resposta idempotente inválida", exception);
    }
  }

  private String writeResponse(PublicBulletinResponse response) {
    try {
      return objectMapper.writeValueAsString(response);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException(
          "não foi possível persistir a resposta idempotente", exception);
    }
  }

  private void afterCommit(Runnable action) {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            action.run();
          }
        });
  }

  private PublicBulletinResponse current(UUID id) {
    return mapper.toResponse(repository.current(id));
  }

  private Authentication authenticated() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken)
      throw new AccessDeniedException("Usuário autenticado obrigatório");
    return authentication;
  }

  private Authentication reviewer() {
    Authentication authentication = authenticated();
    if (authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .noneMatch(
            authority ->
                authority.equals("ROLE_CHEFE_GERAL")
                    || authority.equals("ROLE_AGENTE_EPIDEMIOLOGICO")))
      throw new AccessDeniedException("Aprovador de boletim obrigatório");
    return authentication;
  }
}
