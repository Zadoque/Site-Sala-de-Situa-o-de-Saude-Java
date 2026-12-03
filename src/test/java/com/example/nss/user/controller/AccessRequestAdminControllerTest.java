package com.example.nss.user.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.user.dto.request.AccessDecisionRequest;
import com.example.nss.user.dto.response.AccessRequestPageResponse;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.service.AccessRequestService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessRequestAdminControllerTest {
  @Test
  void delegatesPendingPageResponse() {
    AccessRequestService service = mock(AccessRequestService.class);
    UUID id = UUID.randomUUID();
    when(service.pending(0, 20))
        .thenReturn(
            new AccessRequestPageResponse(
                List.of(
                    new AccessRequestStatusResponse(
                        id,
                        "PENDING_REVIEW",
                        java.time.Instant.now(),
                        null,
                        "Applicant",
                        "applicant@example.test",
                        "reason",
                        List.of(),
                        List.of())),
                0,
                20,
                1,
                1,
                false));
    var controller = new AccessRequestAdminController(service);
    assertEquals(1, controller.list(0, 20).items().size());
  }

  @Test
  void forwardsTheExistingStepUpHeaderAndDecisionBodyToTheUseCase() {
    AccessRequestService service = mock(AccessRequestService.class);
    UUID id = UUID.randomUUID();
    var result =
        new AccessRequestStatusResponse(
            id,
            "REJECTED",
            java.time.Instant.now(),
            null,
            "Applicant",
            "applicant@example.test",
            "reason",
            List.of(),
            List.of());
    when(service.decide(eq(id), any(), eq("key"), eq("proof"))).thenReturn(result);

    var response =
        new AccessRequestAdminController(service)
            .decide(id, "key", "proof", new AccessDecisionRequest("REJECT", "reason", null));

    assertEquals(200, response.getStatusCode().value());
    verify(service).decide(id, new AccessDecisionRequest("REJECT", "reason", null), "key", "proof");
  }
}
