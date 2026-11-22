package it.f24q;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class Main {
    private static final int MAX_MEDIA = 16 * 1024 * 1024;
    private static final Map<String, String> PENDING = Map.of(
            "f24a0-contribuente", "specifiche applicabili e convalida Desktop Telematico",
            "f24a0-intermediario", "specifiche applicabili e convalida Desktop Telematico",
            "cbi-f24", "specifica applicabile e convalida di istituto",
            "sister-xml", "specifica XML del servizio e file di riferimento",
            "f24-accise", "specifica applicabile e convalida della variante",
            "f24-elide", "specifica applicabile e convalida della variante",
            "f24ep", "specifica applicabile e convalida della variante",
            "f24-web", "formato di scambio documentato",
            "pdf-f24", "convalida dell'import di modelli compilati da terzi"
    );

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        int result = run(args, System.out, System.err);
        if (result != 0) {
            System.exit(result);
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            if (args.length == 0 || (args.length == 1 && args[0].equals("--help"))) {
                out.println("""
                        F24Q 1.0.0-rc.1
                        formats
                        convert <formato-input> <file-input> <formato-output> <file-output>
                        inspect-sx <qr-text-input> <json-output>
                        """.stripTrailing());
            } else if (args.length == 1 && args[0].equals("formats")) {
                out.println("Import ed export: qr-text, qr-png, pdf-demo, json (dati F24Q)");
                PENDING.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
                        out.println(entry.getKey() + " — in attesa di " + entry.getValue()));
            } else if (args.length == 5 && args[0].equals("convert")) {
                convert(args[1], Path.of(args[2]), args[3], Path.of(args[4]));
            } else if (args.length == 3 && args[0].equals("inspect-sx")) {
                JsonNode data = Wire.inspectStress(readText(Path.of(args[1])));
                writeNew(Path.of(args[2]), json(data));
            } else {
                throw new IllegalArgumentException("Uso non valido. Consulta --help");
            }
            return 0;
        } catch (JsonProcessingException error) {
            // I messaggi Jackson possono riportare dati del contribuente.
            err.println("Errore: JSON non valido o oltre i limiti del protocollo");
        } catch (IOException | IllegalArgumentException error) {
            err.println("Errore: " + error.getMessage());
        }
        return 2;
    }

    private static void convert(String from, Path source, String to, Path target) throws IOException {
        checkFormat(from);
        checkFormat(to);
        JsonNode data = switch (from) {
            case "qr-text" -> Wire.decode(readText(source));
            case "qr-png" -> Wire.decode(Qr.readPng(read(source, MAX_MEDIA)));
            case "pdf-demo" -> Wire.decode(PdfDemo.readBack(read(source, MAX_MEDIA)));
            case "json" -> Payload.parse(read(source, Payload.MAX_JSON));
            default -> throw new IllegalArgumentException("Formato di input non riconosciuto");
        };
        Payload.validate(data);
        byte[] output = switch (to) {
            case "qr-text" -> (Wire.encode(data) + "\n").getBytes(StandardCharsets.US_ASCII);
            case "qr-png" -> Qr.png(Wire.encode(data));
            case "pdf-demo" -> PdfDemo.render(data, Wire.encode(data));
            case "json" -> json(data);
            default -> throw new IllegalArgumentException("Formato di output non riconosciuto");
        };
        writeNew(target, output);
    }

    private static void checkFormat(String format) {
        if (PENDING.containsKey(format)) {
            throw new IllegalArgumentException(format + " non disponibile: " + PENDING.get(format));
        }
        if (!switch (format) {
            case "qr-text", "qr-png", "pdf-demo", "json" -> true;
            default -> false;
        }) {
            throw new IllegalArgumentException("Formato non riconosciuto. Consulta formats");
        }
    }

    private static byte[] json(JsonNode data) throws IOException {
        return Payload.JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(Payload.sorted(data));
    }

    private static String readText(Path path) throws IOException {
        return StandardCharsets.US_ASCII.newDecoder()
                .decode(ByteBuffer.wrap(read(path, Wire.MAX_TEXT + 2))).toString()
                .replaceFirst("\\r?\\n\\z", "");
    }

    private static byte[] read(Path path, int maxBytes) throws IOException {
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(maxBytes + 1);
            if (bytes.length > maxBytes) {
                throw new IOException("File di input oltre il limite previsto");
            }
            return bytes;
        }
    }

    private static void writeNew(Path path, byte[] bytes) throws IOException {
        Path output = path.toAbsolutePath();
        Path temporary = Files.createTempFile(output.getParent(), ".f24q-", ".tmp");
        try {
            Files.write(temporary, bytes);
            Files.move(temporary, output);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private Main() {}
}
