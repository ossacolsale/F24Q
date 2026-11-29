package it.f24q;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class F24EPTest {
    private static final String FORMAT = "f24ep-zero-2016";
    private static final Path GOLDEN = Path.of("src/test/resources/it/f24q/f24ep-2016-golden.f24");

    @Test
    void independentGoldenFileSurvivesQrWithSeparateContext() throws Exception {
        byte[] golden = Files.readAllBytes(GOLDEN);
        var decoded = F24Q.leggi("auto", golden, null);
        var expected = example();
        assertTrue(F24Q.differenze(expected, decoded.deleghe().get(0)).isEmpty());
        assertEquals("ente@example.invalid", decoded.contesto().at("/gruppi/0/emailEnte").asText());
        var qr = F24Q.scrivi("qr-text", decoded);
        var fiscal = F24Q.leggi("qr-text", qr, null);
        assertTrue(fiscal.contesto().isEmpty());
        assertTrue(F24Q.differenze(expected, fiscal.deleghe().get(0)).isEmpty());
        var reconstructed = new F24Q.Documenti(fiscal.deleghe(), decoded.contesto(), List.of());
        assertArrayEquals(golden, F24Q.scrivi(FORMAT, reconstructed));
    }

    @Test
    void cumulativeGroupsAndDifferentCreditSectionsPreserveOrder() throws Exception {
        var first = example();
        var second = first.deepCopy().put("dataVersamento", "2026-12-17");
        ((ObjectNode) second.withArray("righe").get(1)).put("sezione", "RG")
                .put("codiceTributo", "153E").put("codiceEnte", "01");
        var third = second.deepCopy();
        var tari = (ObjectNode) third.withArray("righe").get(0);
        tari.remove(List.of("acconto", "saldo", "immobVariati"));
        tari.put("codiceTributo", "365E").put("ravv", true).put("rateazioneMeseRif", "0103");
        ((ObjectNode) third.withArray("righe").get(1)).put("sezione", "EL")
                .put("codiceTributo", "154E").put("codiceEnte", "H501");
        var context = context();
        context.withArray("gruppi").addObject().put("emailEnte", "ente@example.invalid").put("numeroDeleghe", 2);
        var documents = new F24Q.Documenti(List.of(first, second, third), context, List.of());
        var output = F24Q.scrivi(FORMAT, documents);
        var restored = F24Q.leggi(FORMAT, output, null);
        assertEquals(List.of("155E", "153E", "154E"), restored.deleghe().stream()
                .map(doc -> doc.at("/righe/1/codiceTributo").asText()).toList());
        assertEquals(2, restored.contesto().at("/gruppi/1/numeroDeleghe").intValue());
        assertTrue(F24Q.differenze(third, restored.deleghe().get(2)).isEmpty());
        assertArrayEquals(output, F24Q.scrivi(FORMAT, restored));
    }

    @Test
    void rejectsMissingContextAndUnrepresentableData() throws Exception {
        var withoutContext = new F24Q.Documenti(List.of(example()), Telematic.obj(), List.of());
        assertEquals("MISSING_FIELD", assertThrows(ConversionError.class,
                () -> F24Q.scrivi(FORMAT, withoutContext)).code);
        var withDeduction = example();
        ((ObjectNode) withDeduction.withArray("righe").get(0)).put("detrazioneCentesimi", 0);
        var input = new F24Q.Documenti(List.of(withDeduction), context(), List.of());
        assertEquals("UNREPRESENTABLE", assertThrows(ConversionError.class,
                () -> F24Q.scrivi(FORMAT, input)).code);

        byte[] modified = Files.readAllBytes(GOLDEN);
        modified[1900 + 1780] = 'I'; // Parte di un conto di addebito fuori profilo.
        assertEquals("UNREPRESENTABLE", assertThrows(ConversionError.class,
                () -> F24Q.leggi(FORMAT, modified, null)).code);
    }

    private static ObjectNode example() throws Exception {
        return (ObjectNode) Payload.parse(Files.readAllBytes(Path.of("examples/f24ep-imu-zero.json")));
    }

    private static ObjectNode context() throws Exception {
        return (ObjectNode) Formats.parse(Files.readAllBytes(Path.of("examples/f24ep-imu-zero-contesto.json")));
    }
}
