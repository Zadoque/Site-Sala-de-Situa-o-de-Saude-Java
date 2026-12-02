package com.example.nss.municipal.service;

import com.example.nss.municipal.dto.request.UploadContent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class MunicipalUploadSafetyTest {
  @Test
  void quarantinesCsvFormula() {
    var file =
        new MockMultipartFile(
            "file", "dados.csv", "text/csv", "municipio,=HYPERLINK(\"x\")".getBytes());
    assertEquals("fórmula de planilha detectada", quarantineReason(file));
  }

  @Test
  void quarantinesFormulaInQuotedAndSemicolonDelimitedCsvCells() {
    for (String content :
        List.of(
            "municipio,casos\n3301009,\"=HYPERLINK(\"\"x\"\")\"",
            "municipio;casos\n3301009;=1+1",
            "\uFEFFmunicipio,casos\n3301009,  \"=2+2\"")) {
      assertEquals(
          "fórmula de planilha detectada",
          quarantineReason(
              new MockMultipartFile(
                  "file", "dados.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8))));
    }
  }

  @Test
  void quarantinesXlsxFormula() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
      zip.write("<Types/>".getBytes());
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("xl/workbook.xml"));
      zip.write("<workbook/>".getBytes());
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      zip.write("<worksheet><c><f>HYPERLINK(1)</f></c></worksheet>".getBytes());
      zip.closeEntry();
    }
    var file =
        new MockMultipartFile(
            "file",
            "dados.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            output.toByteArray());
    assertEquals("fórmula de planilha detectada", quarantineReason(file));
  }

  @Test
  void quarantinesNamespacedXlsxFormula() throws Exception {
    byte[] content =
        xlsx(
            Map.of(
                "[Content_Types].xml", "<Types/>",
                "xl/workbook.xml", "<workbook/>",
                "xl/worksheets/sheet1.xml",
                    "<worksheet xmlns='urn:test'><c><f>SUM(A1)</f></c></worksheet>"));

    assertEquals(
        "fórmula de planilha detectada",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "namespaced.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                content)));
  }

  @Test
  void acceptsFormulaFreeCsvAndInspectsLegacyXls() throws Exception {
    assertNull(
        quarantineReason(
            new MockMultipartFile(
                "file", "dados.csv", "text/csv", "municipio,casos\n3301009,2".getBytes())));
    var output = new java.io.ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      workbook.createSheet().createRow(0).createCell(0).setCellValue("casos");
      workbook.write(output);
    }
    assertNull(
        quarantineReason(
            new MockMultipartFile(
                "file", "dados.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void quarantinesAllowedExtensionWithIncompatibleMime() {
    assertEquals(
        "MIME declarado incompatível",
        quarantineReason(
            new MockMultipartFile(
                "file", "dados.csv", "application/pdf", "municipio,casos\n3301009,2".getBytes())));
  }

  @Test
  void acceptsMimeParametersAndNormalizesCase() {
    assertNull(
        quarantineReason(
            new MockMultipartFile(
                "file",
                "dados.csv",
                "TEXT/CSV; charset=UTF-8",
                "municipio,casos\n3301009,2".getBytes())));
  }

  @Test
  void acceptsCompatibleMimeVariantsForEachSpreadsheetFormat() throws Exception {
    byte[] csv = "municipio,casos\n3301009,2".getBytes();
    for (String mime :
        List.of(
            "text/csv",
            "text/plain",
            "application/csv",
            "application/vnd.ms-excel",
            "application/octet-stream")) {
      assertNull(
          quarantineReason(
              new MockMultipartFile("file", "dados.csv", mime, csv)));
    }

    var xls = new ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      workbook.createSheet().createRow(0).createCell(0).setCellValue("casos");
      workbook.write(xls);
    }
    for (String mime : List.of("application/vnd.ms-excel", "application/octet-stream")) {
      assertNull(
          quarantineReason(
              new MockMultipartFile("file", "dados.xls", mime, xls.toByteArray())));
    }

    byte[] xlsx =
        xlsx(
            Map.of(
                "[Content_Types].xml", "<Types/>",
                "xl/workbook.xml", "<workbook/>",
                "xl/worksheets/sheet1.xml", "<worksheet/>"));
    for (String mime :
        List.of(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/octet-stream")) {
      assertNull(
          quarantineReason(
              new MockMultipartFile("file", "dados.xlsx", mime, xlsx)));
    }
  }

  @Test
  void quarantinesLegacyXlsExternalFormula() throws Exception {
    var output = new java.io.ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      var cell = workbook.createSheet().createRow(0).createCell(0);
      var hyperlink =
          workbook
              .getCreationHelper()
              .createHyperlink(org.apache.poi.common.usermodel.HyperlinkType.FILE);
      hyperlink.setAddress("external.xls");
      cell.setHyperlink(hyperlink);
      workbook.write(output);
    }
    assertEquals(
        "link externo não permitido",
        quarantineReason(
            new MockMultipartFile(
                "file", "dados.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void acceptsLegacyXlsDocumentLink() throws Exception {
    var output = new java.io.ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      var cell = workbook.createSheet("Dados").createRow(0).createCell(0);
      var hyperlink =
          workbook
              .getCreationHelper()
              .createHyperlink(org.apache.poi.common.usermodel.HyperlinkType.DOCUMENT);
      hyperlink.setAddress("Dados!A1");
      cell.setHyperlink(hyperlink);
      workbook.write(output);
    }
    assertNull(
        quarantineReason(
            new MockMultipartFile(
                "file", "dados.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void rejectsMacroEnabledWorkbookExtensionBeforeParsing() {
    var file =
        new MockMultipartFile(
            "file",
            "dados.xlsm",
            "application/vnd.ms-excel.sheet.macroEnabled.12",
            new byte[] {1, 2, 3});
    assertEquals("extensão de arquivo não permitida", quarantineReason(file));
  }

  @Test
  void quarantinesXlsxThatExpandsBeyondInspectionLimit() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("xl/sharedStrings.xml"));
      zip.write(new byte[2 * 1024 * 1024]);
      zip.closeEntry();
    }
    var file =
        new MockMultipartFile(
            "file",
            "dados.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            output.toByteArray());
    assertEquals(
        "não foi possível inspecionar o conteúdo", quarantineReason(file));
  }

  @Test
  void quarantinesXlsxMacroAndInvalidSignature() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("xl/vbaProject.bin"));
      zip.write(new byte[] {1, 2, 3});
      zip.closeEntry();
    }
    assertEquals(
        "macro ou conteúdo incorporado não permitido",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "dados.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                output.toByteArray())));
    assertEquals(
        "assinatura XLSX inválida",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "dados.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new byte[] {1, 2, 3})));
  }

  @Test
  void quarantinesExternalRelationshipRegardlessOfQuoteStyle() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
      zip.write("<Types/>".getBytes());
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("xl/workbook.xml"));
      zip.write("<workbook/>".getBytes());
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      zip.write("<worksheet/>".getBytes());
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("xl/worksheets/_rels/sheet1.xml.rels"));
      zip.write(
          "<Relationships><Relationship TargetMode='External' Target='https://example.invalid'/></Relationships>"
              .getBytes());
      zip.closeEntry();
    }
    assertEquals(
        "link externo não permitido",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "dados.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                output.toByteArray())));
  }

  @Test
  void quarantinesZipWithoutXlsxStructure() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("random.bin"));
      zip.write(new byte[] {1, 2, 3});
      zip.closeEntry();
    }
    assertEquals(
        "estrutura XLSX inválida",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "dados.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                output.toByteArray())));
  }

  @Test
  void rejectsTraversalLikeZipEntryNames() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("./xl/vbaProject.bin"));
      zip.write(new byte[] {1, 2, 3});
      zip.closeEntry();
    }
    assertEquals(
        "estrutura XLSX inválida",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "dados.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                output.toByteArray())));
  }

  @Test
  void rejectsBlankZipEntryName() throws Exception {
    byte[] content;
    try (var output = new ByteArrayOutputStream();
        var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry(""));
      zip.closeEntry();
      zip.finish();
      content = output.toByteArray();
    }

    assertEquals(
        "estrutura XLSX inválida",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "blank-entry.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                content)));
  }

  @Test
  void quarantinesInvalidNamesAndMissingOrBlankMimeTypes() {
    assertEquals(
        "extensão de arquivo não permitida",
        quarantineReason(
            new MockMultipartFile("file", null, "text/csv", "a,b".getBytes())));
    assertEquals(
        "extensão de arquivo não permitida",
        quarantineReason(
            new MockMultipartFile("file", "dados.xlsm", "text/csv", "a,b".getBytes())));
    for (String mime : new String[] {null, "  ", "application/pdf"}) {
      assertEquals(
          "MIME declarado incompatível",
          quarantineReason(
              new MockMultipartFile("file", "dados.csv", mime, "a,b".getBytes())));
    }
  }

  @Test
  void detectsCsvFormulaPrefixesAndRejectsMalformedOrBinaryCsv() {
    for (String formula : new String[] {"=SUM(A1)", "+1+1", "@SUM(A1)", "-cmd|x"}) {
      assertEquals(
          "fórmula de planilha detectada",
          quarantineReason(
              new MockMultipartFile(
                  "file", "data.csv", "text/csv", ("safe," + formula).getBytes())));
    }
    for (byte[] invalid : new byte[][] {{(byte) 0xc3, (byte) 0x28}, {65, 0, 66}}) {
      assertEquals(
          "não foi possível inspecionar o conteúdo",
          quarantineReason(
              new MockMultipartFile("file", "data.csv", "text/csv", invalid)));
    }
  }

  @Test
  void acceptsValidXlsxWithInternalRelationships() throws Exception {
    byte[] content =
        xlsx(
            Map.of(
                "[Content_Types].xml", "<Types/>",
                "xl/workbook.xml", "<workbook/>",
                "xl/worksheets/sheet1.xml", "<worksheet><c><v>2</v></c></worksheet>",
                "xl/worksheets/_rels/sheet1.xml.rels",
                    "<Relationships><Relationship TargetMode='Internal' Target='../worksheets/sheet2.xml'/></Relationships>"));

    assertNull(
        quarantineReason(
            new MockMultipartFile(
                "file",
                "valid.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                content)));
  }

  @Test
  void rejectsXlsxWhenAnyRequiredStructureFileIsMissing() throws Exception {
    for (Map<String, String> entries :
        List.of(
            Map.of("xl/workbook.xml", "<workbook/>", "xl/worksheets/sheet1.xml", "<worksheet/>"),
            Map.of("[Content_Types].xml", "<Types/>", "xl/worksheets/sheet1.xml", "<worksheet/>"),
            Map.of("[Content_Types].xml", "<Types/>", "xl/workbook.xml", "<workbook/>"))) {
      assertEquals(
          "estrutura XLSX inválida",
          quarantineReason(
              new MockMultipartFile(
                  "file",
                  "missing.xlsx",
                  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                  xlsx(entries))));
    }
  }

  @Test
  void rejectsXlsxZipEntryLimitAndMalformedArchive() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      for (int index = 0; index < 1_001; index++) {
        zip.putNextEntry(new ZipEntry("entry-" + index));
        zip.closeEntry();
      }
    }
    assertEquals(
        "não foi possível inspecionar o conteúdo",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "many.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                output.toByteArray())));
    assertEquals(
        "estrutura XLSX inválida",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "broken.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new byte[] {(byte) 'P', (byte) 'K', 3, 4, 1, 2, 3})));
  }

  @Test
  void quarantinesLegacyXlsFormula() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      workbook.createSheet().createRow(0).createCell(0).setCellFormula("SUM(A1:A2)");
      workbook.write(output);
    }
    assertEquals(
        "fórmula de planilha detectada",
        quarantineReason(
            new MockMultipartFile(
                "file", "formula.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void quarantinesLegacyXlsWithNestedVbaStream() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var filesystem = new org.apache.poi.poifs.filesystem.POIFSFileSystem()) {
      filesystem
          .getRoot()
          .createDirectory("nested")
          .createDocument("PROJECT", new ByteArrayInputStream(new byte[] {1}));
      filesystem.writeFilesystem(output);
    }

    assertEquals(
        "macro ou conteúdo incorporado não permitido",
        quarantineReason(
            new MockMultipartFile(
                "file", "macro.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void detectsVbaMarkersRecursivelyAndAllowsBenignNestedStreams() throws Exception {
    for (String marker : List.of("VBA", "_VBA_PROJECT_CUR", "PROJECTWM")) {
      assertEquals(
          "macro ou conteúdo incorporado não permitido",
          quarantineReason(
              new MockMultipartFile(
                  "file", "macro.xls", "application/vnd.ms-excel", xlsWithNestedStream(marker))));
    }
    assertNull(
        quarantineReason(
            new MockMultipartFile(
                "file", "safe.xls", "application/vnd.ms-excel", xlsWithNestedStream("metadata"))));
  }

  @Test
  void quarantinesXlsxEmbeddedObjectsAndExternalLinkParts() throws Exception {
    for (String name :
        List.of("xl/embeddings/oleObject1.bin", "xl/externalLinks/externalLink1.xml")) {
      byte[] content =
          xlsx(
              Map.of(
                  "[Content_Types].xml",
                  "<Types/>",
                  "xl/workbook.xml",
                  "<workbook/>",
                  "xl/worksheets/sheet1.xml",
                  "<worksheet/>",
                  name,
                  "<link/>"));
      String expected =
          name.startsWith("xl/embeddings/")
              ? "macro ou conteúdo incorporado não permitido"
              : "link externo não permitido";
      assertEquals(
          expected,
          quarantineReason(
              new MockMultipartFile(
                  "file",
                  "embedded.xlsx",
                  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                  content)));
    }
  }

  @Test
  void rejectsAbsoluteBackslashAndParentTraversalZipEntries() throws Exception {
    for (String name : List.of("/xl/file.xml", "xl\\file.xml", "xl/../file.xml")) {
      byte[] content;
      try (var output = new ByteArrayOutputStream();
          var zip = new ZipOutputStream(output)) {
        zip.putNextEntry(new ZipEntry(name));
        zip.write("x".getBytes());
        zip.closeEntry();
        zip.finish();
        content = output.toByteArray();
      }
      assertEquals(
          "estrutura XLSX inválida",
          quarantineReason(
              new MockMultipartFile(
                  "file",
                  "traversal.xlsx",
                  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                  content)));
    }
  }

  @Test
  void rejectsDoctypeInXlsxXml() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
      zip.write("<Types/>".getBytes());
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("xl/workbook.xml"));
      zip.write("<workbook/>".getBytes());
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      zip.write(
          "<!DOCTYPE worksheet [<!ENTITY xxe SYSTEM 'file:///etc/passwd'>]><worksheet>&xxe;</worksheet>"
              .getBytes());
      zip.closeEntry();
    }
    assertEquals(
        "não foi possível inspecionar o conteúdo",
        quarantineReason(
            new MockMultipartFile(
                "file",
                "dados.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                output.toByteArray())));
  }

  private String quarantineReason(MockMultipartFile file) {
    return MunicipalUploadSafety.quarantineReason(
        new UploadContent(
            file.getOriginalFilename(), file.getContentType(), file.getSize(), file::getInputStream));
  }

  private byte[] xlsx(Map<String, String> entries) throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      for (var entry : new LinkedHashMap<>(entries).entrySet()) {
        zip.putNextEntry(new ZipEntry(entry.getKey()));
        zip.write(entry.getValue().getBytes());
        zip.closeEntry();
      }
    }
    return output.toByteArray();
  }

  private byte[] xlsWithNestedStream(String streamName) throws Exception {
    var workbookBytes = new ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      workbook.createSheet().createRow(0).createCell(0).setCellValue("safe");
      workbook.write(workbookBytes);
    }
    var output = new ByteArrayOutputStream();
    try (var filesystem =
        new org.apache.poi.poifs.filesystem.POIFSFileSystem(
            new ByteArrayInputStream(workbookBytes.toByteArray()))) {
      filesystem
          .getRoot()
          .createDirectory("nested")
          .createDocument(streamName, new ByteArrayInputStream(new byte[] {1}));
      filesystem.writeFilesystem(output);
    }
    return output.toByteArray();
  }
}
