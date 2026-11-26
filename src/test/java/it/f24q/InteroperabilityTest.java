package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static it.f24q.Telematic.*;
import static org.junit.jupiter.api.Assertions.*;

final class InteroperabilityTest {
    private static final String DIRECT = "f24a0-contribuente-2015";
    private static final String MIDDLE = "f24a0-intermediario-2015";
    private static final Path EXAMPLE = Path.of("examples/f24a0-contribuente.json");
    @TempDir Path work;

    @Test
    void independentGoldenFileMatchesBothDirectionsAndExactOffsets() throws Exception {
        JsonNode original = example();
        var adapter = Formats.byId(DIRECT);
        byte[] fromSpecs;
        try (var resource = getClass().getResourceAsStream("f24a0-2015-golden.f24")) {
            assertNotNull(resource);
            fromSpecs = resource.readAllBytes();
        }
        byte[] generated = adapter.write(Conversion.single(original));
        assertEquals(7600, generated.length);
        assertArrayEquals(fromSpecs, generated);
        assertEquals("A\r\n", new String(generated, 1897, 3, StandardCharsets.US_ASCII));
        assertEquals("F24A0", new String(generated, 15, 5, StandardCharsets.US_ASCII));
        assertEquals("1.234,50", field(generated, 1900, 1873, 15).stripTrailing());
        assertEquals("000000000123450", field(generated, 3800, 133, 15));
        assertEquals("000000001000000001", field(generated, 5700, 16, 18));
        var imported = adapter.read(fromSpecs);
        assertTrue(differences(original, imported.single()).isEmpty());
        assertArrayEquals(fromSpecs, adapter.write(imported));
        assertTrue(differences(original, Wire.decode(Wire.encode(imported.single()))).isEmpty());
    }

    @Test
    void mixedTenRowsPreserveAmountsAndIdentifiersInBothDirections() throws Exception {
        var data = example();
        var rows = data.putArray("righe");
        for (int index = 0; index < 6; index++) {
            add(rows.addObject(), "ER", "4001", 2000, index == 1);
        }
        for (int index = 0; index < 3; index++) {
            add(rows.addObject(), "RG", "3800", 1000, index == 1).put("codiceEnte", "01");
        }
        add(rows.addObject(), "EL", "3918", 123, false).put("codiceEnte", "H501")
                .put("saldo", true).put("numeroImmobili", 1).put("detrazioneCentesimi", 19);
        data.put("saldoFinaleCentesimi", 9123).put("codiceAtto", "00000000001")
                .put("codiceUfficio", "010").put("identificativoOperazione", "000000000000000032");
        var adapter = new F24A0(false);
        byte[] fromQr = adapter.write(Conversion.single(Wire.decode(Wire.encode(data))));
        var imported = adapter.read(fromQr);
        assertTrue(differences(data, Wire.decode(Wire.encode(imported.single()))).isEmpty());
        assertEquals("01", field(fromQr, 3800, 813, 2));
        assertEquals("000000000000000032", field(fromQr, 3800, 1035, 18));
        assertEquals("00000000001", field(fromQr, 3800, 94, 11));
    }

    @Test
    void zeroBalanceAndVeryLargeAmountsAreIntegerExact() throws Exception {
        var data = example();
        var rows = data.putArray("righe");
        add(rows.addObject(), "ER", "4001", 999_999_999_999_999L, false);
        add(rows.addObject(), "ER", "4033", 999_999_999_999_999L, true);
        data.put("saldoFinaleCentesimi", 0);
        var adapter = new F24A0(false);
        byte[] written = adapter.write(Conversion.single(data));
        assertEquals("0,00", field(written, 1900, 1873, 15).stripTrailing());
        assertTrue(differences(data, adapter.read(written).single()).isEmpty());
        add(rows.addObject(), "ER", "4001", 1, false);
        data.put("saldoFinaleCentesimi", 1);
        assertEquals("OVERFLOW", assertThrows(ConversionError.class,
                () -> adapter.write(Conversion.single(data))).code);
    }

