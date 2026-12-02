package com.example.nss.cms.controller;

import com.example.nss.bulletin.api.PublicBulletinQuery;
import com.example.nss.cms.dto.mapper.PublicSearchMapper;
import com.example.nss.cms.dto.response.PublicPostPageResponse;
import com.example.nss.cms.dto.response.PublicSearchResponse;
import com.example.nss.cms.service.PublicPostService;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/public/search")
@RequiredArgsConstructor
public class PublicSearchController {
  private final PublicPostService service;
  private final PublicBulletinQuery bulletins;
  private final PublicSearchMapper mapper;

  @PreAuthorize("permitAll()")
  @GetMapping
  public PublicSearchResponse search(
      @RequestParam String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "all") String type) {
    String normalized = type.trim().toLowerCase(Locale.ROOT);
    if (!List.of("all", "posts", "bulletins").contains(normalized))
      throw new IllegalArgumentException("type inválido");
    var posts =
        "bulletins".equals(normalized)
            ? new PublicPostPageResponse(List.of(), page, size, 0, 0, false)
            : service.page(q, page, size);
    var bulletinPage =
        "posts".equals(normalized)
            ? new com.example.nss.bulletin.dto.response.PublicBulletinPageResponse(
                List.of(), page, size, 0, 0, false)
            : bulletins.page(page, size);
    return mapper.toResponse(posts, bulletinPage, page, size);
  }
}
