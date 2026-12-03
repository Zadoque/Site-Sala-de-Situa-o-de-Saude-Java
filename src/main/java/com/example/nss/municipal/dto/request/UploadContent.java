package com.example.nss.municipal.dto.request;

import java.io.IOException;
import java.io.InputStream;

public record UploadContent(
    String filename, String contentType, long size, InputSource inputSource) {
  @FunctionalInterface
  public interface InputSource {
    InputStream open() throws IOException;
  }

  public InputStream openStream() throws IOException {
    return inputSource.open();
  }
}
