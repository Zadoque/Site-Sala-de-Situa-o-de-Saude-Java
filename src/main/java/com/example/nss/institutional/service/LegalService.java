package com.example.nss.institutional.service;

import com.example.nss.institutional.dto.mapper.InstitutionalMapper;
import com.example.nss.institutional.dto.response.LegalPublishedResponse;
import com.example.nss.institutional.dto.response.LegalResponse;
import com.example.nss.institutional.repository.InstitutionalLegalRepository;
import com.example.nss.shared.service.CacheEpochService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class LegalService {
  private final InstitutionalLegalRepository repository;
  private final CacheEpochService cacheEpochs;
  private final InstitutionalMapper mapper;

  public LegalResponse get(String slug) {
    try {
      return mapper.toLegal(repository.published(slug));
    } catch (EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "documento não encontrado", e);
    }
  }

  @Transactional
  public LegalPublishedResponse publish(
      String slug, String html, String approval, String principal) {
    if (slug == null
        || !slug.matches("[a-z0-9-]{2,120}")
        || html == null
        || html.isBlank()
        || approval == null
        || approval.isBlank()) throw new IllegalArgumentException("documento legal inválido");
    repository.lock(slug);
    long actor = repository.userId(principal);
    int next = repository.nextRevision(slug);
    repository.supersedePublished(slug);
    repository.insert(UUID.randomUUID(), slug, next, html, approval, actor);
    cacheEpochs.bump("legal");
    return mapper.toPublished(next);
  }
}