    @Test
    void cumulativeProvidersPreserveGroupingAndAllowSelection() throws Exception {
        var first = example();
        ObjectNode second = first.deepCopy();
        ((ObjectNode) second.get("righe").get(0)).put("codiceTributo", "4033");
        var third = first.deepCopy();
        third.putObject("contribuente").put("codiceFiscale", "SNTCLD80A02H501P")
                .put("cognome", "SINTETICO").put("nome", "COLLAUDO").put("sesso", "M")
                .put("dataNascita", "1980-01-02").put("comuneNascita", "ROMA").put("provinciaNascita", "RM");
        var ctx = obj().put("origine", "Y").put("accettaAddebitoIntermediario", true);
        ctx.set("fornitore", first.get("contribuente"));
        var groups = ctx.putArray("gruppi");
        groups.addObject().put("numeroDeleghe", 2);
        groups.addObject().put("numeroDeleghe", 1);
        var adapter = new F24A0(true);
        byte[] records = adapter.write(new Conversion(List.of(first, second, third), ctx, List.of()));
        assertEquals(1900 * 7, records.length);
        assertEquals("Y", field(records, 0, 440, 1));
        assertEquals("1", field(records, 0, 628, 1));
        assertEquals("00000001", field(records, 3 * 1900, 18, 8));
        assertEquals("00000002", field(records, 5 * 1900, 18, 8));
        var imported = adapter.read(records);
        assertEquals(3, imported.delegations().size());
        assertArrayEquals(records, adapter.write(imported));
        Path input = Files.write(work.resolve("batch.f24"), records);
        Path out = work.resolve("chosen.txt");
        assertEquals(0, cli("extract", "auto", input.toString(), "2", "qr-text", out.toString()));
        assertTrue(differences(second, Wire.decode(Formats.qrText(Files.readAllBytes(out)))).isEmpty());
        assertEquals(2, cli("convert", MIDDLE, input.toString(), "qr-text", work.resolve("ambiguous").toString()));
        assertFalse(Files.exists(work.resolve("ambiguous")));
    }

    @Test
    void signerIsPreservedWithoutInsertingBankDataInQr() throws Exception {
        var data = example();
        data.putObject("coobbligato").put("codiceFiscale", "SNTCLD80A02H501P").put("codiceIdentificativo", "07");
        var ctx = obj();
        ctx.putArray("gruppi").addObject().put("numeroDeleghe", 1).putObject("versante")
                .put("codiceFiscale", "SNTCLD80A02H501P").put("cognome", "SINTETICO").put("nome", "COLLAUDO")
                .put("sesso", "M").put("dataNascita", "1980-01-02").put("comuneNascita", "ROMA")
                .put("provinciaNascita", "RM");
        var adapter = new F24A0(false);
        assertThrows(ConversionError.class, () -> adapter.write(Conversion.single(data)));
        byte[] records = adapter.write(new Conversion(List.of(data), ctx, List.of()));
        assertEquals("7", field(records, 1900, 110, 1));
        var imported = adapter.read(records);
        var decodedQr = Wire.decode(Wire.encode(imported.single()));
        assertEquals("07", decodedQr.at("/coobbligato/codiceIdentificativo").asText());
        assertFalse(decodedQr.has("versante"));
        assertTrue(imported.context().at("/gruppi/0/versante").has("nome"));
    }

    @Test
    void rejectsUnexpectedFillerTotalsTrailerEncodingAndModelVariations() throws Exception {
        var adapter = new F24A0(false);
        byte[] valid = adapter.write(Conversion.single(example()));
        for (int badByte : new int[]{10, 1900 + 89, 3800 + 89, 3800 + 500, 3800 + 1405,
                3800 + 467, 5700 + 15, 3798}) {
            byte[] altered = valid.clone();
            altered[badByte] = altered[badByte] == 'X' ? (byte) 'Y' : (byte) 'X';
            assertThrows(ConversionError.class, () -> adapter.read(altered), "byte " + badByte);
        }
        byte[] nonAscii = valid.clone();
        nonAscii[39] = (byte) 0xc3;
        assertThrows(ConversionError.class, () -> adapter.read(nonAscii));
        assertThrows(ConversionError.class, () -> adapter.read(Arrays.copyOf(valid, valid.length + 1)));
        assertThrows(ConversionError.class, () -> adapter.read(Arrays.copyOf(valid, valid.length - 1)));
    }

    @Test
    void rejectsUnrepresentableFiscalFieldsRatherThanReorderingOrTruncating() throws Exception {
        var adapter = new F24A0(false);
        var data = example();
        data.put("codiceAtto", "000123");
        assertThrows(ConversionError.class, () -> adapter.write(Conversion.single(data)));
        data.remove("codiceAtto");
        data.putObject("indirizzi").putObject("residenza").put("via", "VIA DI PROVA");
        assertEquals("UNREPRESENTABLE", assertThrows(ConversionError.class,
                () -> adapter.write(Conversion.single(data))).code);
        data.remove("indirizzi");
        var rows = data.putArray("righe");
        add(rows.addObject(), "RG", "3800", 1200, false).put("codiceEnte", "01");
        add(rows.addObject(), "ER", "4001", 1000, false);
        data.put("saldoFinaleCentesimi", 2200);
        assertThrows(ConversionError.class, () -> adapter.write(Conversion.single(data)));
    }

