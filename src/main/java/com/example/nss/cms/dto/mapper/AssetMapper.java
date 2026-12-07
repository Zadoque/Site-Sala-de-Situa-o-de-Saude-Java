package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.AssetResponse;
import java.util.UUID;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AssetMapper {
  AssetResponse toResponse(
      UUID id, String sha256, String mimeType, long sizeBytes, int widthPx, int heightPx);
}
