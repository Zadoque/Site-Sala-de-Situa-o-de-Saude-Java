package com.example.nss.cms.service;

import com.example.nss.cms.dto.mapper.AssetMapper;
import com.example.nss.cms.dto.response.AssetResponse;
import com.example.nss.cms.repository.CmsAssetRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CmsAssetService {
  private static final long MAX_BYTES = 10L * 1024 * 1024;
  private final CmsAssetRepository repository;
  private final AssetMapper mapper;

  @Value("${nss.cms-asset-root:/data/cms-assets}")
  private String assetRoot;

  public AssetResponse upload(byte[] bytes, String altText, String license, String credit) {
    Authentication authentication =
        requireRole("ROLE_ADMIN", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES)
      throw new ServiceFailure(ServiceFailure.Kind.PAYLOAD_TOO_LARGE, "imagem excede 10 MiB");
    String mime = sniff(bytes);
    BufferedImage image;
    try {
      image = ImageIO.read(new ByteArrayInputStream(bytes));
    } catch (IOException e) {
      throw new ServiceFailure(
          ServiceFailure.Kind.CONTENT_INVALID, "apenas JPEG/PNG decodificáveis são aceitos", e);
    }
    if (image == null) throw invalid();
    String hash = sha256(bytes);
    UUID id = UUID.randomUUID();
    String extension = "image/png".equals(mime) ? ".png" : ".jpg";
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    Path target = root.resolve(id + extension).normalize();
    if (!target.startsWith(root))
      throw new ServiceFailure(ServiceFailure.Kind.STORAGE_FAILURE, "armazenamento inválido");
    try {
      Files.createDirectories(root);
      Files.write(target, bytes);
      Long owner = repository.findOwnerId(authentication.getName());
      repository.insert(
          id,
          owner,
          target.getFileName().toString(),
          hash,
          mime,
          bytes.length,
          image.getWidth(),
          image.getHeight(),
          clean(altText),
          clean(license),
          clean(credit));
      return mapper.toResponse(id, hash, mime, bytes.length, image.getWidth(), image.getHeight());
    } catch (ServiceFailure e) {
      try {
        Files.deleteIfExists(target);
      } catch (IOException ignored) {
      }
      throw e;
    } catch (Exception e) {
      try {
        Files.deleteIfExists(target);
      } catch (IOException ignored) {
      }
      throw new ServiceFailure(
          ServiceFailure.Kind.STORAGE_FAILURE, "não foi possível persistir a mídia", e);
    }
  }

  private String sniff(byte[] b) {
    if (b.length >= 8 && (b[0] & 0xff) == 0x89 && b[1] == 0x50 && b[2] == 0x4e && b[3] == 0x47)
      return "image/png";
    if (b.length >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff)
      return "image/jpeg";
    throw invalid();
  }

  private ServiceFailure invalid() {
    return new ServiceFailure(
        ServiceFailure.Kind.CONTENT_INVALID, "apenas JPEG/PNG decodificáveis são aceitos");
  }

  private String clean(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private Authentication requireRole(String... roles) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    Set<String> required = Set.of(roles);
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken
        || authentication.getAuthorities().stream()
            .noneMatch(authority -> required.contains(authority.getAuthority())))
      throw new org.springframework.security.access.AccessDeniedException(
          "Papel editorial obrigatório");
    return authentication;
  }

  private String sha256(byte[] value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
