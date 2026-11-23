package com.example.nss.municipal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class MunicipalUploadSafetyTest {
  @Test
  void quarantinesCsvFormula() {
    var file = new MockMultipartFile("file", "dados.csv", "text/csv", "municipio,=HYPERLINK(\"x\")".getBytes());
    assertEquals("fórmula de planilha detectada", MunicipalUploadSafety.quarantineReason(file));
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
    var file = new MockMultipartFile("file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
    assertEquals("fórmula de planilha detectada", MunicipalUploadSafety.quarantineReason(file));
  }

  @Test
  void acceptsFormulaFreeCsvAndInspectsLegacyXls() throws Exception {
    assertNull(MunicipalUploadSafety.quarantineReason(new MockMultipartFile("file", "dados.csv", "text/csv", "municipio,casos\n3301009,2".getBytes())));
    var output = new java.io.ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      workbook.createSheet().createRow(0).createCell(0).setCellValue("casos");
      workbook.write(output);
    }
    assertNull(MunicipalUploadSafety.quarantineReason(new MockMultipartFile("file", "dados.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void quarantinesAllowedExtensionWithIncompatibleMime() {
    assertEquals("MIME declarado incompatível", MunicipalUploadSafety.quarantineReason(
        new MockMultipartFile("file", "dados.csv", "application/pdf", "municipio,casos\n3301009,2".getBytes())));
  }

  @Test
  void acceptsMimeParametersAndNormalizesCase() {
    assertNull(MunicipalUploadSafety.quarantineReason(new MockMultipartFile(
        "file", "dados.csv", "TEXT/CSV; charset=UTF-8", "municipio,casos\n3301009,2".getBytes())));
  }

  @Test
  void quarantinesLegacyXlsExternalFormula() throws Exception {
    var output = new java.io.ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      var cell = workbook.createSheet().createRow(0).createCell(0);
      var hyperlink = workbook.getCreationHelper().createHyperlink(org.apache.poi.common.usermodel.HyperlinkType.FILE);
      hyperlink.setAddress("external.xls");
      cell.setHyperlink(hyperlink);
      workbook.write(output);
    }
    assertEquals("link externo não permitido", MunicipalUploadSafety.quarantineReason(
        new MockMultipartFile("file", "dados.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void acceptsLegacyXlsDocumentLink() throws Exception {
    var output = new java.io.ByteArrayOutputStream();
    try (var workbook = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
      var cell = workbook.createSheet("Dados").createRow(0).createCell(0);
      var hyperlink = workbook.getCreationHelper().createHyperlink(org.apache.poi.common.usermodel.HyperlinkType.DOCUMENT);
      hyperlink.setAddress("Dados!A1");
      cell.setHyperlink(hyperlink);
      workbook.write(output);
    }
    assertNull(MunicipalUploadSafety.quarantineReason(new MockMultipartFile(
        "file", "dados.xls", "application/vnd.ms-excel", output.toByteArray())));
  }

  @Test
  void rejectsMacroEnabledWorkbookExtensionBeforeParsing() {
    var file = new MockMultipartFile("file", "dados.xlsm", "application/vnd.ms-excel.sheet.macroEnabled.12", new byte[]{1, 2, 3});
    assertEquals("extensão de arquivo não permitida", MunicipalUploadSafety.quarantineReason(file));
  }

  @Test
  void quarantinesXlsxThatExpandsBeyondInspectionLimit() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("xl/sharedStrings.xml"));
      zip.write(new byte[2 * 1024 * 1024]);
      zip.closeEntry();
    }
    var file = new MockMultipartFile("file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
    assertEquals("não foi possível inspecionar o conteúdo", MunicipalUploadSafety.quarantineReason(file));
  }

  @Test
  void quarantinesXlsxMacroAndInvalidSignature() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("xl/vbaProject.bin"));
      zip.write(new byte[] {1, 2, 3});
      zip.closeEntry();
    }
    assertEquals("macro ou conteúdo incorporado não permitido", MunicipalUploadSafety.quarantineReason(
        new MockMultipartFile("file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray())));
    assertEquals("assinatura XLSX inválida", MunicipalUploadSafety.quarantineReason(
        new MockMultipartFile("file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[] {1, 2, 3})));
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
      zip.write("<Relationships><Relationship TargetMode='External' Target='https://example.invalid'/></Relationships>".getBytes());
      zip.closeEntry();
    }
    assertEquals("link externo não permitido", MunicipalUploadSafety.quarantineReason(new MockMultipartFile(
        "file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray())));
  }

  @Test
  void quarantinesZipWithoutXlsxStructure() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("random.bin"));
      zip.write(new byte[] {1, 2, 3});
      zip.closeEntry();
    }
    assertEquals("estrutura XLSX inválida", MunicipalUploadSafety.quarantineReason(
        new MockMultipartFile("file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray())));
  }

  @Test
  void rejectsTraversalLikeZipEntryNames() throws Exception {
    var output = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(output)) {
      zip.putNextEntry(new ZipEntry("./xl/vbaProject.bin"));
      zip.write(new byte[] {1, 2, 3});
      zip.closeEntry();
    }
    assertEquals("estrutura XLSX inválida", MunicipalUploadSafety.quarantineReason(new MockMultipartFile(
        "file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray())));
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
      zip.write("<!DOCTYPE worksheet [<!ENTITY xxe SYSTEM 'file:///etc/passwd'>]><worksheet>&xxe;</worksheet>".getBytes());
      zip.closeEntry();
    }
    assertEquals("não foi possível inspecionar o conteúdo", MunicipalUploadSafety.quarantineReason(new MockMultipartFile(
        "file", "dados.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray())));
  }
}
