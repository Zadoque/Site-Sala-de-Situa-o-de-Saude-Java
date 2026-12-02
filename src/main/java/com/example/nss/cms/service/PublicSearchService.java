package com.example.nss.cms.service;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.service.PublicBulletinQuery;
import com.example.nss.cms.dto.mapper.PublicSearchMapper;
import com.example.nss.cms.dto.response.PublicPostPageResponse;
import com.example.nss.cms.dto.response.PublicSearchResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PublicSearchService {
  private final PublicPostService posts;
  private final PublicBulletinQuery bulletins;
  private final PublicSearchMapper mapper;

  public PublicSearchResponse search(String query, int page, int size, String type) {
    return search(query, page, size, type, null, null);
  }

  public PublicSearchResponse search(
      String query, int page, int size, String type, LocalDate from, LocalDate to) {
    String normalized = type.trim().toLowerCase(Locale.ROOT);
    if (!List.of("all", "posts", "bulletins").contains(normalized))
      throw new IllegalArgumentException("type inválido");
    if (from != null && to != null && from.isAfter(to))
      throw new IllegalArgumentException("from deve ser anterior ou igual a to");
    if (LocalDate.MAX.equals(to))
      throw new IllegalArgumentException("to fora do intervalo suportado");
    OffsetDateTime fromInstant = from == null ? null : from.atStartOfDay().atOffset(ZoneOffset.UTC);
    OffsetDateTime toInstant =
        to == null ? null : to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
    var postPage =
        "bulletins".equals(normalized)
            ? new PublicPostPageResponse(List.of(), page, size, 0, 0, false)
            : posts.page(query, page, size, fromInstant, toInstant);
    var bulletinPage =
        "posts".equals(normalized)
            ? new PublicBulletinPageResponse(List.of(), page, size, 0, 0, false)
            : bulletins.page(
                query == null || query.isBlank() ? null : query.trim().toLowerCase(Locale.ROOT),
                page,
                size,
                fromInstant,
                toInstant);
    return mapper.toResponse(postPage, bulletinPage, page, size);
  }
}
