package com.example.nss.institutional.service;

import java.util.List;
import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;

@Service
@RequiredArgsConstructor
public class BrandService {
  private final JdbcTemplate jdbc;
  @Value("${nss.brand-asset-root:/data/institutional-assets}") private String assetRoot;

  public Map<String, Object> published() {
    List<Map<String, Object>> assets = jdbc.query(
        "SELECT id,institution_code,origin_url,rights_reference,version FROM institutional.brand_assets "
            + "WHERE status='APPROVED' ORDER BY institution_code,version DESC,id",
        (rs, row) -> {
          Map<String, Object> asset = new java.util.LinkedHashMap<>();
          asset.put("id", rs.getObject("id"));
          asset.put("institutionCode", rs.getString("institution_code"));
          asset.put("originUrl", rs.getString("origin_url"));
          asset.put("rightsReference", rs.getString("rights_reference"));
          asset.put("version", rs.getInt("version"));
          return asset;
        });
    return Map.of(
        "version", "1.1",
        "wordmark", Map.of("mode", "TYPOGRAPHIC_FALLBACK", "text", "NSS"),
        "institutionalOrder", List.of("UENF", "PROPPG/PROEX", "CCTA/CCT/CBB", "LSA/LCCOMP/LRB", "NSS"),
        "assets", assets);
  }

  public Asset resource(UUID id) {
    String objectKey;
    try {
      objectKey = jdbc.queryForObject("SELECT object_key FROM institutional.brand_assets WHERE id=? AND status='APPROVED'", String.class, id);
    } catch (org.springframework.dao.EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "ativo institucional não encontrado");
    }
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    Path file = root.resolve(objectKey == null ? "" : objectKey).normalize();
    if (!file.startsWith(root) || !Files.isRegularFile(file)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "ativo institucional não encontrado");
    try { return new Asset(new FileSystemResource(file), Files.probeContentType(file)); }
    catch (java.io.IOException e) { throw new ResponseStatusException(HttpStatus.NOT_FOUND, "ativo institucional não encontrado"); }
  }

  public record Asset(Resource resource, String contentType) {}
}
