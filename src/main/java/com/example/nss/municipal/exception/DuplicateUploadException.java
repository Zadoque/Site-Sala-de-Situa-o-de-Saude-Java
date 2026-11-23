package com.example.nss.municipal.exception;

import java.util.UUID;

public class DuplicateUploadException extends RuntimeException {
  private final UUID existingUploadId;

  public DuplicateUploadException(UUID existingUploadId) {
    super("Arquivo idêntico já recebido para esta competência");
    this.existingUploadId = existingUploadId;
  }

  public UUID existingUploadId() { return existingUploadId; }
}
