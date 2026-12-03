package com.example.nss.municipal.service;

import com.example.nss.municipal.dto.mapper.MunicipalUploadMapper;
import com.example.nss.municipal.dto.request.UploadContent;
import com.example.nss.municipal.dto.response.MunicipalUploadPageResponse;
import com.example.nss.municipal.dto.response.MunicipalUploadResponse;
import com.example.nss.municipal.exception.DuplicateUploadException;
import com.example.nss.municipal.repository.MunicipalUploadRepository;
import com.example.nss.municipal.repository.MunicipalUploadRow;
import com.example.nss.municipal.security.MunicipalUploadAuthorization;
import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.shared.exception.ServiceFailure;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MunicipalUploadService {
  private final MunicipalUploadRepository repository;
  private final Path uploadRoot;
  private final MunicipalUploadMapper mapper;
  private final MunicipalUploadAuthorization authorization;

  public MunicipalUploadService(
      MunicipalUploadRepository repository,
      @Value("${nss.municipal-upload-root:/data/municipal-uploads}") String uploadRoot,
      MunicipalUploadMapper mapper,
      MunicipalUploadAuthorization authorization) {
    this.repository = repository;
    this.uploadRoot = Path.of(uploadRoot).toAbsolutePath().normalize();
    this.mapper = mapper;
    this.authorization = authorization;
  }

  @Transactional
  @PreAuthorize("@municipalUploadAuthorization.canUpload(authentication)")
  public MunicipalUploadResponse receive(
      String municipality,
      String disease,
      String competence,
      UploadContent file,
      UUID supersedes,
      String idempotencyKey) {
    long actor = authorization.requireMunicipalMember(municipality);
    if (file.size() == 0
        || !municipality.matches("[0-9]{7}")
        || !competence.matches("\\d{4}-(0[1-9]|1[0-2])"))
      throw new IllegalArgumentException("Metadados do upload inválidos");
    long limit = repository.maxUploadSize();
    if (file.size() > limit)
      throw new IllegalArgumentException("Arquivo excede a quota configurada");
    String hash = hash(file);
    long actorId = actor;
    String fingerprint =
        sha256(
            municipality
                + "\u0000"
                + disease
                + "\u0000"
                + competence
                + "\u0000"
                + hash
                + "\u0000"
                + supersedes);
    UUID replay = claim(actorId, idempotencyKey, fingerprint);
    if (replay != null) return mapper.toResponse(repository.find(replay, actorId, false));
    UUID duplicate = repository.findDuplicate(municipality, disease, competence, hash);
    if (duplicate != null) throw new DuplicateUploadException(duplicate);
    UUID id = UUID.randomUUID();
    String safetyReason = MunicipalUploadSafety.quarantineReason(file);
    String status =
        safeExtension(file.filename()) && safetyReason == null ? "VALIDATING" : "QUARANTINED";
    String objectKey = "municipal/" + id;
    Path stored = uploadRoot.resolve(objectKey).normalize();
    Path temporary = uploadRoot.resolve(objectKey + ".part-" + UUID.randomUUID()).normalize();
    if (!stored.startsWith(uploadRoot))
      throw new IllegalArgumentException("Caminho de armazenamento inválido");
    if (!temporary.startsWith(uploadRoot))
      throw new IllegalArgumentException("Caminho temporário inválido");
    try {
      Files.createDirectories(stored.getParent());
      try (InputStream input = file.openStream()) {
        Files.copy(input, temporary);
      }
      try {
        Files.move(temporary, stored, StandardCopyOption.ATOMIC_MOVE);
      } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
        Files.move(temporary, stored, StandardCopyOption.REPLACE_EXISTING);
      }
      repository.insertUpload(
          id,
          municipality,
          actor,
          disease,
          competence,
          file.filename(),
          objectKey,
          file.contentType(),
          file.size(),
          limit,
          hash,
          status,
          supersedes,
          status.equals("QUARANTINED")
              ? (safetyReason == null ? "extensão de arquivo não permitida" : safetyReason)
              : null);
      repository.enqueueReceived(
          id.toString(), municipality, status, authorization.principalName());
      repository.completeIdempotency(actorId, id, UUID.fromString(idempotencyKey));
    } catch (Exception exception) {
      try {
        Files.deleteIfExists(temporary);
      } catch (Exception ignored) {
      }
      try {
        Files.deleteIfExists(stored);
      } catch (Exception ignored) {
      }
      throw new IllegalArgumentException("Não foi possível armazenar o upload", exception);
    }
    return mapper.toResponse(
        new MunicipalUploadRow(
            id, municipality, disease, competence, hash, status, supersedes, limit));
  }

  @Transactional(readOnly = true)
  @PreAuthorize("@municipalUploadAuthorization.canRead(authentication)")
  public MunicipalUploadPageResponse page(String municipality, int page, int size) {
    if (page < 0 || size < 1 || size > 60)
      throw new IllegalArgumentException("page/size inválidos");
    var scope = authorization.requireReadScope();
    long total = repository.count(municipality, scope.actorId(), scope.broad());
    List<MunicipalUploadResponse> items =
        repository.page(municipality, scope.actorId(), scope.broad(), page, size).stream()
            .map(mapper::toResponse)
            .toList();
    return new MunicipalUploadPageResponse(items, page, size, total);
  }

  @Transactional(readOnly = true)
  @PreAuthorize("@municipalUploadAuthorization.canRead(authentication)")
  public MunicipalUploadResponse find(UUID id) {
    var scope = authorization.requireReadScope();
    return mapper.toResponse(repository.find(id, scope.actorId(), scope.broad()));
  }

  @Transactional
  @PreAuthorize("@municipalUploadAuthorization.canReview(authentication)")
  public MunicipalUploadResponse validate(UUID id, String decision, String reason) {
    long actor = authorization.requireReviewer();
    String status =
        switch (decision) {
          case "ACCEPT" -> "VALID";
          case "REJECT" -> "REJECTED";
          default -> "QUARANTINED";
        };
    int changed = repository.validate(id, status, "ACCEPT".equals(decision) ? null : reason.trim());
    if (changed != 1)
      throw new IllegalArgumentException("Upload não está disponível para validação");
    repository.insertValidation(id, status, decision, reason.trim(), actor);
    return mapper.toResponse(repository.find(id, actor, true));
  }

  @Transactional(readOnly = true)
  @PreAuthorize("@municipalUploadAuthorization.canReview(authentication)")
  public org.springframework.core.io.Resource download(UUID id) {
    authorization.requireReviewerAccess();
    var row = repository.findDownload(id);
    if (!"VALID".equals(row.status()))
      throw new IllegalArgumentException("Upload não está disponível para download");
    Path path = uploadRoot.resolve(row.objectKey()).normalize();
    if (!path.startsWith(uploadRoot) || !Files.isRegularFile(path))
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "Recurso não encontrado");
    return new org.springframework.core.io.FileSystemResource(path);
  }

  private String hash(UploadContent file) {
    try (InputStream input = file.openStream()) {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] buffer = new byte[8192];
      while (true) {
        int read = input.read(buffer);
        if (read == -1) break;
        digest.update(buffer, 0, read);
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (Exception exception) {
      throw new IllegalArgumentException("Não foi possível ler o arquivo", exception);
    }
  }

  private UUID claim(long actor, String key, String fingerprint) {
    UUID id;
    try {
      id = UUID.fromString(key);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("Idempotency-Key deve ser UUID", exception);
    }
    String route = "POST:/api/v1/municipal/uploads";
    var existing = repository.idempotency(actor, route, id);
    if (existing != null) {
      if (!fingerprint.equals(existing.fingerprint())
          || !"COMPLETED".equals(existing.status())
          || existing.resourceRef() == null
          || existing.resourceRef().isBlank()) throw new IdempotencyConflictException();
      return UUID.fromString(existing.resourceRef());
    }
    if (!repository.insertIdempotency(actor, route, id, fingerprint))
      throw new IdempotencyConflictException();
    return null;
  }

  private String sha256(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException("SHA-256 indisponível", exception);
    }
  }

  private boolean safeExtension(String name) {
    return name != null
        && name.matches("(?i).+\\.(csv|xls|xlsx)")
        && !name.contains("..")
        && !name.contains("/")
        && !name.contains("\\\\");
  }
}
