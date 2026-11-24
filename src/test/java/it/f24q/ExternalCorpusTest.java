package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static it.f24q.Telematic.*;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "f24q.corpus", matches = ".+")
final class ExternalCorpusTest {
    private static final String DIRECT = "f24a0-contribuente-2015";
    private static final String CUMULATIVE = "f24a0-intermediario-2015";
    private static final String FLAT = "pdf-f24";
    private static final Path CORPUS = Path.of(System.getProperty("f24q.corpus", "."));

    @Test
    void taxAutomationPdfMatchesThePublishedDemoValues() throws IOException {
        var autonomous = pdf("tal-demo-0.pdf");
        assertEquals("01234567897", autonomous.at("/contribuente/codiceFiscale").asText());
        assertEquals("ALFA S.R.L.", autonomous.at("/contribuente/denominazione").asText());
        assertEquals("2026-12-16", autonomous.path("dataVersamento").asText());
        assertEquals("Via Roma 12", autonomous.at("/indirizzi/domicilioFiscale/via").asText());
        assertEquals(350000, autonomous.path("saldoFinaleCentesimi").asLong());
        assertEquals(2, autonomous.path("righe").size());
        assertRow(autonomous, 0, "ER", "1040", "2026", "0011", 550000, false);
        assertRow(autonomous, 1, "ER", "6099", "2025", "", 200000, true);

        var employees = pdf("tal-demo-2.pdf");
        assertEquals(901240, employees.path("saldoFinaleCentesimi").asLong());
        assertRow(employees, 0, "ER", "1001", "2026", "0011", 901240, false);
        var local = pdf("tal-demo-3.pdf");
        assertEquals(340000, local.path("saldoFinaleCentesimi").asLong());
        assertRow(local, 0, "EL", "3918", "2026", "", 340000, false);
        assertEquals("H501", local.at("/righe/0/codiceEnte").asText());
        assertEquals(3, local.at("/righe/0/numeroImmobili").asInt());
        assertTrue(local.at("/righe/0/acconto").booleanValue());
        assertArrayEquals(Formats.json(local), Formats.json(Wire.decode(Wire.encode(local))));
    }

    @Test
    void mixedPdfPreservesRegionFlagsLeadingZerosAndCalendarDate() throws IOException {
        var data = pdf("tal-mixed.pdf");
        assertEquals("SNTSMP80A42H501J", data.at("/contribuente/codiceFiscale").asText());
        assertEquals("SINTETICO", data.at("/contribuente/cognome").asText());
        assertEquals("ESEMPIO", data.at("/contribuente/nome").asText());
        assertEquals("1980-01-02", data.at("/contribuente/dataNascita").asText());
        assertEquals("RM", data.at("/contribuente/provinciaNascita").asText());
        assertEquals("000000000000000032", data.path("identificativoOperazione").asText());
        assertEquals(1244982, data.path("saldoFinaleCentesimi").asLong());
        assertEquals(3, data.path("righe").size());
        assertRow(data, 0, "ER", "1001", "2026", "0011", 901240, false);
        assertRow(data, 1, "RG", "3802", "2026", "0101", 3742, false);
        assertEquals("01", data.at("/righe/1/codiceEnte").asText());
        assertRow(data, 2, "EL", "3918", "2026", "", 340000, false);
        for (String flag : FLAGS) {
            assertTrue(data.at("/righe/2/" + flag).booleanValue(), flag);
        }
    }

    @Test
    void pdfRejectsUnknownLayoutsUnsupportedRowsCopyDifferencesAndWrongTotals() throws IOException {
        byte[] inps = input("tal-demo-1.pdf");
        assertEquals("UNREPRESENTABLE_PDF",
                assertThrows(ConversionError.class, () -> Formats.byId(FLAT).read(inps)).code);
        for (String source : List.of("bnl_s", "bnl_e", "fatt", "sella", "ven_imu", "ven_tasi",
                "veritas", "mida", "iren", "sei", "genzano")) {
            byte[] sample = input(source);
            assertEquals("UNSUPPORTED_PDF_LAYOUT",
                    assertThrows(ConversionError.class, () -> Formats.byId(FLAT).read(sample), source).code);
        }
        for (String source : List.of("genzano", "sei")) {
            assertEquals("pdf-acroform", Formats.detect(input(source)).spec().id(), source);
        }
        byte[] different = changeCopy(1, "(ALFA S.R.L.)", "(ALFA S.P.A.)");
        assertEquals("PDF_COPY_MISMATCH",
                assertThrows(ConversionError.class, () -> Formats.byId(FLAT).read(different)).code);
        byte[] total = changeCopy(0, "(3500)", "(3501)");
        assertEquals("totali.ER",
                assertThrows(ConversionError.class, () -> Formats.byId(FLAT).read(total)).field);
    }

