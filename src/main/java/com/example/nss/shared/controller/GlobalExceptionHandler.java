package com.example.nss.shared.controller;

import com.example.nss.analytics.exception.InvalidFilterException;
import com.example.nss.analytics.exception.MetadataCatalogUnavailableException;
import com.example.nss.audit.service.AuditWriteService;
import com.example.nss.cms.exception.CmsVersionConflictException;
import com.example.nss.municipal.dto.response.DuplicateUploadErrorResponse;
import com.example.nss.municipal.exception.DuplicateUploadException;
import com.example.nss.shared.dto.response.ErrorResponse;
import com.example.nss.shared.exception.MailDeliveryException;
import com.example.nss.shared.security.RequestIdFilter;
import com.example.nss.user.exception.AccessRequestTrackingNotFoundException;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.exception.ActiveSessionException;
import com.example.nss.user.exception.AuthStoreUnavailableException;
import com.example.nss.user.exception.IdempotencyConflictException;
import com.example.nss.user.exception.LastChiefProtectedException;
import com.example.nss.user.exception.RateLimitExceededException;
import com.example.nss.user.exception.StepUpRequiredException;
import com.example.nss.veterinary.exception.ClinicVersionConflictException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
  private final ObjectProvider<AuditWriteService> auditWriters;

  public GlobalExceptionHandler(ObjectProvider<AuditWriteService> auditWriters) {
    this.auditWriters = auditWriters;
  }

  @ExceptionHandler(ClinicVersionConflictException.class)
  public ResponseEntity<ErrorResponse> clinicConflict(HttpServletRequest request) {
    return error(
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A clínica foi alterada; recarregue e tente novamente",
        request);
  }

  @ExceptionHandler(CmsVersionConflictException.class)
  public ResponseEntity<ErrorResponse> cmsConflict(HttpServletRequest request) {
    return error(
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A notícia foi alterada; recarregue e tente novamente",
        request);
  }

  @ExceptionHandler(AccessRequestTrackingNotFoundException.class)
  public ResponseEntity<ErrorResponse> trackingNotFound(HttpServletRequest request) {
    return error(
        HttpStatus.NOT_FOUND, "ACCESS_REQUEST_NOT_FOUND", "Solicitação não encontrada", request);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ErrorResponse> handleValidation(
      MethodArgumentNotValidException exception, HttpServletRequest request) {
    return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Dados de entrada inválidos", request);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpServletRequest request) {
    return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Corpo JSON inválido", request);
  }

  @ExceptionHandler(BadCredentialsException.class)
  public ResponseEntity<ErrorResponse> handleBadCredentials(HttpServletRequest request) {
    return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Credenciais inválidas", request);
  }

  @ExceptionHandler(ActiveSessionException.class)
  public ResponseEntity<ErrorResponse> handleActiveSession(
      ActiveSessionException exception, HttpServletRequest request) {
    return error(HttpStatus.CONFLICT, "ACTIVE_SESSION", exception.getMessage(), request);
  }

  @ExceptionHandler(AccessVerificationExpiredException.class)
  public ResponseEntity<ErrorResponse> handleAccessVerificationExpired(
      AccessVerificationExpiredException exception, HttpServletRequest request) {
    return error(HttpStatus.GONE, "TOKEN_EXPIRED", exception.getMessage(), request);
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<ErrorResponse> handleAuthentication(HttpServletRequest request) {
    return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Credenciais inválidas", request);
  }

  @ExceptionHandler(AuthorizationDeniedException.class)
  public ResponseEntity<ErrorResponse> handleAuthorizationDenied(HttpServletRequest request) {
    recordAuthorizationDenied(request);
    return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "Acesso não autorizado", request);
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ErrorResponse> handleServiceAccessDenied(HttpServletRequest request) {
    recordAuthorizationDenied(request);
    return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "Acesso não autorizado", request);
  }

  private void recordAuthorizationDenied(HttpServletRequest request) {
    try {
      Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
      AuditWriteService auditWriter = auditWriters.getIfAvailable();
      if (auditWriter != null) {
        auditWriter.recordAuthorizationDenied(
            authentication == null ? null : authentication.getName(), request.getRequestURI());
      }
    } catch (RuntimeException ignored) {
      // A falha do registro não pode alterar o 403 já determinado pela autorização.
    }
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ErrorResponse> handleResponseStatus(
      ResponseStatusException exception, HttpServletRequest request) {
    HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
    if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
    String code =
        status == HttpStatus.NOT_FOUND
            ? "NOT_FOUND"
            : status == HttpStatus.BAD_REQUEST ? "INVALID_REQUEST" : "HTTP_ERROR";
    String message =
        status == HttpStatus.NOT_FOUND
            ? "Recurso não encontrado"
            : exception.getReason() == null ? status.getReasonPhrase() : exception.getReason();
    return error(status, code, message, request);
  }

  @ExceptionHandler(AuthenticationServiceException.class)
  public ResponseEntity<ErrorResponse> handleAuthenticationService(HttpServletRequest request) {
    return error(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "AUTHENTICATION_ERROR",
        "Não foi possível realizar o login",
        request);
  }

  @ExceptionHandler(RateLimitExceededException.class)
  public ResponseEntity<ErrorResponse> handleRateLimit(
      RateLimitExceededException exception, HttpServletRequest request) {
    ErrorResponse body =
        error(
                HttpStatus.TOO_MANY_REQUESTS,
                "RATE_LIMITED",
                "Muitas tentativas. Aguarde antes de tentar novamente.",
                request)
            .getBody();
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .body(body);
  }

  @ExceptionHandler(AuthStoreUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleAuthUnavailable(HttpServletRequest request) {
    return error(
        HttpStatus.SERVICE_UNAVAILABLE,
        "AUTH_UNAVAILABLE",
        "Autenticação temporariamente indisponível",
        request);
  }

  @ExceptionHandler(MetadataCatalogUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleMetadataUnavailable(
      MetadataCatalogUnavailableException exception, HttpServletRequest request) {
    return error(
        HttpStatus.SERVICE_UNAVAILABLE, "METADATA_UNAVAILABLE", exception.getMessage(), request);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ErrorResponse> handleConflict(HttpServletRequest request) {
    return error(HttpStatus.CONFLICT, "CONFLICT", "Recurso já existente", request);
  }

  @ExceptionHandler(IdempotencyConflictException.class)
  public ResponseEntity<ErrorResponse> handleIdempotencyConflict(HttpServletRequest request) {
    return error(
        HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "Idempotency-Key já utilizado", request);
  }

  @ExceptionHandler(LastChiefProtectedException.class)
  public ResponseEntity<ErrorResponse> handleLastChief(HttpServletRequest request) {
    return error(
        HttpStatus.CONFLICT,
        "LAST_CHIEF_PROTECTED",
        "A última conta Chefe Geral ativa não pode ser removida",
        request);
  }

  @ExceptionHandler(StepUpRequiredException.class)
  public ResponseEntity<ErrorResponse> handleStepUp(
      StepUpRequiredException exception, HttpServletRequest request) {
    return error(HttpStatus.FORBIDDEN, "STEP_UP_REQUIRED", exception.getMessage(), request);
  }

  @ExceptionHandler(DuplicateUploadException.class)
  public ResponseEntity<DuplicateUploadErrorResponse> handleDuplicateUpload(
      DuplicateUploadException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            new DuplicateUploadErrorResponse(
                Instant.now(),
                HttpStatus.CONFLICT.value(),
                "DUPLICATE_UPLOAD",
                exception.getMessage(),
                exception.existingUploadId(),
                request.getRequestURI(),
                request.getAttribute(RequestIdFilter.ATTRIBUTE) instanceof String id
                    ? id
                    : UUID.randomUUID().toString()));
  }

  @ExceptionHandler(InvalidFilterException.class)
  public ResponseEntity<ErrorResponse> handleFilter(
      InvalidFilterException e, HttpServletRequest r) {
    return error(HttpStatus.BAD_REQUEST, "INVALID_FILTER", e.getMessage(), r);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ErrorResponse> handleArgument(
      IllegalArgumentException e, HttpServletRequest r) {
    return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", e.getMessage(), r);
  }

  @ExceptionHandler(MailDeliveryException.class)
  public ResponseEntity<ErrorResponse> handleMailDelivery(
      MailDeliveryException exception, HttpServletRequest request) {
    return error(HttpStatus.BAD_GATEWAY, "EMAIL_DELIVERY_FAILED", exception.getMessage(), request);
  }

  @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
  public ResponseEntity<ErrorResponse> handleNotFound(Exception e, HttpServletRequest r) {
    return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Recurso não encontrado", r);
  }

  @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
  public ResponseEntity<ErrorResponse> handleConcurrentUpdate(Exception e, HttpServletRequest r) {
    return error(
        HttpStatus.CONFLICT, "CONCURRENT_UPDATE", "A conta foi alterada. Tente novamente.", r);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleOther(Exception e, HttpServletRequest r) {
    if (log.isErrorEnabled())
      log.error(
          "Unhandled request failure requestId={} path={}",
          r.getAttribute(RequestIdFilter.ATTRIBUTE),
          r.getRequestURI(),
          e);
    return error(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "INTERNAL_ERROR",
        "Erro interno ao processar a solicitação",
        r);
  }

  private ResponseEntity<ErrorResponse> error(
      HttpStatus status, String code, String message, HttpServletRequest request) {
    return ResponseEntity.status(status)
        .body(
            new ErrorResponse(
                Instant.now(),
                status.value(),
                code,
                message,
                request.getRequestURI(),
                request.getAttribute(RequestIdFilter.ATTRIBUTE) instanceof String id
                    ? id
                    : UUID.randomUUID().toString()));
  }
}
