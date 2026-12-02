package com.example.nss.bulletin.service;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import java.time.OffsetDateTime;

public interface PublicBulletinQuery {
  PublicBulletinPageResponse page(int page, int size);

  PublicBulletinPageResponse page(
      String query,
      int page,
      int size,
      OffsetDateTime publishedFrom,
      OffsetDateTime publishedThrough);
}
