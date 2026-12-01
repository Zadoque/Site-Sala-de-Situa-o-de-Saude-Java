package com.example.nss.bulletin.api;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;

public interface PublicBulletinQuery {
  PublicBulletinPageResponse page(int page, int size);
}