    @Test
    void cbiF4UsesHistoricalOffsetsUniqueProtocolsAndBankDataOutsideQr() throws Exception {
        var data = example();
        ((ObjectNode) data.get("righe").get(0)).remove(List.of("rateazioneMeseRif", "annoRiferimento"));
        data.putObject("indirizzi").putObject("domicilioFiscale")
                .put("comune", "ROMA").put("provincia", "RM").put("via", "VIA DIMOSTRATIVA");
        var copy = data.deepCopy();
        ((ObjectNode) copy.get("righe").get(0)).put("codiceTributo", "4033");
        var context = cbiContext();
        var adapter = new CbiF24();
        byte[] file = adapter.write(new Conversion(List.of(data, copy), context, List.of()));
        assertEquals(14 * 120, file.length);
        assertEquals(" F4", field(file, 0, 1, 3));
        assertEquals("10", field(file, 120, 2, 2));
        assertEquals("00000000", field(file, 3 * 120, 19, 8));
        assertEquals("000000000123450", field(file, 3 * 120, 27, 15));
        assertEquals("0000002000000000246900", field(file, 13 * 120, 46, 22));
        assertEquals("0000014", field(file, 13 * 120, 83, 7));
        var result = adapter.read(file);
        assertEquals(2, result.delegations().size());
        assertArrayEquals(file, adapter.write(result));
        assertFalse(Wire.decode(Wire.encode(result.delegations().get(0))).has("conto"));
        byte[] badTotal = file.clone();
        badTotal[13 * 120 + 55] = '9';
        assertThrows(ConversionError.class, () -> adapter.read(badTotal));
        assertThrows(ConversionError.class, () -> adapter.write(new Conversion(List.of(data),
                obj(), List.of())));
        byte[] unknownReference = file.clone();
        unknownReference[3 * 120 + 18] = '9';
        assertThrows(ConversionError.class, () -> adapter.read(unknownReference));
        ((ObjectNode) context.path("deleghe").get(1)).put("protocollo", "0000001");
        assertThrows(ConversionError.class,
                () -> adapter.write(new Conversion(List.of(data, copy), context, List.of())));
    }

    @Test
    void cbiRecognizesLocalAndRegionalSummaryRecords() throws Exception {
        var data = example();
        data.putObject("indirizzi").putObject("domicilioFiscale")
                .put("comune", "ROMA").put("provincia", "RM").put("via", "VIA DIMOSTRATIVA");
        var rows = data.putArray("righe");
        rows.addObject().put("sezione", "RG").put("codiceTributo", "3800").put("codiceEnte", "01")
                .put("creditoCentesimi", 23);
        rows.addObject().put("sezione", "EL").put("codiceTributo", "3918").put("codiceEnte", "H501")
                .put("numeroImmobili", 1).put("acconto", true).put("debitoCentesimi", 123);
        data.put("saldoFinaleCentesimi", 100).put("identificativoOperazione", "000000000000000020");
        var context = cbiContext();
        ((com.fasterxml.jackson.databind.node.ArrayNode) context.get("deleghe")).remove(1);
        context.put("terminatoriCRLF", true);
        var adapter = new CbiF24();
        byte[] encoded = adapter.write(new Conversion(List.of(data), context, List.of()));
        assertEquals(10 * 122, encoded.length);
        assertEquals("000000000000023N000000000000023", field(encoded, 4 * 122, 30, 31));
        assertEquals("000000000000000020", field(encoded, 5 * 122, 83, 18));
        assertEquals("000000000000123", field(encoded, 6 * 122, 17, 15));
        assertTrue(differences(data, adapter.read(encoded).single()).isEmpty());
        var inspected = CbiInspection.inspect(java.util.Arrays.copyOf(encoded, encoded.length - 2), false);
        assertEquals("compatibile-con-adapter-storico", inspected.at("/modelloV1/stato").asText());
        assertEquals(-23, inspected.at("/deleghe/0/sezioni/RG/saldoDichiaratoCentesimi").asLong());
        assertFalse(inspected.at("/contenitore/terminatoreFinale").asBoolean());
        ((ObjectNode) rows.get(1)).put("debitoCentesimi", 23);
        data.put("saldoFinaleCentesimi", 0);
        assertEquals("UNREPRESENTABLE", assertThrows(ConversionError.class, () ->
                adapter.write(new Conversion(List.of(data), context, List.of()))).code);
    }

