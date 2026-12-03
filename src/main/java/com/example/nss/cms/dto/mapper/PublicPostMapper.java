package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.PublicPostResponse;
import com.example.nss.cms.repository.PublicPostRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class PublicPostMapper {
  private final ObjectMapper objectMapper;

  public PublicPostResponse toResponse(PublicPostRow row) {
    try {
      JsonNode content = objectMapper.readTree(row.body());
      return new PublicPostResponse(
          row.id(),
          row.slug(),
          row.title(),
          row.summary(),
          row.subtitle(),
          row.coverAssetId(),
          content,
          row.publishedAt());
    } catch (Exception exception) {
      throw new IllegalStateException("conteúdo editorial inválido no banco", exception);
    }
  }
}
