package com.example.nss.cms.service;

import com.example.nss.cms.repository.PrivateAssetRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PrivateAssetService {
  private final PrivateAssetRepository repository;

  @Value("${nss.cms-asset-root:/data/cms-assets}")
  private String assetRoot;

  public PublicAssetService.Asset resource(UUID assetId) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Set<String> roles =
        Set.of("ROLE_ADMINISTRADOR", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE", "ROLE_CHEFE_GERAL");
    if (auth == null
        || !auth.isAuthenticated()
        || auth instanceof AnonymousAuthenticationToken
        || auth.getAuthorities().stream().noneMatch(a -> roles.contains(a.getAuthority())))
      throw new org.springframework.security.access.AccessDeniedException(
          "Papel editorial obrigatório");
    long actor = repository.actorId(auth.getName());
    boolean elevated =
        auth.getAuthorities().stream()
            .anyMatch(
                a ->
                    Set.of("ROLE_ADMINISTRADOR", "ROLE_ESCRITOR_CHEFE").contains(a.getAuthority()));
    boolean teamManager =
        auth.getAuthorities().stream().anyMatch(a -> "ROLE_CHEFE_GERAL".equals(a.getAuthority()));
    var asset = repository.findAuthorized(assetId, actor, elevated, teamManager);
    if (asset == null)
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "mídia não encontrada");
    Path root = Path.of(assetRoot).toAbsolutePath().normalize();
    Path file = root.resolve(asset.objectKey()).normalize();
    if (!file.startsWith(root) || !Files.isRegularFile(file))
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "Recurso não encontrado");
    return new PublicAssetService.Asset(new FileSystemResource(file), asset.mimeType());
  }
}
