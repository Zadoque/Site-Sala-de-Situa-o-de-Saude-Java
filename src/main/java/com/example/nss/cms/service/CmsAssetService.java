package com.example.nss.cms.service;

import com.example.nss.cms.dto.mapper.AssetMapper;
import com.example.nss.cms.dto.response.AssetResponse;
import com.example.nss.cms.repository.CmsAssetRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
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
  private static final long MAX_PIXELS = 40_000_000L;
  private final CmsAssetRepository repository;
  private final AssetMapper mapper;

  @Value("${nss.cms-asset-root:/data/cms-assets}")
  private String assetRoot;

  public AssetResponse upload(byte[] bytes, String altText, String license, String credit) {
    Authentication authentication =
        requireRole(
            "ROLE_ADMINISTRADOR", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE", "ROLE_CHEFE_GERAL");
    if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES)
      throw new ServiceFailure(ServiceFailure.Kind.PAYLOAD_TOO_LARGE, "imagem excede 10 MiB");
    SanitizedImage sanitized = sanitize(bytes);
    String hash = sha256(sanitized.bytes());
    UUID id = UUID.randomUUID();
    String extension =
        switch (sanitized.mime()) {
          case "image/png" -> ".png";
          case "image/webp" -> ".webp";
          default -> ".jpg";
        };
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    Path target = root.resolve(id + extension).normalize();
    if (!target.startsWith(root))
      throw new ServiceFailure(ServiceFailure.Kind.STORAGE_FAILURE, "armazenamento inválido");
    try {
      Files.createDirectories(root);
      Files.write(target, sanitized.bytes());
      Long owner = repository.findOwnerId(authentication.getName());
      repository.insert(
          id,
          owner,
          target.getFileName().toString(),
          hash,
          sanitized.mime(),
          sanitized.bytes().length,
          sanitized.width(),
          sanitized.height(),
          clean(altText),
          clean(license),
          clean(credit));
      return mapper.toResponse(
          id,
          hash,
          sanitized.mime(),
          sanitized.bytes().length,
          sanitized.width(),
          sanitized.height());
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

  private SanitizedImage sanitize(byte[] bytes) {
    try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      if (input == null) throw invalid();
      var readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) throw invalid();
      ImageReader reader = readers.next();
      try {
        reader.setInput(input, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width < 1 || height < 1 || (long) width * height > MAX_PIXELS)
          throw new ServiceFailure(
              ServiceFailure.Kind.PAYLOAD_TOO_LARGE, "dimensões excedem 40 megapixels");
        String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
        String mime =
            switch (format) {
              case "jpg", "jpeg" -> "image/jpeg";
              case "png" -> "image/png";
              case "webp" -> "image/webp";
              default -> throw invalid();
            };
        BufferedImage image = reader.read(0);
        if (image == null) throw invalid();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        String writerFormat = "image/jpeg".equals(mime) ? "jpeg" : format;
        if (!ImageIO.write(image, writerFormat, output)) throw invalid();
        byte[] sanitized = output.toByteArray();
        if (sanitized.length == 0 || sanitized.length > MAX_BYTES)
          throw new ServiceFailure(
              ServiceFailure.Kind.PAYLOAD_TOO_LARGE, "imagem reprocessada excede 10 MiB");
        return new SanitizedImage(sanitized, mime, width, height);
      } finally {
        reader.dispose();
      }
    } catch (ServiceFailure exception) {
      throw exception;
    } catch (IOException | RuntimeException exception) {
      throw new ServiceFailure(
          ServiceFailure.Kind.CONTENT_INVALID, "imagem inválida ou não suportada", exception);
    }
  }

  private record SanitizedImage(byte[] bytes, String mime, int width, int height) {}

  private ServiceFailure invalid() {
    return new ServiceFailure(
        ServiceFailure.Kind.CONTENT_INVALID, "apenas JPEG, PNG ou WebP decodificáveis são aceitos");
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
