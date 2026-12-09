package com.example.nss.cms.service;

import com.example.nss.cms.dto.mapper.PostMapper;
import com.example.nss.cms.dto.response.PostPageResponse;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.exception.CmsPostNotFoundException;
import com.example.nss.cms.repository.CmsPostRepository;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsPostQueryService {
  private final CmsPostRepository repository;
  private final PostMapper mapper;

  PostResponse find(UUID id) {
    return mapper.toResponse(repository.find(id));
  }

  @Transactional(readOnly = true)
  public PostPageResponse page(String state, String search, int page, int size) {
    Authentication authentication =
        CmsEditorialPolicy.requireRole(
            "ROLE_ADMINISTRADOR", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    if (page < 0 || size < 1 || size > 60 || (search != null && search.length() > 150))
      throw new IllegalArgumentException("parâmetros de paginação ou busca inválidos");
    if (state != null
        && !Set.of(
                "DRAFT",
                "IN_REVIEW",
                "CHANGES_REQUESTED",
                "REJECTED",
                "PUBLISHED",
                "UNPUBLISHED",
                "SUPERSEDED")
            .contains(state)) throw new IllegalArgumentException("estado editorial inválido");
    long actor = repository.actorId(authentication.getName());
    boolean elevated =
        CmsEditorialPolicy.hasRole(authentication, "ROLE_ADMINISTRADOR", "ROLE_ESCRITOR_CHEFE");
    long total =
        repository.count(
            state, search == null || search.isBlank() ? null : search.trim(), actor, elevated);
    var rows =
        repository.page(
            state,
            search == null || search.isBlank() ? null : search.trim(),
            page,
            size,
            actor,
            elevated);
    return mapper.toPage(rows, page, size, total);
  }

  @Transactional(readOnly = true)
  public PostResponse get(UUID postId) {
    Authentication authentication =
        CmsEditorialPolicy.requireRole(
            "ROLE_ADMINISTRADOR", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    long actor = repository.actorId(authentication.getName());
    boolean elevated =
        CmsEditorialPolicy.hasRole(authentication, "ROLE_ADMINISTRADOR", "ROLE_ESCRITOR_CHEFE");
    return mapper.toResponse(
        repository
            .findAuthorized(postId, actor, elevated)
            .orElseThrow(CmsPostNotFoundException::new));
  }
}
