package com.example.nss.cms.service;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.service.PublicBulletinQuery;
import com.example.nss.cms.dto.mapper.PublicSearchMapper;
import com.example.nss.cms.dto.response.PublicPostPageResponse;
import com.example.nss.cms.dto.response.PublicSearchResponse;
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
    String normalized = type.trim().toLowerCase(Locale.ROOT);
    if (!List.of("all", "posts", "bulletins").contains(normalized))
      throw new IllegalArgumentException("type inválido");
    var postPage =
        "bulletins".equals(normalized)
            ? new PublicPostPageResponse(List.of(), page, size, 0, 0, false)
            : posts.page(query, page, size);
    var bulletinPage =
        "posts".equals(normalized)
            ? new PublicBulletinPageResponse(List.of(), page, size, 0, 0, false)
            : bulletins.page(page, size);
    return mapper.toResponse(postPage, bulletinPage, page, size);
  }
}
