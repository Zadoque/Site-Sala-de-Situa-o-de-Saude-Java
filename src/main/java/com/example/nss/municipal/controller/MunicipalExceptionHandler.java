package com.example.nss.municipal.controller;

import com.example.nss.municipal.dto.response.DuplicateUploadErrorResponse;
import com.example.nss.municipal.exception.DuplicateUploadException;
import com.example.nss.shared.security.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.example.nss.municipal")
public class MunicipalExceptionHandler {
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
}
