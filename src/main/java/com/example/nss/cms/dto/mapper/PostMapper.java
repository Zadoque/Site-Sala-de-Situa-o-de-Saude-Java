package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.repository.CmsPostRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class PostMapper {
  private final ObjectMapper objectMapper;

  public PostResponse toResponse(CmsPostRow row) {
    try {
      JsonNode body = objectMapper.readTree(row.body());
      return new PostResponse(
          row.id(), row.title(), row.slug(), row.state(), row.publishedAt(), row.version(), body);
    } catch (Exception exception) {
      throw new IllegalStateException("conteúdo editorial inválido no banco", exception);
    }
  }
}
