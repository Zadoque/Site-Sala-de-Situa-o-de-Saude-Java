package com.example.nss.cms.service;

import com.example.nss.cms.dto.PublicPostPage;
import com.example.nss.cms.dto.PublicPostResponse;
import com.example.nss.cms.repository.PublicPostRepository;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PublicPostService {
  private final PublicPostRepository repository;

  public PublicPostPage page(String query, int page, int size) {
    if (page < 0 || size < 1 || size > 20) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page/size inválidos");
    }
    String normalized = query == null || query.isBlank() ? null : query.trim().toLowerCase(Locale.ROOT);
    if (normalized != null && (normalized.length() < 2 || normalized.length() > 100)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q deve possuir entre 2 e 100 caracteres");
    }
    long total = repository.count(normalized);
    int totalPages = (int) Math.ceil(total / (double) size);
    return new PublicPostPage(repository.page(normalized, size, page * size), page, size, total,
        totalPages, page + 1 < totalPages);
  }

  public PublicPostResponse bySlug(String slug) {
    try {
      return repository.bySlug(slug);
    } catch (EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "notícia não encontrada");
    }
  }
}
