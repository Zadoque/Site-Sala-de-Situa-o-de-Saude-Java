package com.example.nss.municipal.exception;

import java.util.UUID;

public class DuplicateUploadException extends RuntimeException {
  private static final long serialVersionUID = 1L;
  private final UUID duplicateUploadId;

  public DuplicateUploadException(UUID existingUploadId) {
    super("Arquivo idêntico já recebido para esta competência");
    this.duplicateUploadId = existingUploadId;
  }

  public UUID existingUploadId() {
    return duplicateUploadId;
  }
}
