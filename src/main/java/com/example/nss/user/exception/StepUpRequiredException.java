package com.example.nss.user.exception;

public class StepUpRequiredException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public StepUpRequiredException() {
    super("Reautenticação necessária para esta operação");
  }

}
