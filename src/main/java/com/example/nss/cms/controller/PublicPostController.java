package com.example.nss.cms.controller;

import com.example.nss.cms.dto.PublicPostPage;
import com.example.nss.cms.dto.PublicPostResponse;
import com.example.nss.cms.service.PublicPostService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/posts")
@RequiredArgsConstructor
public class PublicPostController {
  private final PublicPostService service;

  @GetMapping
  public PublicPostPage page(
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.page(q, page, size);
  }

  @GetMapping("/{slug}")
  public PublicPostResponse bySlug(@PathVariable String slug) {
    return service.bySlug(slug);
  }
}
