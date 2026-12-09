package com.example.nss.shared.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CsvCellEncoderTest {
  @Test
  void quotesCsvDelimitersAndNewlinesEscapesQuotesAndNeutralizesFormulas() {
    assertEquals(
        "\"'=HYPERLINK(\"\"x,y\"\")\nnext\"", CsvCellEncoder.encode("=HYPERLINK(\"x,y\")\nnext"));
    assertEquals("plain", CsvCellEncoder.encode(" plain "));
    assertEquals("", CsvCellEncoder.encode(null));
  }
}
