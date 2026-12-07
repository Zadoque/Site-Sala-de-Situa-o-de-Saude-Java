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
    var service = new CmsAssetService(repository, org.mapstruct.factory.Mappers.getMapper(AssetMapper.class));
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
  void reencodesPngAndRemovesEmbeddedTextMetadata() throws Exception {
    var root = Files.createTempDirectory("nss-cms-assets-");
    var repository = mock(CmsAssetRepository.class);
    when(repository.findOwnerId("writer@example.com")).thenReturn(42L);
    var service = new CmsAssetService(repository, org.mapstruct.factory.Mappers.getMapper(AssetMapper.class));
    var field = CmsAssetService.class.getDeclaredField("assetRoot");
    field.setAccessible(true);
    field.set(service, root.toString());

    service.upload(pngWithTextMetadata(), "logo", null, null);

    String stored =
        new String(
            Files.readAllBytes(Files.list(root).findFirst().orElseThrow()),
            java.nio.charset.StandardCharsets.ISO_8859_1);
    org.junit.jupiter.api.Assertions.assertFalse(stored.contains("Author"));
    org.junit.jupiter.api.Assertions.assertFalse(stored.contains("private metadata"));
  }

  @Test
  void acceptsAndReencodesWebp() throws Exception {
    var source = new ByteArrayOutputStream();
    org.junit.jupiter.api.Assertions.assertTrue(
        ImageIO.write(new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB), "webp", source));
    var root = Files.createTempDirectory("nss-cms-assets-");
    var repository = mock(CmsAssetRepository.class);
    when(repository.findOwnerId("writer@example.com")).thenReturn(42L);
    var service = new CmsAssetService(repository, org.mapstruct.factory.Mappers.getMapper(AssetMapper.class));
    var field = CmsAssetService.class.getDeclaredField("assetRoot");
    field.setAccessible(true);
    field.set(service, root.toString());

    var result = service.upload(source.toByteArray(), "logo", null, null);

    assertEquals("image/webp", result.mimeType());
    assertEquals(1, Files.list(root).count());
  }

  @Test
  void rejectsContentWithAnUntrustedSignature() {
    var service = new CmsAssetService(mock(CmsAssetRepository.class), org.mapstruct.factory.Mappers.getMapper(AssetMapper.class));
    var file = new MockMultipartFile("file", "x.jpg", "image/jpeg", "not-an-image".getBytes());

    assertThrows(ServiceFailure.class, () -> service.upload(file.getBytes(), null, null, null));
  }

  @Test
  void rejectsDirectUploadWithoutAnEditorialRoleBeforePersistence() throws Exception {
    SecurityContextHolder.clearContext();
    var repository = mock(CmsAssetRepository.class);
    var service = new CmsAssetService(repository, org.mapstruct.factory.Mappers.getMapper(AssetMapper.class));

    assertThrows(
        org.springframework.security.access.AccessDeniedException.class,
        () -> service.upload(png(), "logo", null, null));

    verify(repository, never()).findOwnerId("writer@example.com");
  }

  @Test
  void chiefGeneralCanUploadTeamPhotography() throws Exception {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("chief@example.com", null, "ROLE_CHEFE_GERAL"));
    var root = Files.createTempDirectory("nss-team-assets-");
    var repository = mock(CmsAssetRepository.class);
    when(repository.findOwnerId("chief@example.com")).thenReturn(43L);
    var service = new CmsAssetService(repository, org.mapstruct.factory.Mappers.getMapper(AssetMapper.class));
    var field = CmsAssetService.class.getDeclaredField("assetRoot");
    field.setAccessible(true);
    field.set(service, root.toString());

    var result = service.upload(png(), "Retrato da equipe", null, null);

    assertEquals("image/png", result.mimeType());
    verify(repository).findOwnerId("chief@example.com");
    verify(repository)
        .insert(
            org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.eq(43L),
            org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.eq("image/png"),
            org.mockito.ArgumentMatchers.anyLong(),
            org.mockito.ArgumentMatchers.eq(2),
            org.mockito.ArgumentMatchers.eq(1),
            org.mockito.ArgumentMatchers.eq("Retrato da equipe"),
            org.mockito.ArgumentMatchers.isNull(),
            org.mockito.ArgumentMatchers.isNull());
  }

  private byte[] png() throws Exception {
    var image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
    var output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    return output.toByteArray();
  }

  private byte[] pngWithTextMetadata() throws Exception {
    byte[] original = png();
    byte[] data = "Author\0private metadata".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
    byte[] type = "tEXt".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    java.util.zip.CRC32 crc = new java.util.zip.CRC32();
    crc.update(type);
    crc.update(data);
    java.nio.ByteBuffer chunk = java.nio.ByteBuffer.allocate(data.length + 12);
    chunk.putInt(data.length).put(type).put(data).putInt((int) crc.getValue());
    int idat = 8;
    while (idat < original.length
        && !new String(original, idat + 4, 4, java.nio.charset.StandardCharsets.US_ASCII)
            .equals("IDAT")) idat += 12 + java.nio.ByteBuffer.wrap(original, idat, 4).getInt();
    byte[] result = new byte[original.length + chunk.array().length];
    System.arraycopy(original, 0, result, 0, idat);
    System.arraycopy(chunk.array(), 0, result, idat, chunk.array().length);
    System.arraycopy(original, idat, result, idat + chunk.array().length, original.length - idat);
    return result;
  }
}
