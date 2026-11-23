package com.example.nss.user.exception;

public class IdempotencyConflictException extends RuntimeException {
  public IdempotencyConflictException() {
    super("Idempotency-Key já utilizado");
  }
}
