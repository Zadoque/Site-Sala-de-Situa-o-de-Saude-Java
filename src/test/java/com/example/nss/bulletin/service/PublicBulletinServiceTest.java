package com.example.nss.bulletin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.bulletin.dto.mapper.PublicBulletinMapper;
import com.example.nss.bulletin.repository.PublicBulletinRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class PublicBulletinServiceTest {
  private static final PublicBulletinMapper MAPPER = Mappers.getMapper(PublicBulletinMapper.class);

  @Test
  void htmlEscapesPublishedSnapshotContent() {
    var repository = mock(PublicBulletinRepository.class);
    var id = UUID.randomUUID();
    when(repository.html(id))
        .thenReturn(
            new PublicBulletinRepository.HtmlData(
                "ESPORO", "2026-01", "3301009", "GOLD", "abc", "{\"x\":\"<script>\"}"));

    String html = new PublicBulletinService(repository, MAPPER).html(id);

    assertTrue(html.contains("&lt;script&gt;"));
    assertTrue(!html.contains("<script>"));
  }

  @Test
  void pdfIsGeneratedOnlyFromPublishedSnapshotData() {
    var repository = mock(PublicBulletinRepository.class);
    var id = UUID.randomUUID();
    when(repository.html(id))
        .thenReturn(
            new PublicBulletinRepository.HtmlData(
                "ESPORO", "2026-01", "3301009", "GOLD", "abc", "{\"cases\":2}"));

    byte[] pdf = new PublicBulletinService(repository, MAPPER).pdf(id);

    assertEquals((byte) '%', pdf[0]);
    assertEquals((byte) 'P', pdf[1]);
    assertEquals((byte) 'D', pdf[2]);
    assertEquals((byte) 'F', pdf[3]);
  }
}
