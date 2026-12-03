package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.PostPageResponse;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.entity.CreditMode;
import com.example.nss.cms.repository.CmsPostRow;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class PostMapper {
  private final ObjectMapper objectMapper;

  public PostPageResponse toPage(List<CmsPostRow> rows, int page, int size, long total) {
    int pages = (int) ((total + size - 1) / size);
    return new PostPageResponse(
        rows.stream().map(this::toResponse).toList(), page, size, total, pages, page + 1 < pages);
  }

  public PostResponse toResponse(CmsPostRow row) {
    try {
      JsonNode body = objectMapper.readTree(row.body());
      return new PostResponse(
          row.id(),
          row.title(),
          row.slug(),
          row.summary(),
          row.subtitle(),
          row.coverAssetId(),
          row.state(),
          row.publishedAt(),
          row.version(),
          row.revisionId(),
          row.revisionNumber(),
          row.authorId(),
          row.authorName(),
          row.reviewerId(),
          row.reviewedAt(),
          row.publishedById(),
          row.reason(),
          CreditMode.valueOf(row.creditMode()),
          body);
    } catch (Exception exception) {
      throw new IllegalStateException("conteúdo editorial inválido no banco", exception);
    }
  }
}
