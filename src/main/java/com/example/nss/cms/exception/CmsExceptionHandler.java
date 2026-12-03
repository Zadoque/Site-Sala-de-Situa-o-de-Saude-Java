package com.example.nss.cms.exception;

import com.example.nss.shared.dto.response.ErrorResponse;
import com.example.nss.shared.exception.ErrorResponseFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.example.nss.cms")
public class CmsExceptionHandler {
  @ExceptionHandler(CmsPostNotFoundException.class)
  public ResponseEntity<ErrorResponse> postNotFound(HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.NOT_FOUND, "NOT_FOUND", "Recurso não encontrado", request);
  }

  @ExceptionHandler(CmsVersionConflictException.class)
  public ResponseEntity<ErrorResponse> versionConflict(HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A notícia foi alterada; recarregue e tente novamente",
        request);
  }
}
