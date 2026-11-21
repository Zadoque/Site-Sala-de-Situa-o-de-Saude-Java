package com.example.nss.cms.controller;

import com.example.nss.cms.dto.PublicPostPage;
import com.example.nss.cms.service.PublicPostService;
import com.example.nss.bulletin.service.PublicBulletinService;
import com.example.nss.cms.dto.PublicPostResponse;
import com.example.nss.bulletin.dto.PublicBulletinResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/search")
@RequiredArgsConstructor
public class PublicSearchController {
  private final PublicPostService service;
  private final PublicBulletinService bulletins;

  @GetMapping
  public SearchResponse search(
      @RequestParam String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "all") String type) {
    String normalized = type.trim().toLowerCase();
    if (!List.of("all", "posts", "bulletins").contains(normalized)) throw new IllegalArgumentException("type inválido");
    var posts = "bulletins".equals(normalized) ? new com.example.nss.cms.dto.PublicPostPage(List.of(),page,size,0,0,false) : service.page(q,page,size);
    var bulletinPage = "posts".equals(normalized) ? new com.example.nss.bulletin.dto.PublicBulletinPage(List.of(),page,size,0,0,false) : bulletins.page(page,size);
    long total = posts.totalElements() + bulletinPage.totalElements();
    int pages = (int)Math.ceil(total / (double)size);
    return new SearchResponse(posts.items(), bulletinPage.items(), page, size, total, pages, page + 1 < pages);
  }

  public record SearchResponse(List<PublicPostResponse> posts, List<PublicBulletinResponse> bulletins,
      int page, int size, long totalElements, int totalPages, boolean hasNext) {}
}
