package com.example.nss.cms.controller;

import com.example.nss.cms.dto.request.PostRequest;
import com.example.nss.cms.dto.request.PostReviewRequest;
import com.example.nss.cms.dto.request.PostSubmissionRequest;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.service.CmsPostService;
import com.example.nss.shared.audit.RequestAuditContext;
import com.example.nss.shared.security.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/posts")
@RequiredArgsConstructor
public class CmsPostController {
  private final CmsPostService service;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ADMIN','ESCRITOR','ESCRITOR_CHEFE')")
  public PostResponse create(
      @Valid @RequestBody PostRequest input, Authentication auth, HttpServletRequest request) {
    return service.create(input, auth.getName(), auditContext(request));
  }

  @PostMapping("/{postId}/submit")
  @PreAuthorize("hasAnyRole('ADMIN','ESCRITOR','ESCRITOR_CHEFE')")
  public PostResponse submit(
      @PathVariable UUID postId,
      @RequestBody PostSubmissionRequest input,
      Authentication auth,
      HttpServletRequest request) {
    return service.submit(postId, input.version(), auth.getName(), auditContext(request));
  }

  @PatchMapping("/{postId}")
  @PreAuthorize("hasAnyRole('ESCRITOR','ESCRITOR_CHEFE')")
  public PostResponse edit(
      @PathVariable UUID postId,
      @RequestHeader("If-Match") String etag,
      @Valid @RequestBody PostRequest input,
      Authentication auth,
      HttpServletRequest request) {
    long version = Long.parseLong(etag.replace("\"", ""));
    boolean chief =
        auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ESCRITOR_CHEFE"));
    return service.edit(postId, version, input, auth.getName(), chief, auditContext(request));
  }

  @PostMapping("/{postId}/review")
  @PreAuthorize("hasAnyRole('ADMIN','ESCRITOR_CHEFE')")
  public PostResponse review(
      @PathVariable UUID postId,
      @RequestBody PostReviewRequest input,
      Authentication auth,
      HttpServletRequest request) {
    return service.review(
        postId,
        input.version(),
        input.decision(),
        input.reason(),
        auth.getName(),
        auditContext(request));
  }

  @PostMapping("/{postId}/unpublish")
  @PreAuthorize("hasAnyRole('ADMIN','ESCRITOR_CHEFE')")
  public PostResponse unpublish(
      @PathVariable UUID postId,
      @RequestBody PostSubmissionRequest input,
      Authentication auth,
      HttpServletRequest request) {
    return service.unpublish(
        postId,
        input.version(),
        "despublicação solicitada",
        auth.getName(),
        auditContext(request));
  }

  private RequestAuditContext auditContext(HttpServletRequest request) {
    Object requestId = request.getAttribute(RequestIdFilter.ATTRIBUTE);
    return new RequestAuditContext(
        requestId == null ? null : requestId.toString(), request.getHeader("Origin"), request.getRequestURI());
  }
}