    @Test
    void intermediaryRequiresLocalAccountForPositiveBalancesAndKeepsItOutOfTheQr() throws Exception {
        var data = example();
        var ctx = obj().put("origine", "E");
        ctx.set("fornitore", data.get("contribuente"));
        var group = ctx.putArray("gruppi").addObject().put("numeroDeleghe", 1);
        var adapter = new F24A0(true);
        assertEquals("BANK_FORMAT", assertThrows(ConversionError.class, () ->
                adapter.write(new Conversion(List.of(data), ctx, List.of()))).code);
        // Generato in memoria solo per collaudare la cifra di controllo; nessun conto reale.
        String domestic = "A" + "0".repeat(22);
        String numeric = "10" + "0".repeat(22) + "182900";
        int check = 98 - new java.math.BigInteger(numeric).mod(java.math.BigInteger.valueOf(97)).intValue();
        String synthetic = "IT" + String.format(java.util.Locale.ROOT, "%02d", check) + domestic;
        group.put("iban", synthetic)
                .put("codiceFiscaleTitolare", data.at("/contribuente/codiceFiscale").asText());
        byte[] encoded = adapter.write(new Conversion(List.of(data), ctx, List.of()));
        var imported = adapter.read(encoded);
        assertTrue(imported.context().at("/gruppi/0/iban").asText().equals(synthetic));
        assertTrue(differences(data, Wire.decode(Wire.encode(imported.single()))).isEmpty());
    }

    @Test
    void reportVerifiesHashesWithoutPromotingManualOutcome() {
        var evidence = "rapporto dimostrativo".getBytes(StandardCharsets.US_ASCII);
        var supply = new byte[]{1, 2, 3};
        var report = OfficialReport.record(DIRECT, supply, "7.4.6", "passed", evidence);
        assertEquals("declared", report.path("verificaEsterna").asText());
        assertTrue(OfficialReport.verify(report, supply, evidence).path("hashCorrispondenti").asBoolean());
        assertThrows(ConversionError.class, () -> OfficialReport.verify(report, supply, new byte[]{1}));
        assertThrows(ConversionError.class, () -> OfficialReport.verify(report, new byte[]{2, 3}, evidence));
        assertNotEquals("externally-validated", Formats.byId(DIRECT).spec().state());
    }

    @Test
    void cliJsonDiagnosticsContainNoTaxpayerOrAccountValues() throws Exception {
        Path source = work.resolve("source.f24");
        var data = example();
        byte[] valid = new F24A0(false).write(Conversion.single(data));
        Files.write(source, valid);
        var output = new ByteArrayOutputStream();
        var sink = new PrintStream(output, true, StandardCharsets.UTF_8);
        assertEquals(0, Main.run(new String[]{"inspect", source.toString(), "--json"}, sink, sink));
        var diagnostic = Payload.JSON.readTree(output.toByteArray());
        assertEquals("experimental-historical", diagnostic.path("stato").asText());
        assertFalse(output.toString(StandardCharsets.UTF_8).contains(data.at("/contribuente/codiceFiscale").asText()));
    }

    private static ObjectNode cbiContext() {
        String routing = String.format(java.util.Locale.ROOT, "%05d", 99_000 + 7);
        var context = obj().put("mittente", "ABCDE").put("ricevente", routing)
                .put("creazione", "151226").put("supporto", "DEMO").put("veicolatore", "ABCDE");
        var options = context.putArray("deleghe");
        for (int i = 1; i <= 2; i++) {
            options.addObject().put("protocollo", String.format(java.util.Locale.ROOT, "%07d", i))
                    .put("cab", routing).put("conto", "X".repeat(12)).put("flagFirmatario", "0")
                    .put("titolare", "SNTSMP80A42H501J").put("tipoTitolare", "2")
                    .put("mittenteFisico", "SNTSMP80A42H501J").put("abiAttestazione", routing)
                    .put("cabAttestazione", routing);
        }
        return context;
    }

    private static ObjectNode add(ObjectNode row, String section, String code, long cents, boolean credit) {
        return row.put("sezione", section).put("codiceTributo", code).put("annoRiferimento", "2026")
                .put(credit ? "creditoCentesimi" : "debitoCentesimi", cents);
    }

    private static String field(byte[] record, int base, int position, int size) {
        return new String(record, base + position - 1, size, StandardCharsets.US_ASCII);
    }

    static ObjectNode example() throws Exception {
        return (ObjectNode) Payload.parse(Files.readAllBytes(EXAMPLE));
    }

    private static int cli(String... args) {
        var sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        return Main.run(args, sink, sink);
    }
}
