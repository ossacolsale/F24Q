package it.f24q;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

final class WireV2Test {
    private static final Path VECTORS = Path.of("src/test/resources/it/f24q");

    @Test
    void readsIndependentV1AndCborV2WithExactAmounts() throws Exception {
        var normal = Payload.parse(Files.readAllBytes(Path.of("examples/f24-semplificato.json")));
        var stress = Payload.parse(Files.readAllBytes(VECTORS.resolve("stress.json")));
        var exact = Payload.parse(Files.readAllBytes(VECTORS.resolve("exact-v2.json")));
        assertEquals(normal, Wire.decode(qr("reference-v1")));
        assertTrue(F24Q.differenze(normal, Wire.decode(qr("reference-v2"))).isEmpty());
        assertTrue(F24Q.differenze(stress, Wire.decode(qr("reference-v2-stress"))).isEmpty());
        var document = Wire.decode(qr("reference-v2-exact"));
        assertTrue(F24Q.differenze(exact, document).isEmpty());
        assertEquals(Long.MAX_VALUE, document.at("/righe/0/debitoCentesimi").longValue());
        assertEquals("000012345678901234", document.path("identificativoOperazione").textValue());
        assertTrue(Wire.encode(exact).startsWith("F24Q2:"));
        assertTrue(F24Q.differenze(exact, Wire.decode(Wire.encode(exact))).isEmpty());
    }

    @Test
    void rejectsNonCanonicalCbor() {
        for (String value : new String[]{
                "a200f400f5", "a2010100f4", "a1001801", "bf00f4ff", "c001",
                "1b8000000000000000", "a000", "a118346161", "a10061ff", "9b7fffffffffffffff"
        }) {
            assertThrows(IOException.class, () -> Cbor.decode(HexFormat.of().parseHex(value)), value);
        }
    }

    @Test
    void rejectsPackagedInvalidWireVectors() {
        for (String caseName : new String[]{"crc", "duplicato", "limite"}) {
            assertThrows(IOException.class, () -> Wire.decode(qr("invalid-v2-" + caseName)), caseName);
        }
    }

    @Test
    void countsUnicodeScalarsAsUtf8InTheLogicalJsonLimit() throws Exception {
        var expected = (com.fasterxml.jackson.databind.node.ObjectNode)
                Payload.parse(Files.readAllBytes(Path.of("examples/f24-semplificato.json")));
        var addresses = expected.putObject("indirizzi");
        var address = addresses.putObject("sedeLegale");
        for (String field : new String[]{"via", "dettaglio", "comune", "provincia", "cap", "paese"}) {
            address.put(field, "😀".repeat(512));
        }
        addresses.set("residenza", address.deepCopy());
        var actual = Wire.decode(qr("reference-v2-unicode"));
        assertEquals(expected, actual);
        assertEquals(expected, Wire.decode(Wire.encode(expected)));
        assertEquals(expected, Payload.parse(Formats.json(actual)));

        addresses.set("domicilioFiscale", address.deepCopy());
        assertThrows(IOException.class, () -> Wire.encode(expected));
    }

    private static String qr(String name) throws IOException {
        return Formats.qrText(Files.readAllBytes(VECTORS.resolve(name + ".txt")));
    }
}
