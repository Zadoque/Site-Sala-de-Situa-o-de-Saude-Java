package com.example.nss.bulletin.service;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;

public interface PublicBulletinQuery {
  PublicBulletinPageResponse page(int page, int size);
}
