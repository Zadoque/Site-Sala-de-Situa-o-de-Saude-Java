package com.example.nss.institutional.dto.mapper;

import com.example.nss.institutional.dto.response.BrandAssetResponse;
import com.example.nss.institutional.dto.response.BrandResponse;
import com.example.nss.institutional.dto.response.BrandWordmarkResponse;
import com.example.nss.institutional.dto.response.LegalPublishedResponse;
import com.example.nss.institutional.dto.response.LegalResponse;
import com.example.nss.institutional.repository.BrandAssetRow;
import com.example.nss.institutional.repository.LegalRevisionRow;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class InstitutionalMapper {
  public LegalResponse toLegal(String slug, String html, int revision, OffsetDateTime publishedAt) {
    return new LegalResponse(slug, html, revision, publishedAt);
  }

  public LegalResponse toLegal(LegalRevisionRow row) {
    return toLegal(row.documentSlug(), row.html(), row.revisionNumber(), row.publishedAt());
  }

  public LegalPublishedResponse toPublished(int revision) {
    return new LegalPublishedResponse(true, revision);
  }

  public BrandAssetResponse toBrandAsset(
      UUID id, String institutionCode, String originUrl, String rightsReference, int version) {
    return new BrandAssetResponse(id, institutionCode, originUrl, rightsReference, version);
  }

  public BrandAssetResponse toBrandAsset(BrandAssetRow row) {
    return toBrandAsset(
        row.id(), row.institutionCode(), row.originUrl(), row.rightsReference(), row.version());
  }

  public BrandResponse toBrand(List<BrandAssetResponse> assets) {
    return new BrandResponse(
        "1.1",
        new BrandWordmarkResponse("TYPOGRAPHIC_FALLBACK", "NSS"),
        List.of("UENF", "PROPPG/PROEX", "CCTA/CCT/CBB", "LSA/LCCOMP/LRB", "NSS"),
        assets);
  }
}
