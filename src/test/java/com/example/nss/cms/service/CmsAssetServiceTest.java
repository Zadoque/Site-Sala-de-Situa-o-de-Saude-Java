package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.cms.dto.mapper.AssetMapper;
import com.example.nss.cms.repository.CmsAssetRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class CmsAssetServiceTest {
  @BeforeEach
  void authenticateWriter() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("writer@example.com", null, "ROLE_ESCRITOR"));
  }

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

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

    var result = service.upload(bytes, "logo", null, null);

    assertEquals("image/png", result.mimeType());
    assertEquals(2, result.widthPx());
    assertEquals(1, result.heightPx());
    assertEquals(1, Files.list(root).count());
  }

  @Test
  void rejectsContentWithAnUntrustedSignature() {
    var service = new CmsAssetService(mock(CmsAssetRepository.class), new AssetMapper());
    var file = new MockMultipartFile("file", "x.jpg", "image/jpeg", "not-an-image".getBytes());

    assertThrows(ServiceFailure.class, () -> service.upload(file.getBytes(), null, null, null));
  }

  @Test
  void rejectsDirectUploadWithoutAnEditorialRoleBeforePersistence() throws Exception {
    SecurityContextHolder.clearContext();
    var repository = mock(CmsAssetRepository.class);
    var service = new CmsAssetService(repository, new AssetMapper());

    assertThrows(
        org.springframework.security.access.AccessDeniedException.class,
        () -> service.upload(png(), "logo", null, null));

    verify(repository, never()).findOwnerId("writer@example.com");
  }

  private byte[] png() throws Exception {
    var image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
    var output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    return output.toByteArray();
  }
}
