package com.example.nss.cms.dto.mapper;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.cms.dto.response.PublicPostPageResponse;
import com.example.nss.cms.dto.response.PublicSearchResponse;
import org.springframework.stereotype.Component;

@Component
public class PublicSearchMapper {
  public PublicSearchResponse toResponse(
      PublicPostPageResponse posts, PublicBulletinPageResponse bulletins, int page, int size) {
    long total = posts.totalElements() + bulletins.totalElements();
    int pages = (int) Math.ceil(total / (double) size);
    return new PublicSearchResponse(
        posts.items(), bulletins.items(), page, size, total, pages, (long) page + 1 < pages);
  }
}
