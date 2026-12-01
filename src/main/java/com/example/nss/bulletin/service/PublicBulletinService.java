package com.example.nss.bulletin.service;

import com.example.nss.bulletin.api.PublicBulletinQuery;
import com.example.nss.bulletin.dto.mapper.PublicBulletinMapper;
import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.repository.PublicBulletinRepository;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PublicBulletinService implements PublicBulletinQuery {
  private final PublicBulletinRepository repository;
  private final PublicBulletinMapper mapper;

  @Override
  public PublicBulletinPageResponse page(int page, int size) {
    if (page < 0 || size < 1 || size > 20)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page/size inválidos");
    long total = repository.count();
    int pages = (int) Math.ceil(total / (double) size);
    return new PublicBulletinPageResponse(
        repository.page(size, page * size).stream().map(mapper::toResponse).toList(),
        page,
        size,
        total,
        pages,
        page + 1 < pages);
  }

  public PublicBulletinResponse byId(UUID id) {
    try {
      return mapper.toResponse(repository.byId(id));
    } catch (EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "boletim não encontrado", e);
    }
  }

  public String html(UUID id) {
    try {
      var data = repository.html(id);
      return "<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"index,follow\"><title>Boletim "
          + escape(data.disease())
          + " — "
          + escape(data.competence())
          + "</title></head><body><main><h1>Boletim epidemiológico</h1>"
          + "<dl><dt>Doença</dt><dd>"
          + escape(data.disease())
          + "</dd><dt>Competência</dt><dd>"
          + escape(data.competence())
          + "</dd><dt>Território</dt><dd>"
          + escape(data.territory())
          + "</dd><dt>Fonte</dt><dd>"
          + escape(data.sourceDataset())
          + "</dd><dt>Fingerprint</dt><dd>"
          + escape(data.fingerprint())
          + "</dd></dl><p>Notificações não equivalem a casos confirmados.</p><pre>"
          + escape(data.snapshot())
          + "</pre></main></body></html>";
    } catch (EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "boletim não encontrado", e);
    }
  }

  public byte[] pdf(UUID id) {
    try {
      var data = repository.html(id);
      String content =
          "Boletim epidemiologico\nDoenca: "
              + data.disease()
              + "\nCompetencia: "
              + data.competence()
              + "\nTerritorio: "
              + data.territory()
              + "\nFonte: "
              + data.sourceDataset()
              + "\nFingerprint: "
              + data.fingerprint()
              + "\nNotificacoes nao equivalem a casos confirmados.\n\n"
              + data.snapshot();
      String[] lines = wrap(toAscii(content), 96);
      try (var document = new PDDocument();
          var output = new ByteArrayOutputStream()) {
        PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        int index = 0;
        while (index < lines.length || index == 0) {
          PDPage page = new PDPage();
          document.addPage(page);
          try (var stream = new PDPageContentStream(document, page)) {
            stream.beginText();
            stream.setFont(font, 10);
            stream.newLineAtOffset(42, 750);
            for (int line = 0; line < 65 && index < lines.length; line++, index++) {
              stream.showText(lines[index]);
              stream.newLineAtOffset(0, -11);
            }
            stream.endText();
          }
        }
        document.save(output);
        return output.toByteArray();
      }
    } catch (EmptyResultDataAccessException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "boletim não encontrado", e);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("não foi possível gerar PDF", e);
    }
  }

  private String[] wrap(String value, int width) {
    StringBuilder result = new StringBuilder();
    for (String line : value.split("\\R", -1)) {
      for (int i = 0; i < line.length(); i += width)
        result.append(line, i, Math.min(i + width, line.length())).append('\n');
    }
    return result.toString().split("\\n", -1);
  }

  private String toAscii(String value) {
    return java.text.Normalizer.normalize(value == null ? "" : value, java.text.Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .replaceAll("[^\\x20-\\x7E\\n]", "?");
  }

  private String escape(String value) {
    return value == null
        ? ""
        : value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
  }
}
