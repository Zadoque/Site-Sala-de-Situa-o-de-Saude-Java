package com.example.nss.cms.exception;

public class CmsVersionConflictException extends RuntimeException {
  public CmsVersionConflictException() { super("versão editorial conflitante"); }
}
