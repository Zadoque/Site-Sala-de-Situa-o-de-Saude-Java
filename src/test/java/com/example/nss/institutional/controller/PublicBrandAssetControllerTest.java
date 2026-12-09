package com.example.nss.institutional.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.institutional.service.BrandService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;

class PublicBrandAssetControllerTest {
  @Test
  void returnsAssetWithItsMediaType() {
    BrandService service = mock(BrandService.class);
    PublicBrandAssetController controller = new PublicBrandAssetController(service);
    UUID assetId = UUID.randomUUID();
    ByteArrayResource resource = new ByteArrayResource(new byte[] {1});
    when(service.resource(assetId)).thenReturn(new BrandService.Asset(resource, "image/png"));

    var response = controller.get(assetId);

    assertEquals(MediaType.IMAGE_PNG, response.getHeaders().getContentType());
    assertSame(resource, response.getBody());
  }

  @Test
  void defaultsToOctetStreamWhenAssetHasNoMediaType() {
    BrandService service = mock(BrandService.class);
    PublicBrandAssetController controller = new PublicBrandAssetController(service);
    UUID assetId = UUID.randomUUID();
    ByteArrayResource resource = new ByteArrayResource(new byte[] {1});
    when(service.resource(assetId)).thenReturn(new BrandService.Asset(resource, null));

    assertEquals(
        MediaType.APPLICATION_OCTET_STREAM, controller.get(assetId).getHeaders().getContentType());
  }
}
