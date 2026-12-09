package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.PostPageResponse;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.entity.CreditMode;
import com.example.nss.cms.repository.CmsPostRow;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public abstract class PostMapper {
  private ObjectMapper objectMapper;

  @Autowired
  public void setObjectMapper(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public PostPageResponse toPage(List<CmsPostRow> rows, int page, int size, long total) {
    int pages = (int) ((total + size - 1) / size);
    return new PostPageResponse(
        rows.stream().map(this::toResponse).toList(), page, size, total, pages, page + 1 < pages);
  }

  public PostResponse toResponse(CmsPostRow row) {
    try {
      JsonNode body = objectMapper.readTree(row.body());
      return mapResponse(row, CreditMode.valueOf(row.creditMode()), body);
    } catch (Exception exception) {
      throw new IllegalStateException("conteúdo editorial inválido no banco", exception);
    }
  }

  @Mapping(target = "creditMode", source = "creditMode")
  @Mapping(target = "content", source = "content")
  protected abstract PostResponse mapResponse(
      CmsPostRow row, CreditMode creditMode, JsonNode content);
}
