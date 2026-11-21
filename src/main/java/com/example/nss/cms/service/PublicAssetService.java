package com.example.nss.cms.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
@RequiredArgsConstructor
public class PublicAssetService {
  private final JdbcTemplate jdbc;
  @org.springframework.beans.factory.annotation.Value("${nss.cms-asset-root:/data/cms-assets}")
  private String assetRoot;

  public Asset resource(UUID assetId) {
    try {
      String objectKey = jdbc.queryForObject("SELECT a.object_key FROM cms.assets a JOIN cms.asset_references ar ON ar.asset_id=a.id "
          + "JOIN cms.post_revisions r ON r.id=ar.revision_id WHERE a.id=? AND r.state='PUBLISHED' LIMIT 1", String.class, assetId);
      Path root = Path.of(assetRoot).toAbsolutePath().normalize();
      Path file = root.resolve(objectKey).normalize();
      if (!file.startsWith(root) || !Files.isRegularFile(file)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      String mime = jdbc.queryForObject("SELECT mime_type FROM cms.assets WHERE id=?", String.class, assetId);
      return new Asset(new FileSystemResource(file), mime == null ? "application/octet-stream" : mime);
    } catch (EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "mídia não encontrada");
    }
  }

  public record Asset(Resource resource, String contentType) {}
}
