package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** API Java per conversioni locali F24Q. Gli identificativi di formato coincidono con quelli della CLI. */
public final class F24Q {
    /** Una fornitura letta e validata, con contesto di canale separato dai dati fiscali. */
    public record Documenti(List<JsonNode> deleghe, ObjectNode contesto, List<String> avvisi) {
        public Documenti {
            deleghe = deleghe.stream().map(node -> (JsonNode) node.deepCopy()).toList();
            contesto = contesto.deepCopy();
            avvisi = List.copyOf(avvisi);
        }

        @Override public List<JsonNode> deleghe() {
            return deleghe.stream().map(node -> (JsonNode) node.deepCopy()).toList();
        }

        @Override public ObjectNode contesto() {
            return contesto.deepCopy();
        }

        @Override public String toString() {
            return "Documenti[deleghe=" + deleghe.size() + ", avvisi=" + avvisi.size() + "]";
        }

        private Conversion conversion() {
            return new Conversion(deleghe, contesto, avvisi);
        }
    }

    /** Importa un file. Usare "auto" per il riconoscimento e null per l'assenza di mappa PDF. */
    public static Documenti leggi(String formato, byte[] file, ObjectNode mappa) throws IOException {
        if (file.length > 16 * 1024 * 1024) throw new IOException("File oltre il limite F24Q");
        var adapter = formato.equals("auto") ? Formats.detect(file) : Formats.byId(formato);
        var data = Formats.from(adapter, file, mappa == null ? Telematic.obj() : mappa);
        return new Documenti(data.delegations(), data.context(), data.warnings());
    }

    /** Esporta le deleghe nel formato richiesto. Il contesto deve appartenere al formato destinazione. */
    public static byte[] scrivi(String formato, Documenti documenti) throws IOException {
        return Formats.to(Formats.byId(formato), documenti.conversion());
    }

    /** Confronta i dati fiscali preservando l'ordine delle deleghe, con percorsi delle differenze. */
    public static List<String> differenze(JsonNode atteso, JsonNode ottenuto) {
        return List.copyOf(Telematic.differences(atteso, ottenuto));
    }

    /**
     * Crea la directory di output con manifest e una coppia PNG/PDF per delega.
     * In modalità rigorosa qualsiasi errore di conversione annulla l'intero lotto.
     */
    public static JsonNode esportaDocumenti(Documenti documenti, Path destinazione, boolean parziale)
            throws IOException {
        var output = destinazione.toAbsolutePath().normalize();
        if (Files.exists(output)) throw new java.nio.file.FileAlreadyExistsException(output.toString());
        Path staging = Files.createTempDirectory(output.getParent(), ".f24q-");
        var report = Telematic.obj().put("modalita", parziale ? "parziale" : "rigorosa");
        var entries = report.putArray("deleghe");
        int successes = 0;
        try {
            for (var delegation : documenti.deleghe()) {
                int index = entries.size() + 1;
                String name = String.format(java.util.Locale.ROOT, "delega-%04d", index);
                var entry = entries.addObject().put("indice", index);
                byte[] png;
                byte[] pdf;
                try {
                    Payload.validate(delegation);
                    String text = Wire.encode(delegation);
                    png = Qr.png(text);
                    pdf = PdfDemo.render(delegation, text);
                } catch (IllegalArgumentException | IOException failure) {
                    String message = "Delega " + index + ": " + failure.getMessage();
                    if (!parziale) throw new IOException(message, failure);
                    entry.put("errore", message);
                    continue;
                }
                writePrivate(staging.resolve(name + ".png"), png);
                writePrivate(staging.resolve(name + ".pdf"), pdf);
                entry.put("qr", name + ".png").put("pdf", name + ".pdf");
                successes++;
            }
            report.put("riuscite", successes).put("fallite", entries.size() - successes);
            writePrivate(staging.resolve("manifest.json"), Formats.json(report));
            Files.move(staging, output);
            return report;
        } finally {
            if (Files.exists(staging)) {
                try (var files = Files.newDirectoryStream(staging)) {
                    for (Path file : files) Files.deleteIfExists(file);
                }
                Files.deleteIfExists(staging);
            }
        }
    }

    private static void writePrivate(Path path, byte[] bytes) throws IOException {
        if (Files.getFileStore(path.getParent()).supportsFileAttributeView("posix")) {
            var mode = java.nio.file.attribute.PosixFilePermissions.fromString("rw-------");
            Files.createFile(path, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(mode));
        } else {
            Files.createFile(path);
        }
        Files.write(path, bytes);
    }

    private F24Q() {}
}
