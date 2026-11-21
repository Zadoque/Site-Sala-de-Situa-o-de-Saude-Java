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
  void rejectsMacroEnabledWorkbookExtensionBeforeParsing() {
    var file = new MockMultipartFile("file", "dados.xlsm", "application/vnd.ms-excel.sheet.macroEnabled.12", new byte[]{1, 2, 3});
    assertEquals("extensão de arquivo não permitida", MunicipalUploadSafety.quarantineReason(file));
  }
}
