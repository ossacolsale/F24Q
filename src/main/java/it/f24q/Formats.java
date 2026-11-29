package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static it.f24q.Telematic.error;
import static it.f24q.Telematic.obj;

final class Formats {
    private static final int MAX_MEDIA = 16 * 1024 * 1024;
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
    private static final byte[] PDF = ascii("%PDF-");
    private static final List<FormatAdapter> ADAPTERS = List.of(
            simple("qr-text", "F24Q2 · lettura F24Q1", Wire.MAX_TEXT + 2,
                    has(ascii(Wire.PREFIX)).or(has(ascii(Wire.LEGACY_PREFIX))),
                    bytes -> Conversion.single(Wire.decode(qrText(bytes))),
                    input -> ascii(Wire.encode(input.single()) + "\n")),
            simple("qr-png", "F24Q2 / PNG · lettura F24Q1", MAX_MEDIA, has(PNG),
                    bytes -> Conversion.single(Wire.decode(Qr.readPng(bytes))),
                    input -> Qr.png(Wire.encode(input.single()))),
            simple("pdf-demo", "F24Q demo v1", MAX_MEDIA,
                    bytes -> has(PDF).test(bytes) && PdfDemo.recognizes(bytes), PdfDemo::importDemo,
                    input -> PdfDemo.render(input.single(), Wire.encode(input.single()))),
            new PdfAcroForm(),
            new PdfSemplificatoPiatto(),
            new PdfFlat(),
            new F24Xml(),
            simple("json", "F24Q v1", Payload.MAX_JSON, bytes -> initial(bytes) == '{',
                    bytes -> Conversion.single(Payload.parse(bytes)), input -> json(input.single())),
            simple("json-batch", "Array F24Q v1", MAX_MEDIA, bytes -> initial(bytes) == '[',
                    Formats::readArray, input -> json(Payload.JSON.valueToTree(input.delegations()))),
            new F24A0(false), new F24A0(true), new F24EP(), new CbiF24()
    );
    private static final Map<String, String> BLOCKED = Map.of(
            "f24a0-contribuente", "Compatibilità vigente e controllo Desktop Telematico da verificare",
            "f24a0-intermediario", "Compatibilità vigente e controllo Desktop Telematico da verificare",
            "cbi-f24", "Specifica applicabile e convalida di istituto da acquisire",
            "sister-xml", "Schema XML, esempio controllato e valida corrispondenza da acquisire",
            "f24-accise", "Campi specifici fuori dal modello QR v1",
            "f24-elide", "Elementi identificativi per rigo fuori dal modello QR v1",
            "f24ep", "Profilo generale non abilitato. Consultare f24ep-zero-2016",
            "f24-web", "Formato di scambio documentato da individuare"
    );

    static List<FormatSpec> catalogue() {
        return Stream.concat(ADAPTERS.stream().map(FormatAdapter::spec),
                        BLOCKED.entrySet().stream().map(entry -> new FormatSpec(entry.getKey(),
                                "da verificare", "blocked", "not-run", "nessuna", entry.getValue(), 0)))
                .sorted(java.util.Comparator.comparing(FormatSpec::id)).toList();
    }

    static FormatAdapter byId(String name) {
        for (FormatAdapter adapter : ADAPTERS) {
            if (adapter.spec().id().equals(name)) {
                return adapter;
            }
        }
        throw error(BLOCKED.containsKey(name) ? "FORMAT_BLOCKED" : "UNKNOWN_FORMAT", "formato",
                BLOCKED.getOrDefault(name, "Formato sconosciuto. Consultare formats"));
    }

    static FormatAdapter detect(byte[] input) {
        for (FormatAdapter adapter : ADAPTERS) {
            if (adapter.recognizes(input)) {
                return adapter;
            }
        }
        throw error("UNKNOWN_FORMAT", "file", "Formato non riconosciuto automaticamente");
    }

    static Conversion from(FormatAdapter adapter, byte[] bytes,
                           com.fasterxml.jackson.databind.node.ObjectNode options) throws IOException {
        if (bytes.length > adapter.spec().maxBytes()) {
            throw error("INPUT_LIMIT", "file", "File oltre il limite previsto per il formato");
        }
        var conversion = adapter.read(bytes, options);
        adapter.validate(conversion);
        return conversion;
    }

    static byte[] to(FormatAdapter adapter, Conversion data) throws IOException {
        adapter.validate(data);
        byte[] encoded = adapter.write(data);
        if (encoded.length > adapter.spec().maxBytes()) {
            throw error("OUTPUT_LIMIT", "file", "Output oltre il limite previsto per il formato");
        }
        return encoded;
    }

    static String qrText(byte[] bytes) throws IOException {
        return StandardCharsets.US_ASCII.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
                .replaceFirst("\\r?\\n\\z", "");
    }

    static byte[] json(JsonNode node) throws IOException {
        return Payload.JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(Payload.sorted(node));
    }

    static JsonNode parse(byte[] input) throws IOException {
        String utf8 = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(input)).toString();
        return Payload.JSON.readTree(utf8);
    }

    private static Conversion readArray(byte[] input) throws IOException {
        JsonNode data = parse(input);
        if (data == null || !data.isArray() || data.isEmpty()) {
            throw error("INVALID_BATCH", "deleghe", "Atteso un array JSON non vuoto di deleghe F24Q");
        }
        var documents = new java.util.ArrayList<JsonNode>();
        for (JsonNode document : data) {
            if (Payload.JSON.writeValueAsBytes(document).length > Payload.MAX_JSON) {
                throw error("INPUT_LIMIT", "deleghe", "Una delega supera il limite F24Q");
            }
            documents.add(document);
        }
        return new Conversion(documents, obj(), List.of());
    }

    private static Predicate<byte[]> has(byte[] prefix) {
        return input -> input.length >= prefix.length && java.util.Arrays.equals(
                input, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static int initial(byte[] bytes) {
        for (byte value : bytes) {
            if (value != ' ' && value != '\r' && value != '\n' && value != '\t') {
                return value;
            }
        }
        return -1;
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static FormatAdapter simple(String id, String version, int max,
                                        Predicate<byte[]> recognizes, Reader read, Writer write) {
        var spec = new FormatSpec(id, version, "locally-validated", "not-applicable",
                "import/export", "", max);
        return new FormatAdapter() {
            @Override public boolean recognizes(byte[] bytes) {
                return recognizes.test(bytes);
            }

            @Override public Conversion read(byte[] bytes) throws IOException {
                return read.read(bytes);
            }

            @Override public byte[] write(Conversion data) throws IOException {
                return write.write(data);
            }

            @Override public FormatSpec spec() {
                return spec;
            }
        };
    }

    @FunctionalInterface
    private interface Reader {
        Conversion read(byte[] input) throws IOException;
    }

    @FunctionalInterface
    private interface Writer {
        byte[] write(Conversion data) throws IOException;
    }

    private Formats() {}
}
