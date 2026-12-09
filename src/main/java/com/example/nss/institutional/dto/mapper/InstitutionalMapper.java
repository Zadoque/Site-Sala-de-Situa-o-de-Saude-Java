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
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValueMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface InstitutionalMapper {
  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  LegalResponse toLegal(String slug, String html, int revision, OffsetDateTime publishedAt);

  @Mapping(target = "slug", source = "documentSlug")
  @Mapping(target = "revision", source = "revisionNumber")
  LegalResponse toLegal(LegalRevisionRow row);

  default LegalPublishedResponse toPublished(int revision) {
    return new LegalPublishedResponse(true, revision);
  }

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  BrandAssetResponse toBrandAsset(
      UUID id, String institutionCode, String originUrl, String rightsReference, int version);

  BrandAssetResponse toBrandAsset(BrandAssetRow row);

  default BrandResponse toBrand(List<BrandAssetResponse> assets) {
    return new BrandResponse(
        "1.1",
        new BrandWordmarkResponse("TYPOGRAPHIC_FALLBACK", "NSS"),
        List.of("UENF", "PROPPG/PROEX", "CCTA/CCT/CBB", "LSA/LCCOMP/LRB", "NSS"),
        assets);
  }
}
