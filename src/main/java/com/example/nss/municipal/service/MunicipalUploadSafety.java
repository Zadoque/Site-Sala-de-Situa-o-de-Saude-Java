package com.example.nss.municipal.service;

import com.example.nss.municipal.dto.request.UploadContent;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.poifs.filesystem.DirectoryNode;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.CellType;

final class MunicipalUploadSafety {
  private static final int MAX_ZIP_ENTRIES = 1_000;
  private static final long MAX_XLSX_UNCOMPRESSED_BYTES = 500L * 1024 * 1024;
  private static final long MAX_XLSX_COMPRESSION_RATIO = 10;

  private MunicipalUploadSafety() {}

  static String quarantineReason(UploadContent file) {
    String name = file.filename() == null ? "" : file.filename().toLowerCase(Locale.ROOT);
    try {
      if (!isAllowedExtension(name)) return "extensão de arquivo não permitida";
      if (!isCompatibleMime(name, file.contentType())) return "MIME declarado incompatível";
      if (name.endsWith(".xls")) return xlsReason(file);
      if (name.endsWith(".xlsx")) return xlsxReason(file);
      if (name.endsWith(".csv"))
        return hasCsvFormula(file) ? "fórmula de planilha detectada" : null;
      return "extensão de arquivo não permitida";
    } catch (Exception exception) {
      return "não foi possível inspecionar o conteúdo";
    }
  }

  private static boolean isAllowedExtension(String name) {
    return name.endsWith(".csv") || name.endsWith(".xls") || name.endsWith(".xlsx");
  }

  private static boolean isCompatibleMime(String name, String contentType) {
    if (contentType == null || contentType.isBlank()) return false;
    String mime = contentType.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
    if (name.endsWith(".csv")) {
      return mime.equals("text/csv")
          || mime.equals("text/plain")
          || mime.equals("application/csv")
          || mime.equals("application/vnd.ms-excel")
          || mime.equals("application/octet-stream");
    }
    if (name.endsWith(".xls")) {
      return mime.equals("application/vnd.ms-excel") || mime.equals("application/octet-stream");
    }
    return mime.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        || mime.equals("application/octet-stream");
  }

  private static String xlsReason(UploadContent file) throws Exception {
    try (var poifs = new POIFSFileSystem(file.openStream())) {
      if (hasVbaStream(poifs.getRoot())) return "macro ou conteúdo incorporado não permitido";
    }
    try (var workbook = new HSSFWorkbook(file.openStream())) {
      if (!workbook.getAllEmbeddedObjects().isEmpty())
        return "macro ou conteúdo incorporado não permitido";
      if (workbook.getInternalWorkbook().getHyperlinks().stream()
          .anyMatch(
              link ->
                  link.getAddress() != null
                      && !link.getAddress().isBlank()
                      && !link.isDocumentLink())) {
        return "link externo não permitido";
      }
      for (var sheet : workbook)
        for (var row : sheet)
          for (var cell : row)
            if (cell.getCellType() == CellType.FORMULA) {
              if (cell.getCellFormula().contains("[") && cell.getCellFormula().contains("]"))
                return "link externo não permitido";
              return "fórmula de planilha detectada";
            }
    }
    return null;
  }

  private static boolean hasVbaStream(DirectoryNode directory) {
    for (var entry : directory) {
      String name = entry.getName().toUpperCase(Locale.ROOT);
      if (name.equals("VBA")
          || name.startsWith("_VBA_")
          || name.equals("PROJECT")
          || name.equals("PROJECTWM")) return true;
      if (entry instanceof DirectoryNode child && hasVbaStream(child)) return true;
    }
    return false;
  }