    @Test
    void directWireDiffersOnlyInTheDocumentedNumericFillers() throws IOException {
        byte[] external = input("tal-direct-1.txt");
        checkEnvelope(external, "AMVVZ", "001", "000000002000000001");
        var data = betaPayment(false);
        var local = betaPayment(true);
        var adapter = Formats.byId(DIRECT);
        byte[] f24q = adapter.write(new Conversion(List.of(data, local), betaContext(), List.of()));
        assertEquals("12.412,40", field(external, 1, 1873, 15).stripTrailing());
        assertEquals("100100112026000000000901240", field(external, 2, 105, 4) + field(external, 2, 125, 23));
        assertEquals("H5010010003", field(external, 3, 1053, 11));
        assertEquals("3918    2026000000000340000", field(external, 3, 1079, 27));
        assertEquals("00000000034000016122026", field(external, 3, 1793, 23));

        // Le posizioni sono a base 1, distinte per tipo di record.
        var expectedDifferences = new ArrayList<Integer>();
        offsets(expectedDifferences, 0, 84, 8);
        offsets(expectedDifferences, 0, 211, 5);
        offsets(expectedDifferences, 1, 93, 1);
        offsets(expectedDifferences, 1, 110, 1);
        offsets(expectedDifferences, 1, 156, 8);
        offsets(expectedDifferences, 1, 248, 5);
        offsets(expectedDifferences, 1, 482, 8);
        var actualDifferences = new ArrayList<Integer>();
        for (int i = 0; i < external.length; i++) {
            if (external[i] != f24q[i]) {
                assertEquals(' ', (char) external[i]);
                assertEquals('0', (char) f24q[i]);
                actualDifferences.add(i);
            }
        }
        assertEquals(expectedDifferences, actualDifferences);
        assertEquals("record 1 byte 84", assertThrows(ConversionError.class, () -> adapter.read(external)).field);
        assertTrue(differences(data, adapter.read(f24q).delegations().get(0)).isEmpty());
        assertTrue(differences(local, adapter.read(f24q).delegations().get(1)).isEmpty());
    }

    @Test
    void cumulativeWiresPreserveProgressivesAndReportInpsOutsideTheProfile() throws IOException {
        byte[] alfa = input("tal-direct-0.txt");
        checkEnvelope(alfa, "AMVVZ", "001", "000000002000000001");
        byte[] external = input("tal-inter.txt");
        checkEnvelope(external, "AMVVMVVZ", "002", "000000004000000002");
        assertEquals("E", field(external, 0, 440, 1));
        for (int index : new int[]{1, 2, 3}) {
            assertEquals("00000001", field(external, index, 18, 8));
        }
        for (int index : new int[]{4, 5, 6}) {
            assertEquals("00000002", field(external, index, 18, 8));
        }
        assertEquals("44.120,55", field(external, 1, 1873, 15).stripTrailing());
        assertEquals("1040", field(external, 2, 105, 4));
        assertEquals("6099", field(external, 2, 163, 4));
        assertEquals("000000000200000", field(external, 2, 206, 15));
        assertEquals("1234DM10", field(external, 3, 499, 8));
        assertEquals("112026112026000000002814000", field(external, 3, 524, 27));
        assertEquals("000000004062055", field(external, 3, 1793, 15));
        assertEquals("12.412,40", field(external, 4, 1873, 15).stripTrailing());
        var adapter = Formats.detect(external);
        assertEquals(CUMULATIVE, adapter.spec().id());
        assertEquals("record 1 byte 84", assertThrows(ConversionError.class, () -> adapter.read(external)).field);

        var cbi = Formats.byId("cbi-f24-f4-2015");
        for (byte[] file : List.of(alfa, external)) {
            assertFalse(cbi.recognizes(file));
            assertThrows(ConversionError.class, () -> cbi.read(file));
        }
    }

