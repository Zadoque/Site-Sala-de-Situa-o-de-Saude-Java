package com.example.nss.bulletin.service;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;

@FunctionalInterface
public interface PublicBulletinQuery {
  PublicBulletinPageResponse page(int page, int size);
}
