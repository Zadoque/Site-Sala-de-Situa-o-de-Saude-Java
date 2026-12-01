package com.example.nss.cms.exception;

public class CmsVersionConflictException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public CmsVersionConflictException() {
    super("versão editorial conflitante");
  }

}
