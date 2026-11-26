package it.f24q;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class CbiInspectionTest {
    private static final String CF = "SNTSMP80A42H501J";
    private static final String ACCOUNT = "X".repeat(12);

    @Test
    void readsAllAcciseFieldsWithExactWidthsAndKeepsBankDataPrivate() {
        byte[] bytes = supply("0", false);
        var report = CbiInspection.inspect(bytes, true);
        assertEquals("riconosciuto", report.at("/contenitore/stato").asText());
        assertEquals(8, report.at("/contenitore/numeroDelimitatori").asInt());
        assertFalse(report.at("/contenitore/terminatoreFinale").asBoolean());
        assertEquals("verifica-parziale", report.at("/specificaStorica/stato").asText());
        assertTrue(report.at("/specificaStorica/anomalie").isEmpty(), report::toString);
        assertEquals("incompatibile", report.at("/modelloV1/stato").asText());
        assertEquals(2, report.at("/sezioni/ACCISE").asInt());
        var group = report.at("/deleghe/0");
        assertEquals(1, group.path("progressivo").asInt());
        assertEquals(70, group.path("saldoPagamentoCentesimi").asInt());
        assertEquals(70, group.at("/sezioni/ACCISE/saldoDichiaratoCentesimi").asInt());
        var row = group.at("/righi/0");
        assertEquals("M ", row.path("ente").asText());
        assertEquals("RM", row.path("provincia").asText());
        assertEquals("2806", row.path("codiceTributo").asText());
        assertEquals("0001ABC       ", row.path("identificativo").asText());
        assertEquals("122026", row.path("riferimentoMeseAnno").asText());
        assertEquals("ABC", row.path("ufficio").asText());
        assertEquals("00000000123", row.path("atto").asText());
        assertEquals("0102", row.path("rateazione").asText());
        assertEquals(29, row.path("debitoCentesimi").asInt());
        assertEquals(0, row.path("creditoCentesimi").asInt());
        assertEquals(2, group.at("/righi/1/progressivoTributo").asInt());
        String json = report.toString();
        assertFalse(json.contains(CF));
        assertFalse(json.contains(ACCOUNT));
        assertFalse(CbiInspection.inspect(bytes, false).toString().contains("0001ABC"));
        assertThrows(ConversionError.class, () -> new CbiF24().read(supply("0", true)));
    }

    @Test
    void reportsWrongSaldoWithoutShiftingOffsetsAndRejectsMixedSeparators() {
        byte[] bytes = supply("B", true);
        var report = CbiInspection.inspect(bytes, false);
        assertEquals("riconosciuto", report.at("/contenitore/stato").asText());
        assertEquals("non-conforme", report.at("/specificaStorica/stato").asText());
        assertEquals(70, report.at("/contenitore/saldoDaRighiCentesimi").asInt());
        assertTrue(report.at("/deleghe/0/saldoPagamentoCentesimi").isNull());
        var anomaly = report.at("/specificaStorica/anomalie/0");
        assertEquals("50-01", anomaly.path("tipo").asText());
        assertEquals(7, anomaly.path("record").asInt());
        assertEquals(36, anomaly.path("da").asInt());
        assertEquals(36, anomaly.path("a").asInt());
        bytes[120 + 122] = '\n'; // Corrompi il CRLF interno senza cambiare larghezza.
        assertEquals("non-riconosciuto", CbiInspection.inspect(bytes, false).at("/contenitore/stato").asText());
    }

    private static byte[] supply(String saldoFirstByte, boolean lastCrLf) {
        String header = " F4ABCDE99907151226DEMO";
        String tail = " EFABCDE99907151226DEMO";
        var records = List.of(
                record(header, 105, "2$ABCDE", 114, "E"),
                record(" 100000001" + CF, 27, "SINTETICO", 51, "ESEMPIO", 71, "FROMA", 97, "RM19800102", 107, "0000001"),
                record(" 200000001ROMA", 36, "RMVIA DIMOSTRATIVA", 73, "202612160"),
                record(" 4000000011301M RM28060001ABC", 37, "122026000000000000029000000000000000ABC000000001230102"),
                record(" 4000000011302M RM2806", 37, "122026000000000000041000000000000000"),
                record(" 40000000114000000000000070000000000000000P000000000000070"),
                record(" 500000001019990799907" + ACCOUNT, 36, saldoFirstByte + "00000000000070", 51, "0",
                        54, CF + "220261216000000000000000", 96, "3"),
                record(" 50000000102" + CF, 33, "9990799907", 63, "1"),
                record(tail, 46, "00000010000000000000700000000000000000000009", 114, "E"));
        return (String.join("\r\n", records) + (lastCrLf ? "\r\n" : "")).getBytes(StandardCharsets.US_ASCII);
    }

    private static String record(String prefix, Object... fields) {
        var row = new StringBuilder(prefix + " ".repeat(120 - prefix.length()));
        for (int i = 0; i < fields.length; i += 2) {
            int offset = (int) fields[i] - 1;
            String value = (String) fields[i + 1];
            row.replace(offset, offset + value.length(), value);
        }
        return row.toString();
    }
}
