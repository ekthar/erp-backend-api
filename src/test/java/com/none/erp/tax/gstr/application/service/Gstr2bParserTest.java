package com.none.erp.tax.gstr.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.tax.gstr.domain.exception.GstrExceptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Gstr2bParserTest {

    private Gstr2bParser parser;

    @BeforeEach
    void setUp() {
        parser = new Gstr2bParser(new ObjectMapper());
    }

    @Test
    void parsesPortalShapeWithNestedItmDetAndDataWrapper() {
        String json = """
                {
                  "fp": "082026",
                  "data": {
                    "b2b": [
                      {
                        "ctin": "27AAAAA0000A1Z5",
                        "inv": [
                          {
                            "inum": "INV/2026/001",
                            "idt": "05-08-2026",
                            "val": 2360.00,
                            "pos": "27",
                            "itms": [
                              { "num": 1, "itm_det": { "rt": 18, "txval": 2000.00, "iamt": 360.00, "camt": 0, "samt": 0, "csamt": 0 } }
                            ]
                          }
                        ]
                      }
                    ],
                    "cdnr": [
                      {
                        "ctin": "27BBBBB0000B1Z4",
                        "nt": [
                          {
                            "ntty": "C",
                            "nt_num": "CN-9",
                            "nt_dt": "10-08-2026",
                            "val": 118.00,
                            "inum": "INV/2026/001",
                            "itms": [
                              { "rt": 18, "txval": 100.00, "camt": 9.00, "samt": 9.00, "csamt": 0 }
                            ]
                          }
                        ]
                      }
                    ]
                  }
                }
                """;

        Gstr2bParser.ParsedGstr2b parsed = parser.parse(json);

        assertThat(parsed.invoiceCount()).isEqualTo(2);
        assertThat(parsed.totalTaxable()).isEqualByComparingTo("2100.00");
        assertThat(parsed.totalTax()).isEqualByComparingTo("378.00");

        Gstr2bParser.ParsedInvoice invoice = parsed.invoices().get(0);
        assertThat(invoice.gstin()).isEqualTo("27AAAAA0000A1Z5");
        assertThat(invoice.invoiceNo()).isEqualTo("INV/2026/001");
        assertThat(invoice.invoiceDate()).isEqualTo(LocalDate.of(2026, 8, 5));
        assertThat(invoice.taxableValue()).isEqualByComparingTo("2000.00");
        assertThat(invoice.igst()).isEqualByComparingTo("360.00");
        assertThat(invoice.cgst()).isEqualByComparingTo("0");
        assertThat(invoice.sgst()).isEqualByComparingTo("0");
        assertThat(invoice.placeOfSupply()).isEqualTo("27");
        assertThat(invoice.docType()).isEqualTo("B2B");
        assertThat(invoice.invoiceValue()).isEqualByComparingTo("2360.00");

        Gstr2bParser.ParsedInvoice note = parsed.invoices().get(1);
        assertThat(note.docType()).isEqualTo("CDNR");
        assertThat(note.invoiceNo()).isEqualTo("CN-9");
        assertThat(note.invoiceDate()).isEqualTo(LocalDate.of(2026, 8, 10));
        assertThat(note.cgst()).isEqualByComparingTo("9.00");
        assertThat(note.sgst()).isEqualByComparingTo("9.00");
        // note POS falls back to the GSTIN prefix
        assertThat(note.placeOfSupply()).isEqualTo("27");
    }

    @Test
    void parsesFlatItmsWithoutItmDetAndIsoDates() {
        String json = """
                {
                  "b2b": [
                    {
                      "ctin": "29CCCCC0000C1Z3",
                      "inv": [
                        {
                          "inum": "SI-77",
                          "idt": "2026-08-21",
                          "val": 0,
                          "itms": [
                            { "rt": 5, "txval": 1000, "camt": 25, "samt": 25, "csamt": 0 },
                            { "rt": 12, "txval": 500, "iamt": 60, "csamt": 0 }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """;

        Gstr2bParser.ParsedGstr2b parsed = parser.parse(json);

        assertThat(parsed.invoiceCount()).isEqualTo(1);
        Gstr2bParser.ParsedInvoice invoice = parsed.invoices().get(0);
        assertThat(invoice.invoiceDate()).isEqualTo(LocalDate.of(2026, 8, 21));
        assertThat(invoice.taxableValue()).isEqualByComparingTo("1500.00");
        assertThat(invoice.igst()).isEqualByComparingTo("60.00");
        assertThat(invoice.cgst()).isEqualByComparingTo("25.00");
        assertThat(invoice.sgst()).isEqualByComparingTo("25.00");
        // val missing/zero -> derived from taxable + tax (1500 + 60 + 25 + 25)
        assertThat(invoice.invoiceValue()).isEqualByComparingTo("1610.00");
        // POS derived from the GSTIN prefix
        assertThat(invoice.placeOfSupply()).isEqualTo("29");
    }

    @Test
    void malformedJsonFailsWithClearMessage() {
        assertThatThrownBy(() -> parser.parse("{not json"))
                .isInstanceOf(GstrExceptions.ImportParseFailed.class)
                .hasMessageContaining("not valid JSON");
    }

    @Test
    void payloadWithoutRecognizableSectionsFails() {
        assertThatThrownBy(() -> parser.parse("{\"foo\": []}"))
                .isInstanceOf(GstrExceptions.ImportParseFailed.class)
                .hasMessageContaining("no b2b/b2ba/cdnr/cdnra sections");
    }

    @Test
    void sectionsWithOnlyMalformedEntriesFail() {
        String json = """
                { "b2b": [ { "inv": "not-an-array" }, "junk" ] }
                """;
        assertThatThrownBy(() -> parser.parse(json))
                .isInstanceOf(GstrExceptions.ImportParseFailed.class)
                .hasMessageContaining("No invoices could be parsed");
    }

    @Test
    void arrayRootFails() {
        assertThatThrownBy(() -> parser.parse("[]"))
                .isInstanceOf(GstrExceptions.ImportParseFailed.class)
                .hasMessageContaining("must be a JSON object");
    }
}
