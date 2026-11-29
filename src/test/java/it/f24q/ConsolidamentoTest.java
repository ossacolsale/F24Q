package it.f24q;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

final class ConsolidamentoTest {
    private static final Path SAMPLE = Path.of("examples/f24-semplificato-piatto.json");
    private static final String DIRECT = "f24a0-contribuente-2015";
    @TempDir Path work;

    @Test
    @EnabledIfSystemProperty(named = "f24q.template", matches = ".*\\S.*")
    void acceptStaticTemplateAndRejectConflictingCopiesOrResidualText() throws Exception {
        Path file = work.resolve("filled.pdf");
        Path log = work.resolve("fixture.log");
        var generator = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), "scripts/CompilaPiatto.java",
                System.getProperty("f24q.template"), SAMPLE.toString(), file.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue(generator.waitFor(30, TimeUnit.SECONDS), "Timeout compilazione fixture");
            assertEquals(0, generator.exitValue(), () -> readLog(log));
        } finally {
            if (generator.isAlive()) generator.destroyForcibly();
        }
        byte[] bytes = Files.readAllBytes(file);
        var data = F24Q.leggi("auto", bytes, null);
        var expected = Payload.parse(Files.readAllBytes(SAMPLE));
        assertArrayEquals(Formats.json(expected), Formats.json(data.deleghe().get(0)));
        assertEquals("PDF_COPY_MISMATCH", assertThrows(ConversionError.class,
                () -> F24Q.leggi("pdf-semplificato", altered(bytes, s -> s.replaceFirst("\\(ROMA\\)", "(PISA)")), null)).code);
        assertEquals("UNSUPPORTED_PDF_LAYOUT", assertThrows(ConversionError.class,
                () -> F24Q.leggi("pdf-semplificato",
                        altered(bytes, s -> s.replaceFirst("Q\\s*$", "BT /F24Overlay 7 Tf 200 30 Td (1) Tj ET\\nQ")), null)).code);
    }

    @Test
    @EnabledIfSystemProperty(named = "f24q.template", matches = ".*\\S.*")
    void staticPdfRoundTripPreservesTheDelegationOrRejectsIt() throws Exception {
        var original = (ObjectNode) Payload.parse(Files.readAllBytes(SAMPLE));
        original.put("identificativoOperazione", "000012345678901234");
        var data = new F24Q.Documenti(List.of(original), Telematic.obj(), List.of());
        var written = F24Q.scrivi("pdf-semplificato", data);
        var recovered = F24Q.leggi("auto", written, null);
        assertTrue(F24Q.differenze(original, recovered.deleghe().get(0)).isEmpty());

        ((ObjectNode) original.withArray("righe").get(0)).put("ravv", false);
        var withExplicitFalse = new F24Q.Documenti(List.of(original), Telematic.obj(), List.of());
        var loss = assertThrows(ConversionError.class, () -> F24Q.scrivi("pdf-semplificato", withExplicitFalse));
        assertEquals("UNREPRESENTABLE", loss.code);
        assertEquals("$.righe[1].ravv", loss.field);
    }

    @Test
    void apiDetachesInputsAndAccessors() throws Exception {
        var expected = Payload.parse(Files.readAllBytes(SAMPLE));
        ObjectNode node = expected.deepCopy();
        var context = Telematic.obj().put("prova", 1);
        var parts = new F24Q.Documenti(List.of(node), context, List.of());
        node.removeAll();
        context.removeAll();
        ((ObjectNode) parts.deleghe().get(0)).removeAll();
        parts.contesto().put("prova", 2);
        assertEquals(1, parts.contesto().path("prova").asInt());
        assertFalse(parts.toString().contains(expected.at("/contribuente/codiceFiscale").asText()));
        assertArrayEquals(Formats.json(expected), F24Q.scrivi("json", parts));
    }

    @Test
    @EnabledIfSystemProperty(named = "f24q.template", matches = ".*\\S.*")
    void batchPublishesPrivateFiles() throws Exception {
        var data = Payload.parse(Files.readAllBytes(SAMPLE));
        var parts = new F24Q.Documenti(List.of(data), Telematic.obj(), List.of());
        var out = work.resolve("batch");
        F24Q.esportaDocumenti(parts, out, false);
        if (Files.getFileStore(out).supportsFileAttributeView("posix")) {
            assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(out.resolve("delega-0001.png")));
            assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(out.resolve("manifest.json")));
        }
    }

    @Test
    void slotDeductionAndOperationLimitsAreRejectingInsteadOfTruncating() throws Exception {
        var profile = Formats.byId(DIRECT);
        for (var rule : Map.of("ER", 6, "RG", 4, "EL", 4).entrySet()) {
            ObjectNode data = (ObjectNode) Payload.parse(Files.readAllBytes(Path.of("examples/f24a0-contribuente.json"))).deepCopy();
            var rows = data.putArray("righe");
            var row = Telematic.obj().put("sezione", rule.getKey()).put("codiceTributo",
                    switch (rule.getKey()) { case "ER" -> "4001"; case "RG" -> "3801"; default -> "3912"; });
            row.put("debitoCentesimi", 50_000).put("annoRiferimento", "2026");
            if (!rule.getKey().equals("ER")) row.put("codiceEnte", rule.getKey().equals("RG") ? "12" : "H501");
            for (int i = 0; i < rule.getValue(); i++) rows.add(row.deepCopy());
            data.put("saldoFinaleCentesimi", rule.getValue() * 50_000);
            if (rule.getKey().equals("EL")) {
                data.put("identificativoOperazione", "000000000000000032");
                ((ObjectNode) rows.get(0)).put("detrazioneCentesimi", 999_999_999_999_999L);
            }
            var restored = profile.read(profile.write(Conversion.single(data))).single();
            assertTrue(F24Q.differenze(data, restored).isEmpty(), rule.getKey());
            if (rule.getKey().equals("EL")) {
                data.put("identificativoOperazione", "0000000000000000032");
                assertThrows(ConversionError.class, () -> profile.write(Conversion.single(data)));
                data.put("identificativoOperazione", "000000000000000032");
                ((ObjectNode) rows.get(0)).put("detrazioneCentesimi", 1_000_000_000_000_000L);
                assertThrows(ConversionError.class, () -> profile.write(Conversion.single(data)));
                ((ObjectNode) rows.get(0)).put("detrazioneCentesimi", 7_500);
            }
            rows.add(row);
            data.put("saldoFinaleCentesimi", rows.size() * 50_000);
            assertEquals("UNREPRESENTABLE", assertThrows(ConversionError.class,
                    () -> profile.write(Conversion.single(data))).code);
        }
    }

    private static byte[] altered(byte[] source, UnaryOperator<String> change) throws Exception {
        try (var pdf = Loader.loadPDF(source); var out = new ByteArrayOutputStream()) {
            var page = pdf.getPage(0);
            var streams = page.getContentStreams();
            var base = streams.next();
            String layer = new String(streams.next().toByteArray(), StandardCharsets.ISO_8859_1);
            String changed = change.apply(layer);
            assertNotEquals(layer, changed);
            page.setContents(List.of(base, new PDStream(pdf,
                    new ByteArrayInputStream(changed.getBytes(StandardCharsets.ISO_8859_1)), COSName.FLATE_DECODE)));
            pdf.save(out);
            return out.toByteArray();
        }
    }

    private static String readLog(Path path) {
        try { return Files.readString(path); }
        catch (java.io.IOException failure) { return failure.getMessage(); }
    }
}