    private static ObjectNode betaPayment(boolean imu) {
        var data = obj().put("schemaVersion", 1).put("dataVersamento", "2026-12-16")
                .put("saldoFinaleCentesimi", imu ? 340000 : 901240);
        data.putObject("contribuente").put("codiceFiscale", "09876543217").put("denominazione", "BETA S.P.A.");
        data.putObject("indirizzi").set("domicilioFiscale", betaAddress());
        var row = data.putArray("righe").addObject().put("annoRiferimento", "2026");
        if (imu) {
            row.put("sezione", "EL").put("codiceTributo", "3918").put("codiceEnte", "H501")
                    .put("acconto", true).put("numeroImmobili", 3).put("debitoCentesimi", 340000);
        } else {
            row.put("sezione", "ER").put("codiceTributo", "1001").put("rateazioneMeseRif", "0011")
                    .put("debitoCentesimi", 901240);
        }
        return data;
    }

    private static ObjectNode betaAddress() {
        return obj().put("comune", "ROMA").put("provincia", "RM").put("via", "CORSO ITALIA 8").put("cap", "00187");
    }

    private static ObjectNode betaContext() {
        var context = obj().put("campoUtente", "TAX AUTOMATION LAB");
        var addresses = context.putObject("indirizziFornitore");
        addresses.set("sedeLegale", betaAddress());
        addresses.set("domicilioFiscale", betaAddress());
        var group = context.putArray("gruppi").addObject().put("numeroDeleghe", 2)
                .put("identificazione", "TAL2026121600000001").put("iban", "IT83A0000000000000000000000");
        var refs = group.putArray("riferimentiV");
        for (int i = 0; i < 2; i++) {
            refs.addObject().put("identificazione", "TAL2026121600000001");
        }
        return context;
    }

    private static void checkEnvelope(byte[] bytes, String sequence, String countM, String counts) {
        assertEquals(sequence.length() * 1900, bytes.length);
        for (int i = 0; i < sequence.length(); i++) {
            assertEquals(sequence.substring(i, i + 1), field(bytes, i, 1, 1));
            assertEquals("A\r\n", field(bytes, i, 1898, 3));
            for (int offset = i * 1900; offset < i * 1900 + 1898; offset++) {
                assertTrue(bytes[offset] >= 32 && bytes[offset] <= 126);
            }
        }
        assertEquals("F24A0", field(bytes, 0, 16, 5));
        assertEquals("001" + countM, field(bytes, 0, 522, 6));
        assertEquals(counts, field(bytes, sequence.length() - 1, 16, 18));
    }

    private static String field(byte[] bytes, int record, int position, int size) {
        return new String(bytes, record * 1900 + position - 1, size, US_ASCII);
    }

    private static void offsets(List<Integer> result, int record, int position, int count) {
        for (int i = 0; i < count; i++) {
            result.add(record * 1900 + position - 1 + i);
        }
    }

    private static JsonNode pdf(String name) throws IOException {
        byte[] sample = input(name);
        var adapter = Formats.detect(sample);
        assertEquals(FLAT, adapter.spec().id());
        return Formats.from(adapter, sample, obj()).single();
    }

    private static void assertRow(JsonNode data, int index, String section, String tax, String year, String rate,
                                  long cents, boolean credit) {
        var row = data.path("righe").get(index);
        assertEquals(section, row.path("sezione").asText());
        assertEquals(tax, row.path("codiceTributo").asText());
        assertEquals(year, row.path("annoRiferimento").asText());
        assertEquals(rate, row.path("rateazioneMeseRif").asText());
        assertEquals(cents, row.path(credit ? "creditoCentesimi" : "debitoCentesimi").asLong());
        assertFalse(row.has(credit ? "debitoCentesimi" : "creditoCentesimi"));
    }

    private static byte[] input(String name) throws IOException {
        return Files.readAllBytes(CORPUS.resolve(name));
    }

    private static byte[] changeCopy(int index, String old, String replacement) throws IOException {
        try (var document = Loader.loadPDF(input("tal-demo-0.pdf")); var output = new ByteArrayOutputStream()) {
            var page = document.getPage(index);
            var stream = new String(page.getContents().readAllBytes(), US_ASCII);
            assertTrue(stream.contains(old));
            var modified = stream.replace(old, replacement);
            page.setContents(new PDStream(document, new ByteArrayInputStream(modified.getBytes(US_ASCII))));
            document.save(output);
            return output.toByteArray();
        }
    }
}
