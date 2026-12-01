package com.example.nss.shared.exception;

public class IdempotencyConflictException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public IdempotencyConflictException() {
    super("Idempotency-Key já utilizado");
  }

}
