package com.example.nss.user.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.user.entity.AccessRequestPage;
import com.example.nss.user.entity.AccessRequestStatus;
import com.example.nss.user.service.StepUpProofService;
import com.example.nss.user.service.AccessRequestService;
import com.example.nss.user.service.UserService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessRequestAdminControllerTest {
  @Test
  void mapsPendingPageToHttpResponse() {
    AccessRequestService service = mock(AccessRequestService.class);
    UUID id = UUID.randomUUID();
    when(service.pending(0, 20))
        .thenReturn(
            new AccessRequestPage(
                List.of(
                    new AccessRequestStatus(id, "PENDING_REVIEW", java.time.Instant.now(), null)),
                0,
                20,
                1));
    var controller =
        new AccessRequestAdminController(service, mock(UserService.class), mock(StepUpProofService.class));
    assertEquals(1, controller.list(0, 20).items().size());
  }
}