  private static String xlsxReason(UploadContent file) throws Exception {
    byte[] signature;
    try (InputStream input = file.openStream()) {
      signature = input.readNBytes(4);
    }
    if (signature.length < 4 || signature[0] != 'P' || signature[1] != 'K')
      return "assinatura XLSX inválida";
    try (ZipInputStream zip = new ZipInputStream(file.openStream())) {
      ZipEntry entry;
      byte[] buffer = new byte[8192];
      int entries = 0;
      long expanded = 0;
      boolean contentTypes = false;
      boolean workbook = false;
      boolean worksheetFound = false;
      while (true) {
        entry = zip.getNextEntry();
        if (entry == null) break;
        entries++;
        if (entries > MAX_ZIP_ENTRIES)
          throw new IllegalArgumentException("planilha compactada excede o limite de entradas");
        String entryName = entry.getName();
        if (!isSafeZipEntryName(entryName)) return "estrutura XLSX inválida";
        contentTypes |= "[Content_Types].xml".equals(entryName);
        workbook |= "xl/workbook.xml".equals(entryName);
        worksheetFound |= entryName.startsWith("xl/worksheets/") && entryName.endsWith(".xml");
        if (entryName.equals("xl/vbaProject.bin") || entryName.startsWith("xl/embeddings/"))
          return "macro ou conteúdo incorporado não permitido";
        if (entryName.startsWith("xl/externalLinks/")) return "link externo não permitido";
        boolean worksheet = entryName.startsWith("xl/worksheets/") && entryName.endsWith(".xml");
        boolean relationships = entryName.endsWith(".rels");
        ByteArrayOutputStream xml =
            (worksheet || relationships) ? new ByteArrayOutputStream() : null;
        while (true) {
          int read = zip.read(buffer);
          if (read == -1) break;
          expanded += read;
          if (expanded > MAX_XLSX_UNCOMPRESSED_BYTES
              || expanded > Math.max(1L, file.size()) * MAX_XLSX_COMPRESSION_RATIO)
            throw new IllegalArgumentException("planilha compactada excede o limite de expansão");
          if (xml != null) xml.write(buffer, 0, read);
        }
        if (worksheet && containsFormula(xml.toByteArray())) return "fórmula de planilha detectada";
        if (relationships && containsExternalRelationship(xml.toByteArray()))
          return "link externo não permitido";
      }
      if (!contentTypes || !workbook || !worksheetFound) return "estrutura XLSX inválida";
    }
    return null;
  }

  private static boolean containsFormula(byte[] xml) throws Exception {
    var document = parseXml(xml);
    return document.getElementsByTagNameNS("*", "f").getLength() > 0
        || document.getElementsByTagName("f").getLength() > 0;
  }

  private static boolean isSafeZipEntryName(String name) {
    if (name == null || name.isBlank() || name.startsWith("/") || name.indexOf('\\') >= 0)
      return false;
    for (String segment : name.split("/", -1))
      if (segment.equals(".") || segment.equals("..")) return false;
    return true;
  }

  private static boolean containsExternalRelationship(byte[] xml) throws Exception {
    var document = parseXml(xml);
    var elements = document.getElementsByTagNameNS("*", "Relationship");
    for (int index = 0; index < elements.getLength(); index++) {
      var element = (org.w3c.dom.Element) elements.item(index);
      if ("External".equalsIgnoreCase(element.getAttribute("TargetMode"))) return true;
    }
    elements = document.getElementsByTagName("Relationship");
    for (int index = 0; index < elements.getLength(); index++) {
      var element = (org.w3c.dom.Element) elements.item(index);
      if ("External".equalsIgnoreCase(element.getAttribute("TargetMode"))) return true;
    }
    return false;
  }

  private static org.w3c.dom.Document parseXml(byte[] xml) throws Exception {
    var factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    factory.setXIncludeAware(false);
    factory.setExpandEntityReferences(false);
    return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
  }

  private static boolean hasCsvFormula(UploadContent file) throws Exception {
    var decoder =
        StandardCharsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
    try (InputStream input = file.openStream();
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, decoder))) {
      while (true) {
        String line = reader.readLine();
        if (line == null) break;
        if (line.indexOf('\u0000') >= 0) throw new IllegalArgumentException("CSV binário");
        int cellStart = 0;
        boolean quoted = false;
        int index = 0;
        while (index < line.length()) {
          char current = line.charAt(index);
          if (quoted) {
            if (current == '"') {
              if (index + 1 < line.length() && line.charAt(index + 1) == '"') {
                index += 2;
                continue;
              }
              quoted = false;
            }
          } else if (current == '"' && isCsvFieldPrefix(line, cellStart, index)) {
            quoted = true;
          } else if (current == ',' || current == ';') {
            if (hasFormulaPrefix(line, cellStart, index)) return true;
            cellStart = index + 1;
          }
          index++;
        }
        if (hasFormulaPrefix(line, cellStart, line.length())) return true;
      }
    }
    return false;
  }

  private static boolean isCsvFieldPrefix(String line, int start, int end) {
    for (int index = start; index < end; index++) {
      char current = line.charAt(index);
      if (current != '\uFEFF' && !Character.isWhitespace(current)) return false;
    }
    return true;
  }

  private static boolean hasFormulaPrefix(String line, int start, int end) {
    int index = start;
    while (index < end
        && (line.charAt(index) == '\uFEFF' || Character.isWhitespace(line.charAt(index)))) index++;
    if (index < end && line.charAt(index) == '"') index++;
    while (index < end
        && (line.charAt(index) == '\uFEFF' || Character.isWhitespace(line.charAt(index)))) index++;
    if (index >= end) return false;
    char first = line.charAt(index);
    return first == '='
        || first == '+'
        || first == '@'
        || (first == '-'
            && index + 1 < end
            && (Character.isLetter(line.charAt(index + 1)) || line.charAt(index + 1) == '_'));
  }
}
