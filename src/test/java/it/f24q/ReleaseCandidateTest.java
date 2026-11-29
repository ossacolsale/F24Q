package it.f24q;

import org.apache.pdfbox.Loader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class ReleaseCandidateTest {
    @TempDir Path work;

    @Test void xmlKeepsEveryV1ValueAcrossQrAndRejectsExternalEntities() throws Exception {
        var input = Payload.parse(Files.readAllBytes(Path.of("src/test/resources/it/f24q/stress.json"))).deepCopy();
        var data = (com.fasterxml.jackson.databind.node.ObjectNode) input;
        data.withObjectProperty("provenienza").put("nota", "Spazi  accènti 😀 \ufffe");
        ((com.fasterxml.jackson.databind.node.ObjectNode) data.withArray("righe").get(0))
                .put("ravv", false).put("detrazioneCentesimi", 0);
        var documents = new F24Q.Documenti(List.of(data), Telematic.obj(), List.of());
        var xml = F24Q.scrivi("xml", documents);
        var decoded = F24Q.leggi("auto", xml, null);
        assertArrayEquals(Formats.json(data), Formats.json(decoded.deleghe().get(0)));
        var qr = F24Q.scrivi("qr-text", decoded);
        assertArrayEquals(xml, F24Q.scrivi("xml", F24Q.leggi("qr-text", qr, null)));
        String text = new String(xml, StandardCharsets.UTF_8);
        String hostile = text.replaceFirst("<f24q", "<!DOCTYPE f24q [<!ENTITY ex SYSTEM \"file:///etc/passwd\">]><f24q");
        assertThrows(ConversionError.class, () -> F24Q.leggi("xml", hostile.getBytes(StandardCharsets.UTF_8), null));
        String duplicate = text.replace("</schemaVersion>", "</schemaVersion><schemaVersion>1</schemaVersion>");
        assertThrows(ConversionError.class, () -> F24Q.leggi("xml", duplicate.getBytes(StandardCharsets.UTF_8), null));
    }

    @Test
    @EnabledIfSystemProperty(named = "f24q.template", matches = ".*\\S.*")
    void strictBatchRollsBackAndPartialBatchIdentifiesInvalidDelegation() throws Exception {
        var valid = Payload.parse(Files.readAllBytes(Path.of("examples/f24a0-contribuente.json")));
        var invalid = ((com.fasterxml.jackson.databind.node.ObjectNode) valid).deepCopy().put("saldoFinaleCentesimi", 0);
        var batch = new F24Q.Documenti(List.of(valid, invalid, valid), Telematic.obj(), List.of());
        assertThrows(IOException.class, () -> F24Q.esportaDocumenti(batch, work.resolve("strict"), false));
        assertFalse(Files.exists(work.resolve("strict")));
        var output = work.resolve("partial");
        var manifest = F24Q.esportaDocumenti(batch, output, true);
        assertEquals(2, manifest.path("riuscite").asInt());
        assertTrue(manifest.at("/deleghe/1/errore").isTextual());
        assertFalse(Files.exists(output.resolve("delega-0002.pdf")));
        assertTrue(Files.exists(output.resolve("delega-0003.pdf")));
        var qr = F24Q.leggi("auto", Files.readAllBytes(output.resolve("delega-0001.png")), null);
        assertTrue(F24Q.differenze(valid, qr.deleghe().get(0)).isEmpty());
    }

    @Test
    @EnabledIfSystemProperty(named = "f24q.genzanoFixture", matches = ".+")
    void defaultGenzanoMappingRecoversTenRowsAndRejectsDivergentAppearances() throws Exception {
        byte[] bytes = Files.readAllBytes(Path.of(System.getProperty("f24q.genzanoFixture")));
        var data = F24Q.leggi("auto", bytes, null);
        var expected = Payload.parse(Files.readAllBytes(Path.of("examples/f24-semplificato-10.json")));
        assertTrue(F24Q.differenze(expected, data.deleghe().get(0)).isEmpty());
        assertEquals(10, data.deleghe().get(0).path("righe").size());
        var qr = F24Q.leggi("qr-text", F24Q.scrivi("qr-text", data), null);
        var stream = F24Q.scrivi("f24a0-contribuente-2015", qr);
        assertTrue(F24Q.differenze(expected,
                F24Q.leggi("f24a0-contribuente-2015", stream, null).deleghe().get(0)).isEmpty());
        try (var document = Loader.loadPDF(bytes); var output = new ByteArrayOutputStream()) {
            var field = document.getDocumentCatalog().getAcroForm(null).getField("mp.debver.0");
            field.getWidgets().get(1).setAppearance(null);
            document.save(output);
            assertEquals("mp.debver.0", assertThrows(ConversionError.class,
                    () -> F24Q.leggi("pdf-acroform", output.toByteArray(), null)).field);
        }
    }
}
