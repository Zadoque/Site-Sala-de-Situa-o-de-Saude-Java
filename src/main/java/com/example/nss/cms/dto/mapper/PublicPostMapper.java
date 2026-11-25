package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.PublicPostResponse;
import com.example.nss.cms.repository.PublicPostRow;
import org.springframework.stereotype.Component;

@Component
public class PublicPostMapper {
  public PublicPostResponse toResponse(PublicPostRow row) {
    return new PublicPostResponse(row.id(), row.slug(), row.title(), row.body(), row.publishedAt());
  }
}
