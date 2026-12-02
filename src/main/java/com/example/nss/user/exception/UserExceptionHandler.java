package com.example.nss.user.exception;

import com.example.nss.shared.exception.ErrorResponseFactory;
import com.example.nss.shared.dto.response.ErrorResponse;
import com.example.nss.shared.exception.AuthStoreUnavailableException;
import com.example.nss.shared.exception.RateLimitExceededException;
import com.example.nss.user.exception.AccessRequestTrackingNotFoundException;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.exception.ActiveSessionException;
import com.example.nss.user.exception.LastChiefProtectedException;
import com.example.nss.user.exception.StepUpRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.example.nss.user")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UserExceptionHandler {
  @ExceptionHandler(AccessRequestTrackingNotFoundException.class)
  public ResponseEntity<ErrorResponse> trackingNotFound(HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.NOT_FOUND, "ACCESS_REQUEST_NOT_FOUND", "Solicitação não encontrada", request);
  }

  @ExceptionHandler(ActiveSessionException.class)
  public ResponseEntity<ErrorResponse> activeSession(
      ActiveSessionException exception, HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.CONFLICT, "ACTIVE_SESSION", exception.getMessage(), request);
  }

  @ExceptionHandler(AccessVerificationExpiredException.class)
  public ResponseEntity<ErrorResponse> verificationExpired(
      AccessVerificationExpiredException exception, HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.GONE, "TOKEN_EXPIRED", exception.getMessage(), request);
  }

  @ExceptionHandler(AuthStoreUnavailableException.class)
  public ResponseEntity<ErrorResponse> authUnavailable(HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.SERVICE_UNAVAILABLE,
        "AUTH_UNAVAILABLE",
        "Autenticação temporariamente indisponível",
        request);
  }

  @ExceptionHandler(RateLimitExceededException.class)
  public ResponseEntity<ErrorResponse> rateLimited(
      RateLimitExceededException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .body(
            ErrorResponseFactory.body(
                HttpStatus.TOO_MANY_REQUESTS,
                "RATE_LIMITED",
                "Muitas tentativas. Aguarde antes de tentar novamente.",
                request));
  }

  @ExceptionHandler(LastChiefProtectedException.class)
  public ResponseEntity<ErrorResponse> lastChiefProtected(HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.CONFLICT,
        "LAST_CHIEF_PROTECTED",
        "A última conta Chefe Geral ativa não pode ser removida",
        request);
  }

  @ExceptionHandler(StepUpRequiredException.class)
  public ResponseEntity<ErrorResponse> stepUpRequired(
      StepUpRequiredException exception, HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.FORBIDDEN, "STEP_UP_REQUIRED", exception.getMessage(), request);
  }
}
