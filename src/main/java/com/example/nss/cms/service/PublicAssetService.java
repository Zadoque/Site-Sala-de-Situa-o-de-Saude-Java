package com.example.nss.cms.service;

import com.example.nss.cms.repository.PublicAssetRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PublicAssetService {
  private final PublicAssetRepository repository;

  @org.springframework.beans.factory.annotation.Value("${nss.cms-asset-root:/data/cms-assets}")
  private String assetRoot;

  public Asset resource(UUID assetId) {
    var asset = repository.findPublishedAsset(assetId);
    if (asset == null)
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "mídia não encontrada");
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    Path file = root.resolve(asset.objectKey()).normalize();
    if (!file.startsWith(root) || !Files.isRegularFile(file))
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "Recurso não encontrado");
    return new Asset(
        new FileSystemResource(file),
        asset.mimeType() == null ? "application/octet-stream" : asset.mimeType());
  }

  public record Asset(Resource resource, String contentType) {}
}
