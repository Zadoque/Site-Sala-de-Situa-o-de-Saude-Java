package com.example.nss.shared.exception;

public class ServiceFailure extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public enum Kind {
    INPUT_REJECTED,
    MISSING_RESOURCE,
    STATE_CONFLICT,
    PAYLOAD_TOO_LARGE,
    CONTENT_INVALID,
    STORAGE_FAILURE,
    DEPENDENCY_UNAVAILABLE
  }

  private final Kind failureKind;

  public ServiceFailure(Kind kind, String message) {
    super(message);
    this.failureKind = kind;
  }

  public ServiceFailure(Kind kind, String message, Throwable cause) {
    super(message, cause);
    this.failureKind = kind;
  }

  public Kind kind() {
    return failureKind;
  }
}
