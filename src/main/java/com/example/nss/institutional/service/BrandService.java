package com.example.nss.institutional.service;

import com.example.nss.institutional.dto.mapper.InstitutionalMapper;
import com.example.nss.institutional.dto.response.BrandAssetResponse;
import com.example.nss.institutional.dto.response.BrandResponse;
import com.example.nss.institutional.repository.BrandRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class BrandService {
  private final BrandRepository repository;
  private final InstitutionalMapper mapper;

  @Value("${nss.brand-asset-root:/data/institutional-assets}")
  private String assetRoot;

  public BrandResponse published() {
    List<BrandAssetResponse> assets =
        repository.approvedAssets().stream().map(mapper::toBrandAsset).toList();
    return mapper.toBrand(assets);
  }

  public Asset resource(UUID id) {
    String objectKey;
    try {
      objectKey = repository.approvedObjectKey(id);
    } catch (org.springframework.dao.EmptyResultDataAccessException e) {
      throw new ResponseStatusException(
          HttpStatus.NOT_FOUND, "ativo institucional não encontrado", e);
    }
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    Path file = root.resolve(objectKey == null ? "" : objectKey).normalize();
    if (!file.startsWith(root) || !Files.isRegularFile(file))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "ativo institucional não encontrado");
    try {
      return new Asset(new FileSystemResource(file), Files.probeContentType(file));
    } catch (java.io.IOException e) {
      throw new ResponseStatusException(
          HttpStatus.NOT_FOUND, "ativo institucional não encontrado", e);
    }
  }

  public record Asset(Resource resource, String contentType) {}
}
