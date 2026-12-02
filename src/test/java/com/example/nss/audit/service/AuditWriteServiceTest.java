package com.example.nss.audit.service;

import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.audit.repository.AuditRepository;
import com.example.nss.shared.audit.RequestAuditContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditWriteServiceTest {
  @Test
  void recordsExplicitRequestMetadataWithoutServletContextLookup() {
    var repository = mock(AuditRepository.class);
    when(repository.roleSnapshot(7L)).thenReturn("ESCRITOR");
    var service = new AuditWriteService(repository);
    var requestId = UUID.randomUUID();
    var revisionId = UUID.randomUUID();
    var context =
        new RequestAuditContext(requestId.toString(), "https://nss.test", "/api/v1/posts");

    service.recordCmsSuccess(
        7L, "CMS_POST_CREATED", revisionId, "DRAFT", "checksum", null, null, context);

    verify(repository)
        .recordCmsSuccess(
            eq(7L),
            eq("CMS_POST_CREATED"),
            eq("ESCRITOR"),
            eq(revisionId.toString()),
            eq(requestId),
            eq("DRAFT"),
            eq("checksum"),
            eq(null),
            eq(null),
            eq("https://nss.test"),
            eq(requestId.toString()));
  }
}
