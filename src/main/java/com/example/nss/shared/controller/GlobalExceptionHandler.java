package com.example.nss.shared.controller;

import com.example.nss.shared.dto.response.ErrorResponse;
import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.shared.exception.MailDeliveryException;
import com.example.nss.shared.exception.MetadataCatalogUnavailableException;
import com.example.nss.shared.exception.ServiceFailure;
import com.example.nss.shared.audit.RequestAuditContext;
import com.example.nss.shared.security.filter.RequestIdFilter;
import com.example.nss.shared.security.AuthorizationDeniedRecorder;
import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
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
  private final ObjectProvider<AuthorizationDeniedRecorder> auditWriters;

  public GlobalExceptionHandler(ObjectProvider<AuthorizationDeniedRecorder> auditWriters) {
    this.auditWriters = auditWriters;
  }

  @ExceptionHandler(IdempotencyConflictException.class)
  public ResponseEntity<ErrorResponse> handleIdempotencyConflict(HttpServletRequest request) {
    return error(
        HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "Idempotency-Key já utilizado", request);
  }

  @ExceptionHandler(MetadataCatalogUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleMetadataUnavailable(
      MetadataCatalogUnavailableException exception, HttpServletRequest request) {
    return error(
        HttpStatus.SERVICE_UNAVAILABLE, "METADATA_UNAVAILABLE", exception.getMessage(), request);
  }

  @ExceptionHandler(ServiceFailure.class)
  public ResponseEntity<ErrorResponse> handleServiceFailure(
      ServiceFailure exception, HttpServletRequest request) {
    HttpStatus status =
        switch (exception.kind()) {
          case INPUT_REJECTED -> HttpStatus.BAD_REQUEST;
          case MISSING_RESOURCE -> HttpStatus.NOT_FOUND;
          case STATE_CONFLICT -> HttpStatus.CONFLICT;
          case PAYLOAD_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
          case CONTENT_INVALID -> HttpStatus.UNPROCESSABLE_ENTITY;
          case STORAGE_FAILURE -> HttpStatus.INTERNAL_SERVER_ERROR;
          case DEPENDENCY_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    String code =
        status == HttpStatus.NOT_FOUND
            ? "NOT_FOUND"
            : status == HttpStatus.BAD_REQUEST ? "INVALID_REQUEST" : "HTTP_ERROR";
    return error(status, code, exception.getMessage(), request);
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
      AuthorizationDeniedRecorder auditWriter = auditWriters.getIfAvailable();
      if (auditWriter != null) {
        auditWriter.recordAuthorizationDenied(
            authentication != null
                    && authentication.getPrincipal() instanceof AuthenticatedPrincipal principal
                ? principal.accountId()
                : null,
            request.getRequestURI(),
            requestAuditContext(request));
      }
    } catch (RuntimeException ignored) {
      // A falha do registro não pode alterar o 403 já determinado pela autorização.
    }
  }

  private RequestAuditContext requestAuditContext(HttpServletRequest request) {
    Object requestId = request.getAttribute(RequestIdFilter.ATTRIBUTE);
    return new RequestAuditContext(
        requestId == null ? null : requestId.toString(),
        request.getHeader("Origin"),
        request.getRequestURI());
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

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ErrorResponse> handleConflict(HttpServletRequest request) {
    return error(HttpStatus.CONFLICT, "CONFLICT", "Recurso já existente", request);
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
    return ErrorResponseFactory.response(status, code, message, request);
  }
}
