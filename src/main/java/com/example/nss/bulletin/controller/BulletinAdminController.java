package com.example.nss.bulletin.controller;

import com.example.nss.bulletin.dto.PublicBulletinPage;
import com.example.nss.bulletin.dto.PublicBulletinResponse;
import com.example.nss.bulletin.service.BulletinAdminService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bulletins")
@RequiredArgsConstructor
public class BulletinAdminController {
  private final BulletinAdminService service;
  @GetMapping @PreAuthorize("hasAnyRole('CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')") public PublicBulletinPage page(@RequestParam(required=false) String disease,@RequestParam(required=false) String competence,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.page(disease,competence,page,size);}
  @PostMapping("/{id}/decision") @PreAuthorize("hasAnyRole('CHEFE_GERAL','AGENTE_EPIDEMIOLOGICO')") public PublicBulletinResponse decision(@PathVariable UUID id,@RequestBody BulletinDecision input,Authentication auth){return service.decision(id,input.decision(),input.expectedVersion(),auth.getName());}
  @PostMapping("/{id}/unpublish") @PreAuthorize("hasRole('CHEFE_GERAL')") public PublicBulletinResponse unpublish(@PathVariable UUID id,@RequestBody BulletinDecision input,Authentication auth){return service.unpublish(id,input.expectedVersion(),auth.getName());}
  public record BulletinDecision(String decision,long expectedVersion){}
}
