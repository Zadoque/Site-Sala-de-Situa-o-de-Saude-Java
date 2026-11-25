package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.cms.repository.PublicAssetRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class PublicAssetServiceTest {
  @TempDir Path root;

  @Test
  void refusesAssetKeysOutsideTheConfiguredRoot() {
    var repository = mock(PublicAssetRepository.class);
    when(repository.findPublishedAsset(org.mockito.ArgumentMatchers.any()))
        .thenReturn(new PublicAssetRepository.AssetMetadata("../secret.txt", "text/plain"));
    var service = new PublicAssetService(repository);
    ReflectionTestUtils.setField(service, "assetRoot", root.toString());

    assertThrows(ResponseStatusException.class, () -> service.resource(UUID.randomUUID()));
  }

  @Test
  void servesOnlyPublishedFilesFromTheConfiguredRoot() throws Exception {
    var repository = mock(PublicAssetRepository.class);
    var file = Files.writeString(root.resolve("image.png"), "asset");
    when(repository.findPublishedAsset(org.mockito.ArgumentMatchers.any()))
        .thenReturn(
            new PublicAssetRepository.AssetMetadata(root.relativize(file).toString(), "image/png"));
    var service = new PublicAssetService(repository);
    ReflectionTestUtils.setField(service, "assetRoot", root.toString());

    var result = service.resource(UUID.randomUUID());

    org.junit.jupiter.api.Assertions.assertEquals("image/png", result.contentType());
  }
}
