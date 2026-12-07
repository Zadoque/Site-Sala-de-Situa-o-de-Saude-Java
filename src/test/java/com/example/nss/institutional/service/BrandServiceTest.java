package com.example.nss.institutional.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.institutional.dto.mapper.InstitutionalMapper;
import com.example.nss.institutional.repository.BrandRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class BrandServiceTest {
  @Test
  void usesTypographicFallbackWhenNoApprovedAssetExists() {
    BrandRepository repository = mock(BrandRepository.class);
    when(repository.approvedAssets()).thenReturn(List.of());

    var brand = new BrandService(repository, org.mapstruct.factory.Mappers.getMapper(InstitutionalMapper.class)).published();

    assertEquals("1.1", brand.version());
    assertEquals("TYPOGRAPHIC_FALLBACK", brand.wordmark().mode());
    assertEquals(List.of(), brand.assets());
  }
}
