package com.example.nss.bulletin.service;

import com.example.nss.bulletin.dto.mapper.PublicBulletinMapper;
import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.repository.BulletinAdminRepository;
import com.example.nss.shared.exception.ServiceFailure;
import com.example.nss.shared.service.CacheEpochService;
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

@Service
@RequiredArgsConstructor
public class BulletinAdminService {
  private final BulletinAdminRepository repository;
  private final CacheEpochService cacheEpochs;
  private final PublicBulletinMapper mapper;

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
  public PublicBulletinResponse decision(UUID id, String decision, long expectedVersion) {
    Long actor = repository.userId(reviewer().getName());
    try {
      repository.lockIssue(id, expectedVersion);
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw new ServiceFailure(
          ServiceFailure.Kind.STATE_CONFLICT, "versão do boletim conflitante", exception);
    }
    if (!repository.canApprove(actor, id))
      throw new org.springframework.security.access.AccessDeniedException(
          "sem delegação vigente para aprovar boletim");
    String normalized = decision == null ? "" : decision.trim().toUpperCase(Locale.ROOT);
    if (!List.of("APPROVE", "REJECT").contains(normalized))
      throw new IllegalArgumentException("decisão inválida");
    UUID revision = repository.latestRevision(id);
    if ("APPROVE".equals(normalized)) {
      repository.publish(id, revision, actor, expectedVersion);
      cacheEpochs.bump("bulletins");
    } else {
      repository.reject(id, revision, actor, expectedVersion);
    }
    return current(id);
  }

  @Transactional
  public PublicBulletinResponse unpublish(UUID id, long expectedVersion) {
    if (authenticated().getAuthorities().stream()
        .noneMatch(authority -> "ROLE_CHEFE_GERAL".equals(authority.getAuthority())))
      throw new AccessDeniedException("Somente Chefe Geral pode retirar boletins publicados");
    repository.lockIssue(id, expectedVersion);
    int changed = repository.unpublish(id);
    if (changed != 1) throw new IllegalStateException("boletim não publicado");
    repository.clearPublishedRevision(id, expectedVersion);
    cacheEpochs.bump("bulletins");
    return current(id);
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
