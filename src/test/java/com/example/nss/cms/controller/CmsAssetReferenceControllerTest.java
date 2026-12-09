package com.example.nss.cms.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.example.nss.cms.dto.request.AssetReferenceRequest;
import com.example.nss.cms.service.CmsAssetReferenceService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CmsAssetReferenceControllerTest {
  @Test
  void delegatesReferenceToUseCase() {
    CmsAssetReferenceService service = mock(CmsAssetReferenceService.class);
    CmsAssetReferenceController controller = new CmsAssetReferenceController(service);
    UUID assetId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();

    controller.attach(assetId, revisionId, new AssetReferenceRequest("alt", "caption", "credit"));

    verify(service).attach(assetId, revisionId, "alt", "caption", "credit");
  }
}
