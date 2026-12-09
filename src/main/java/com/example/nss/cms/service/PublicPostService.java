package com.example.nss.cms.service;

import com.example.nss.cms.dto.mapper.PublicPostMapper;
import com.example.nss.cms.dto.response.PublicPostPageResponse;
import com.example.nss.cms.dto.response.PublicPostResponse;
import com.example.nss.cms.repository.PublicPostRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.time.OffsetDateTime;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PublicPostService {
  private final PublicPostRepository repository;
  private final PublicPostMapper mapper;

  public PublicPostPageResponse page(String query, int page, int size) {
    return page(query, page, size, null, null);
  }

  public PublicPostPageResponse page(
      String query,
      int page,
      int size,
      OffsetDateTime publishedFrom,
      OffsetDateTime publishedThrough) {
    if (page < 0 || size < 1 || size > 20) {
      throw new ServiceFailure(ServiceFailure.Kind.INPUT_REJECTED, "page/size inválidos");
    }
    String normalized =
        query == null || query.isBlank() ? null : query.trim().toLowerCase(Locale.ROOT);
    if (normalized != null && (normalized.length() < 2 || normalized.length() > 100)) {
      throw new ServiceFailure(
          ServiceFailure.Kind.INPUT_REJECTED, "q deve possuir entre 2 e 100 caracteres");
    }
    long total = repository.count(normalized, publishedFrom, publishedThrough);
    int totalPages = (int) Math.ceil(total / (double) size);
    return new PublicPostPageResponse(
        repository
            .page(normalized, size, (long) page * size, publishedFrom, publishedThrough)
            .stream()
            .map(mapper::toResponse)
            .toList(),
        page,
        size,
        total,
        totalPages,
        (long) page + 1 < totalPages);
  }

  public PublicPostResponse bySlug(String slug) {
    try {
      return mapper.toResponse(repository.bySlug(slug));
    } catch (EmptyResultDataAccessException e) {
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "notícia não encontrada", e);
    }
  }
}
