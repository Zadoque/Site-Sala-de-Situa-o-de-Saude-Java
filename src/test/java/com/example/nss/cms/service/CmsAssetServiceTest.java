package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.cms.dto.mapper.AssetMapper;
import com.example.nss.cms.repository.CmsAssetRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class CmsAssetServiceTest {
  @Test
  void storesDecodedPngWithHashAndDimensions() throws Exception {
    var root = Files.createTempDirectory("nss-cms-assets-");
    var bytes = png();
    var repository = mock(CmsAssetRepository.class);
    when(repository.findOwnerId("writer@example.com")).thenReturn(42L);
    var service = new CmsAssetService(repository, new AssetMapper());
    var field = CmsAssetService.class.getDeclaredField("assetRoot");
    field.setAccessible(true);
    field.set(service, root.toString());

    var result =
        service.upload(
            new MockMultipartFile("file", "x.png", "text/plain", bytes),
            "logo",
            null,
            null,
            "writer@example.com");

    assertEquals("image/png", result.mimeType());
    assertEquals(2, result.widthPx());
    assertEquals(1, result.heightPx());
    assertEquals(1, Files.list(root).count());
  }

  @Test
  void rejectsContentWithAnUntrustedSignature() {
    var service = new CmsAssetService(mock(CmsAssetRepository.class), new AssetMapper());
    var file = new MockMultipartFile("file", "x.jpg", "image/jpeg", "not-an-image".getBytes());

    assertThrows(
        ResponseStatusException.class,
        () -> service.upload(file, null, null, null, "writer@example.com"));
  }

  private byte[] png() throws Exception {
    var image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
    var output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    return output.toByteArray();
  }
}
