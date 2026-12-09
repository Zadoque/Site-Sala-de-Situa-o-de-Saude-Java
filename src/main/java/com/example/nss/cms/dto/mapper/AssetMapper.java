package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.AssetResponse;
import java.util.UUID;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.NullValueMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface AssetMapper {
  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  AssetResponse toResponse(
      UUID id, String sha256, String mimeType, long sizeBytes, int widthPx, int heightPx);
}
