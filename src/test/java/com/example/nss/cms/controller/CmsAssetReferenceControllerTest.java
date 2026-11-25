package com.example.nss.cms.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.cms.dto.request.AssetReferenceRequest;
import com.example.nss.cms.service.CmsAssetReferenceService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class CmsAssetReferenceControllerTest {
  @Test
  void attachesReferenceAndIdentifiesChiefEditor() {
    CmsAssetReferenceService service = mock(CmsAssetReferenceService.class);
    CmsAssetReferenceController controller = new CmsAssetReferenceController(service);
    Authentication authentication = mock(Authentication.class);
    UUID assetId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    when(authentication.getAuthorities())
        .thenAnswer(invocation -> List.of(new SimpleGrantedAuthority("ROLE_ESCRITOR_CHEFE")));
    when(authentication.getName()).thenReturn("editor");

    controller.attach(
        assetId, revisionId, new AssetReferenceRequest("alt", "caption", "credit"), authentication);

    verify(service).attach(assetId, revisionId, "alt", "caption", "credit", "editor", true);
  }
}
