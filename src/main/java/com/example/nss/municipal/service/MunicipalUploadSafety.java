package com.example.nss.municipal.service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.CellType;
import org.springframework.web.multipart.MultipartFile;

final class MunicipalUploadSafety {
  private MunicipalUploadSafety() {}

  static String quarantineReason(MultipartFile file) {
    String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
    try {
      if (name.endsWith(".xls")) return hasXlsFormula(file) ? "fórmula de planilha detectada" : null;
      if (name.endsWith(".xlsx")) return hasXlsxFormula(file) ? "fórmula de planilha detectada" : null;
      if (name.endsWith(".csv")) return hasCsvFormula(file) ? "fórmula de planilha detectada" : null;
      return "extensão de arquivo não permitida";
    } catch (Exception exception) {
      return "não foi possível inspecionar o conteúdo";
    }
  }

  private static boolean hasXlsFormula(MultipartFile file) throws Exception {
    try (var workbook = new HSSFWorkbook(file.getInputStream())) {
      for (var sheet : workbook) for (var row : sheet) for (var cell : row) if (cell.getCellType() == CellType.FORMULA) return true;
    }
    return false;
  }

  private static boolean hasXlsxFormula(MultipartFile file) throws Exception {
    try (ZipInputStream zip = new ZipInputStream(file.getInputStream())) {
      ZipEntry entry;
      byte[] buffer = new byte[8192];
      while ((entry = zip.getNextEntry()) != null) {
        if (!entry.getName().startsWith("xl/worksheets/") || !entry.getName().endsWith(".xml")) continue;
        StringBuilder xml = new StringBuilder();
        for (int read; (read = zip.read(buffer)) != -1;) xml.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
        if (xml.indexOf("<f") >= 0 || xml.indexOf(":f") >= 0) return true;
      }
    }
    return false;
  }

  private static boolean hasCsvFormula(MultipartFile file) throws Exception {
    try (InputStream input = file.getInputStream(); BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
      for (String line; (line = reader.readLine()) != null;) {
        for (String cell : line.split(",", -1)) {
          String value = cell.trim();
          if (value.matches("^[=+@].*") || value.matches("^-[A-Za-z_].*")) return true;
        }
      }
    }
    return false;
  }
}
