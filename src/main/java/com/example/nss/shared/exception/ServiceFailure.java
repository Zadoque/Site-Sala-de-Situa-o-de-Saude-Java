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

  private final Kind kind;

  public ServiceFailure(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public ServiceFailure(Kind kind, String message, Throwable cause) {
    super(message, cause);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
