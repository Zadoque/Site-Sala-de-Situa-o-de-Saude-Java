package com.example.nss.cms.controller;

import com.example.nss.cms.dto.request.PostRequest;
import com.example.nss.cms.dto.request.PostReviewRequest;
import com.example.nss.cms.dto.request.PostSubmissionRequest;
import com.example.nss.cms.dto.request.PostUnpublishRequest;
import com.example.nss.cms.dto.response.PostPageResponse;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.service.CmsPostAuthoringService;
import com.example.nss.cms.service.CmsPostQueryService;
import com.example.nss.cms.service.CmsPostWorkflowService;
import com.example.nss.shared.audit.RequestAuditContext;
import com.example.nss.shared.security.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/posts")
@RequiredArgsConstructor
public class CmsPostController {
  private final CmsPostQueryService query;
  private final CmsPostAuthoringService authoring;
  private final CmsPostWorkflowService workflow;

  @GetMapping
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','ESCRITOR','ESCRITOR_CHEFE')")
  public PostPageResponse page(
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return query.page(state, search, page, size);
  }

  @GetMapping("/{postId}")
  @PreAuthorize("hasAnyRole('ADMINISTRADOR','ESCRITOR','ESCRITOR_CHEFE')")
  public PostResponse get(@PathVariable UUID postId) {
    return query.get(postId);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ESCRITOR','ESCRITOR_CHEFE')")
  public PostResponse create(@Valid @RequestBody PostRequest input, HttpServletRequest request) {
    return authoring.create(input, auditContext(request));
  }

  @PostMapping("/{postId}/submit")
  @PreAuthorize("hasAnyRole('ESCRITOR','ESCRITOR_CHEFE')")
  public PostResponse submit(
      @PathVariable UUID postId,
      @RequestBody PostSubmissionRequest input,
      HttpServletRequest request) {
    return workflow.submit(postId, input.version(), auditContext(request));
  }

  @PatchMapping("/{postId}")
  @PreAuthorize("hasAnyRole('ESCRITOR','ESCRITOR_CHEFE')")
  public PostResponse edit(
      @PathVariable UUID postId,
      @RequestHeader("If-Match") String etag,
      @Valid @RequestBody PostRequest input,
      HttpServletRequest request) {
    long version = Long.parseLong(etag.replace("\"", ""));
    return authoring.edit(postId, version, input, auditContext(request));
  }

  @PostMapping("/{postId}/review")
  @PreAuthorize("hasRole('ESCRITOR_CHEFE')")
  public PostResponse review(
      @PathVariable UUID postId, @RequestBody PostReviewRequest input, HttpServletRequest request) {
    return workflow.review(
        postId, input.version(), input.decision(), input.reason(), auditContext(request));
  }

  @PostMapping("/{postId}/unpublish")
  @PreAuthorize("hasRole('ESCRITOR_CHEFE')")
  public PostResponse unpublish(
      @PathVariable UUID postId,
      @Valid @RequestBody PostUnpublishRequest input,
      HttpServletRequest request) {
    return workflow.unpublish(postId, input.version(), input.reason(), auditContext(request));
  }

  private RequestAuditContext auditContext(HttpServletRequest request) {
    Object requestId = request.getAttribute(RequestIdFilter.ATTRIBUTE);
    return new RequestAuditContext(
        requestId == null ? null : requestId.toString(),
        request.getHeader("Origin"),
        request.getRequestURI());
  }
}
