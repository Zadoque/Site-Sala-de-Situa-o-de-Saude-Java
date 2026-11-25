package com.example.nss.bulletin.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.bulletin.dto.mapper.PublicBulletinMapper;
import com.example.nss.bulletin.repository.BulletinAdminRepository;
import com.example.nss.shared.service.CacheEpochService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class BulletinAdminServiceTest {
  @Test
  void agentWithoutActiveApprovalGrantCannotDecide() {
    BulletinAdminRepository repository = mock(BulletinAdminRepository.class);
    when(repository.userId("agent@example.com")).thenReturn(7L);
    when(repository.canApprove(eq(7L), org.mockito.ArgumentMatchers.any(UUID.class)))
        .thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () ->
            new BulletinAdminService(
                    repository, mock(CacheEpochService.class), new PublicBulletinMapper())
                .decision(UUID.randomUUID(), "APPROVE", 1L, "agent@example.com"));
  }
}
