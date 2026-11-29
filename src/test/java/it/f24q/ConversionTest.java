package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

final class ConversionTest {
    private static final Path EXAMPLE = Path.of("examples/f24-semplificato.json");

    @TempDir Path work;

    @Test
    void referenceFromAnIndependentEncoder() throws Exception {
        String text = resource("reference-v1.txt");
        JsonNode expected = Payload.parse(Files.readAllBytes(EXAMPLE));
        assertEquals(expected, Wire.decode(text));
        assertEquals("001234567890123456", expected.path("identificativoOperazione").textValue());
    }

    @Test
    void stressDocumentKeepsTenRowsAndLongUnicodeText() throws Exception {
        JsonNode data = Payload.parse(resourceBytes("stress.json"));
        String wire = Wire.encode(data);
        assertEquals(10, data.get("righe").size());
        assertEquals(999_999_999_999_999L, data.at("/righe/0/debitoCentesimi").longValue());
        assertEquals(data, Wire.decode(Qr.readPng(Qr.png(wire))));
    }

    @Test
    void legacyStressRemainsInspectableAndIsRejectedByV1() throws Exception {
        String oldWire = resource("sx.txt");
        JsonNode legacy = Wire.inspectStress(oldWire);
        assertTrue(legacy.at("/pagamentoDimostrativo/iban").textValue().startsWith("IT00"));
        assertThrows(IOException.class, () -> Wire.decode(oldWire));
        var v1 = (ObjectNode) legacy;
        v1.put("schemaVersion", 1);
        assertThrows(IllegalArgumentException.class, () -> Wire.encode(v1));
    }

    @Test
    void damagedAndTruncatedWireFail() throws Exception {
        String text = resource("reference-v1.txt");
        assertThrows(IOException.class, () -> Wire.decode(text.substring(0, text.length() - 3)));
        assertThrows(IOException.class, () -> Wire.decode(text + "00"));
        assertThrows(IOException.class, () -> Wire.decode(text + "\n"));
        assertThrows(IOException.class, () -> Wire.decode("F24Q1:ZZ"));
    }

    @Test
    void checksCrcAndExpandedSizeIndependentlyOfZlibIntegrity() throws Exception {
        String[] cases = resource("invalid-v1.txt").split("\\n", -1);
        assertEquals("CRC-32C del payload non valido", assertThrows(IOException.class,
                () -> Wire.decode(cases[0])).getMessage());
        assertEquals("Stream zlib concatenato oppure oltre limite", assertThrows(IOException.class,
                () -> Wire.decode(cases[1])).getMessage());
    }

    @Test
    void doesNotChooseBetweenTwoReadableQrCodes() throws Exception {
        var symbol = ImageIO.read(new ByteArrayInputStream(Qr.png(resource("reference-v1.txt"))));
        int side = symbol.getWidth();
        var image = new BufferedImage(side * 2, side, BufferedImage.TYPE_INT_RGB);
        var painter = image.createGraphics();
        try {
            painter.drawImage(symbol, 0, 0, null);
            painter.drawImage(symbol, side, 0, null);
        } finally {
            painter.dispose();
        }
        assertEquals("Inquadrare un solo QR leggibile",
                assertThrows(IOException.class, () -> Qr.readImage(image)).getMessage());
    }

    @Test
    void rejectsDuplicateUnknownAndInvalidAmounts() throws Exception {
        assertThrows(IOException.class, () -> Payload.parse(
                "{\"righe\":[],\"righe\":[]}".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IOException.class, () -> Payload.parse("{}{}".getBytes(StandardCharsets.UTF_8)));
        var data = (ObjectNode) Payload.parse(Files.readAllBytes(EXAMPLE));
        var row = (ObjectNode) data.at("/righe/0");
        row.put("debitoCentesimi", 12_345.0);
        assertThrows(IllegalArgumentException.class, () -> Wire.encode(data));
        row.put("debitoCentesimi", 12_345);
        row.put("creditoCentesimi", 123);
        assertThrows(IllegalArgumentException.class, () -> Wire.encode(data));
        row.remove("creditoCentesimi");
        data.put("saldoFinaleCentesimi", 123);
        assertThrows(IllegalArgumentException.class, () -> Wire.encode(data));
        data.put("saldoFinaleCentesimi", 12_345);
        data.put("iban", "IT00");
        assertThrows(IllegalArgumentException.class, () -> Wire.encode(data));
    }

    @Test
    @EnabledIfSystemProperty(named = "f24q.template", matches = ".*\\S.*")
    void pdfDemoFrontHasBothCopiesAndBackQrContainsFullData() throws Exception {
        JsonNode data = Payload.parse(Files.readAllBytes(EXAMPLE));
        String wire = Wire.encode(data);
        byte[] pdf = PdfDemo.render(data, wire);
        try (var document = Loader.loadPDF(pdf)) {
            assertEquals(2, document.getNumberOfPages());
            var stripper = new PDFTextStripper();
            stripper.setEndPage(1);
            String text = stripper.getText(document);
            assertEquals(2, text.split("DEMO F24Q - NON PAGABILE", -1).length - 1);
            assertEquals(2, text.split("3918", -1).length - 1);
        }
        assertEquals(wire, PdfDemo.readBack(pdf));
    }

    @Test
    void cliConvertsAndFailsBeforeCreatingOrOverwritingOutput() throws Exception {
        var out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        Path qr = work.resolve("result.png");
        Path json = work.resolve("result.json");
        assertEquals(0, Main.run(new String[]{"convert", "json", EXAMPLE.toString(),
                "qr-png", qr.toString()}, out, out));
        assertEquals(0, Main.run(new String[]{"convert", "qr-png", qr.toString(),
                "json", json.toString()}, out, out));
        assertEquals(Payload.parse(Files.readAllBytes(EXAMPLE)), Payload.parse(Files.readAllBytes(json)));
        byte[] original = Files.readAllBytes(json);
        assertEquals(2, Main.run(new String[]{"convert", "qr-png", qr.toString(),
                "json", json.toString()}, out, out));
        assertArrayEquals(original, Files.readAllBytes(json));
        Path blocked = work.resolve("official");
        assertEquals(2, Main.run(new String[]{"convert", "qr-png", qr.toString(),
                "f24a0-contribuente", blocked.toString()}, out, out));
        assertFalse(Files.exists(blocked));
    }

    private static String resource(String name) throws IOException {
        String text = new String(resourceBytes(name), StandardCharsets.US_ASCII);
        return text.substring(0, text.length() - 1);
    }

    private static byte[] resourceBytes(String name) throws IOException {
        try (var input = ConversionTest.class.getResourceAsStream(name)) {
            assertNotNull(input);
            return input.readAllBytes();
        }
    }
}
