package com.example.nss.cms.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CmsAssetService {
  private static final long MAX_BYTES = 10L * 1024 * 1024;
  private final JdbcTemplate jdbc;
  @Value("${nss.cms-asset-root:/data/cms-assets}") private String assetRoot;

  public AssetResponse upload(MultipartFile file, String altText, String license, String credit, String principal) {
    if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "imagem excede 10 MiB");
    byte[] bytes;
    try { bytes = file.getBytes(); } catch (IOException e) { throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "não foi possível ler a imagem", e); }
    String mime = sniff(bytes);
    BufferedImage image;
    try { image = ImageIO.read(new ByteArrayInputStream(bytes)); } catch (IOException e) { throw invalid(); }
    if (image == null) throw invalid();
    String hash = sha256(bytes);
    UUID id = UUID.randomUUID();
    String extension = "image/png".equals(mime) ? ".png" : ".jpg";
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    Path target = root.resolve(id + extension).normalize();
    if (!target.startsWith(root)) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "armazenamento inválido");
    try {
      Files.createDirectories(root);
      Files.write(target, bytes);
      Long owner = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
      jdbc.update("INSERT INTO cms.assets(id,owner_user_id,object_key,sha256,mime_type,size_bytes,width_px,height_px,alt_text,license_code,credit_text) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
          id, owner, target.getFileName().toString(), hash, mime, bytes.length, image.getWidth(), image.getHeight(), clean(altText), clean(license), clean(credit));
      return new AssetResponse(id, hash, mime, bytes.length, image.getWidth(), image.getHeight());
    } catch (Exception e) {
      try { Files.deleteIfExists(target); } catch (IOException ignored) { }
      if (e instanceof ResponseStatusException r) throw r;
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "não foi possível persistir a mídia", e);
    }
  }

  private String sniff(byte[] b) {
    if (b.length >= 8 && (b[0] & 0xff) == 0x89 && b[1] == 0x50 && b[2] == 0x4e && b[3] == 0x47) return "image/png";
    if (b.length >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff) return "image/jpeg";
    throw invalid();
  }
  private ResponseStatusException invalid() { return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "apenas JPEG/PNG decodificáveis são aceitos"); }
  private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
  private String sha256(byte[] value) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value)); } catch (Exception e) { throw new IllegalStateException(e); } }
  public record AssetResponse(UUID id, String sha256, String mimeType, long sizeBytes, int widthPx, int heightPx) {}
}
