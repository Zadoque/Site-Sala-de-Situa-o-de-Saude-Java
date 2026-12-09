package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.PublicPostResponse;
import com.example.nss.cms.repository.PublicPostRow;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public abstract class PublicPostMapper {
  private ObjectMapper objectMapper;

  @Autowired
  public void setObjectMapper(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public PublicPostResponse toResponse(PublicPostRow row) {
    try {
      JsonNode content = objectMapper.readTree(row.body());
      return mapResponse(row, content);
    } catch (Exception exception) {
      throw new IllegalStateException("conteúdo editorial inválido no banco", exception);
    }
  }

  @Mapping(target = "content", source = "content")
  protected abstract PublicPostResponse mapResponse(PublicPostRow row, JsonNode content);
}
