package com.example.nss.cms.dto.mapper;

import com.example.nss.cms.dto.response.AssetResponse;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class AssetMapper {
  public AssetResponse toResponse(
      UUID id, String sha256, String mimeType, long sizeBytes, int widthPx, int heightPx) {
    return new AssetResponse(id, sha256, mimeType, sizeBytes, widthPx, heightPx);
  }
}
