package it.f24q;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static it.f24q.Telematic.*;

public final class Main {
    private static final int MAX_INPUT = 16 * 1024 * 1024;
    private static final String VERSION = "1.0.0";
    private static final Map<String, String> USAGE = Map.ofEntries(
            Map.entry("formats", "formats"),
            Map.entry("inspect", "inspect <file> [--map file.json]"),
            Map.entry("inspect-cbi", "inspect-cbi <file> [--fiscal]"),
            Map.entry("validate", "validate <formato|auto> <file> [--fiscal] [--map file.json]"),
            Map.entry("convert", "convert <formato-in> <input> <formato-out> <output> [--context file.json] [--map file.json]"),
            Map.entry("extract", "extract <formato|auto> <input> <indice 1..N> <formato-out> <output> [--context file.json]"),
            Map.entry("batch", "batch <formato|auto> <input> <directory-nuova> [--solo-qr] [--partial] [--map file.json]"),
            Map.entry("compare", "compare <formato|auto> <file> <formato|auto> <file> [--map file.json]"),
            Map.entry("context", "context <formato|auto> <file> <output-local.json> [--map file.json]"),
            Map.entry("check-report", "check-report record <formato> <fornitura> <versione> <passed|failed|not-run> <output> [--evidence file]\n"
                    + "check-report verify <record.json> <fornitura> [--evidence file]"),
            Map.entry("inspect-sx", "inspect-sx <qr-text-input> <json-output>")
    );
    private static final String LEGEND = """
            Stati: implemented = adapter disponibile; locally-validated = verificato in F24Q;
            externally-validated = esito ufficiale attestato; experimental-historical = specifica storica;
            blocked = formato indisponibile. 'sample-passed' indica un campione del profilo superato,
            'not-run' indica controllo esterno del profilo non eseguito.
            """.strip();

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        int result = run(args, System.out, System.err);
        if (result != 0) {
            System.exit(result);
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        boolean machine = List.of(args).contains("--json");
        try {
            var parsed = Arguments.parse(args);
            if (parsed.items().isEmpty() || parsed.help()) {
                help(parsed.items().isEmpty() ? "" : parsed.items().get(0), out, machine);
                return 0;
            }
            return execute(parsed, out, machine);
        } catch (ConversionError failure) {
            if (machine && failure.report != null) {
                err.println(issue(failure.code, failure.field, failure.getMessage())
                        .set("reportImportazione", failure.report).toString());
            } else {
                problem(err, machine, failure.code, failure.field, failure.getMessage());
                if (failure.report != null) {
                    err.println(failure.report);
                }
            }
        } catch (JsonProcessingException failure) {
            problem(err, machine, "INVALID_JSON", "file", "JSON non valido o oltre i limiti");
        } catch (java.nio.file.FileAlreadyExistsException failure) {
            problem(err, machine, "OUTPUT_EXISTS", "output", "Il file di destinazione esiste");
        } catch (IOException failure) {
            problem(err, machine, "IO_ERROR", "file", "Lettura, verifica o scrittura del file fallita");
        } catch (ArithmeticException failure) {
            problem(err, machine, "OVERFLOW", "importi", "Somma degli importi oltre limite");
        } catch (IllegalArgumentException failure) {
            problem(err, machine, "INVALID_DATA", "documento", clean(failure.getMessage()));
        }
        return 2;
    }

    private static int execute(Arguments args, PrintStream out, boolean json) throws IOException {
        var values = args.items();
        String command = values.get(0);
        switch (command) {
            case "formats" -> {
                args.expect(1);
                if (json) {
                    print(out, Payload.JSON.valueToTree(Formats.catalogue()));
                } else {
                    Formats.catalogue().forEach(spec -> out.printf("%-26s %-25s %s%n",
                            spec.id(), spec.state(), spec.limitations()));
                    out.println(LEGEND);
                }
            }
            case "inspect", "validate" -> {
                boolean validate = command.equals("validate");
                args.expect(validate ? 3 : 2, validate ? Set.of("--map", "--fiscal") : Set.of("--map"));
                Selection selected = open(validate ? values.get(1) : "auto",
                        values.get(validate ? 2 : 1), options(args, "--map"));
                if (args.flags().contains("--fiscal")) {
                    selected.data().delegations().forEach(FiscalChecks::validate);
                }
                var result = summary(selected);
                if (args.flags().contains("--fiscal")) {
                    result.put("controlloFiscaleFormale", true);
                }
                report(out, json, result, selected.format().spec().id() + " · "
                        + selected.data().delegations().size() + " deleghe");
            }
            case "inspect-cbi" -> {
                args.expect(2, Set.of("--fiscal"));
                var result = CbiInspection.inspect(read(Path.of(values.get(1)), new CbiF24().spec().maxBytes()),
                        args.flags().contains("--fiscal"));
                print(out, result);
                return result.path("contenitore").path("stato").asText().equals("riconosciuto") ? 0 : 3;
            }
            case "convert", "extract" -> {
                boolean extract = command.equals("extract");
                args.expect(extract ? 6 : 5, Set.of("--context", "--map"));
                int to = extract ? 4 : 3;
                var target = Formats.byId(values.get(to));
                var selected = open(values.get(1), values.get(2), options(args, "--map"));
                List<JsonNode> documents = selected.data().delegations();
                ObjectNode context = options(args, "--context");
                if (extract) {
                    int index = parseIndex(values.get(3), documents.size());
                    documents = List.of(documents.get(index - 1));
                } else if (context.isEmpty() && !args.options().containsKey("--context")
                        && selected.format().spec().id().equals(target.spec().id())
                        && target.spec().state().equals("experimental-historical")) {
                    context = selected.data().context();
                }
                if (!context.isEmpty() && !target.spec().state().equals("experimental-historical")) {
                    throw error("UNSUPPORTED_CONTEXT", "contesto", "La destinazione non prevede opzioni di tracciato");
                }
                byte[] encoded = Formats.to(target, new Conversion(documents, context, List.of()));
                writeNew(Path.of(values.get(to + 1)), encoded);
                var result = summary(selected).put("formatoDestinazione", target.spec().id())
                        .put("delegheConvertite", documents.size());
                var warnings = result.withArray("avvisi");
                if (selected.data().context().has("formato") && context != selected.data().context()) {
                    warnings.add("Il contesto della fornitura resta nel file di origine; estrazione locale disponibile con context");
                } else if (selected.data().context().has("reportImportazione")) {
                    result.set("reportImportazione", selected.data().context().get("reportImportazione"));
                }
                if (target.spec().state().equals("experimental-historical")) {
                    warnings.add("Output storico per prova locale, senza convalida esterna");
                    if (documents.stream().anyMatch(document -> document.has("provenienza"))) {
                        warnings.add("Il metadato provenienza resta nel documento F24Q");
                    }
                }
                report(out, json, result, "Convertite " + documents.size() + " deleghe in " + target.spec().id());
            }
            case "batch" -> {
                args.expect(4, Set.of("--solo-qr", "--partial", "--map"));
                boolean partial = args.flags().contains("--partial");
                var selected = open(values.get(1), values.get(2), options(args, "--map"), partial);
                var data = selected.data();
                var report = F24Q.esportaDocumenti(new F24Q.Documenti(data.delegations(), data.context(), data.warnings()),
                        Path.of(values.get(3)), partial, args.flags().contains("--solo-qr"));
                report(out, json, (ObjectNode) report, "Manifest salvato nella directory di destinazione");
                return report.path("fallite").asInt() == 0 ? 0 : 3;
            }
            case "compare" -> {
                args.expect(5, Set.of("--map"));
                var mapping = options(args, "--map");
                var first = open(values.get(1), values.get(2), mapping);
                var second = open(values.get(3), values.get(4), mapping);
                var differences = compare(first.data(), second.data());
                var result = obj().put("coincidono", differences.isEmpty());
                result.set("differenze", Payload.JSON.valueToTree(differences));
                if (json) {
                    print(out, result);
                } else {
                    out.println(differences.isEmpty() ? "Dati fiscali coincidenti" : "Differenze: " + String.join(", ", differences));
                }
                return differences.isEmpty() ? 0 : 3;
            }
            case "context" -> {
                args.expect(4, Set.of("--map"));
                var selected = open(values.get(1), values.get(2), options(args, "--map"));
                if (selected.data().context().isEmpty()) {
                    throw error("NO_CONTEXT", "contesto", "Il formato di origine non espone un contesto separato");
                }
                writeNew(Path.of(values.get(3)), Formats.json(selected.data().context()));
                report(out, json, summary(selected), "Contesto estratto in un file locale");
            }
            case "inspect-sx" -> {
                args.expect(3);
                String capture = Formats.qrText(read(Path.of(values.get(1)), Wire.MAX_TEXT + 2));
                writeNew(Path.of(values.get(2)), Formats.json(Wire.inspectStress(capture)));
                report(out, json, obj().put("formato", "F24QSX"), "Dati sintetici SX estratti");
            }
            case "check-report" -> checkReport(args, out, json);
            default -> throw error("BAD_USAGE", "comando", "Comando sconosciuto. Consultare --help");
        }
        return 0;
    }

    private static void checkReport(Arguments args, PrintStream out, boolean json) throws IOException {
        var values = args.items();
        boolean record = values.size() > 1 && values.get(1).equals("record");
        args.expect(record ? 7 : 4, Set.of("--evidence"));
        byte[] evidence = args.options().containsKey("--evidence")
                ? read(Path.of(args.options().get("--evidence")), MAX_INPUT) : null;
        if (record) {
            var result = OfficialReport.record(values.get(2), read(Path.of(values.get(3)), MAX_INPUT),
                    values.get(4), values.get(5), evidence);
            writeNew(Path.of(values.get(6)), Formats.json(result));
            report(out, json, result, "Esito dichiarato registrato con gli hash dei file");
        } else if (values.get(1).equals("verify")) {
            var result = OfficialReport.verify(Formats.parse(read(Path.of(values.get(2)), Payload.MAX_JSON)),
                    read(Path.of(values.get(3)), MAX_INPUT), evidence);
            report(out, json, result, "Hash corrispondenti. Esito del validatore dichiarato manualmente");
        } else {
            throw error("BAD_USAGE", "check-report", "Atteso record oppure verify");
        }
    }

    private static List<String> compare(Conversion first, Conversion second) {
        var differences = new ArrayList<String>();
        if (first.delegations().size() != second.delegations().size()) {
            differences.add("numeroDeleghe");
            return differences;
        }
        for (int i = 0; i < first.delegations().size(); i++) {
            String prefix = "deleghe[" + (i + 1) + "]";
            for (String path : Telematic.differences(fiscal(first.delegations().get(i)),
                    fiscal(second.delegations().get(i)))) {
                differences.add(prefix + path.substring(1));
            }
        }
        return differences;
    }

    private static int parseIndex(String value, int count) {
        try {
            int index = Integer.parseInt(value);
            if (index > 0 && index <= count) {
                return index;
            }
        } catch (NumberFormatException ignored) {
            // Nessun valore fornito viene incluso nell'errore.
        }
        throw error("INVALID_INDEX", "indice", "Indice delega fuori intervallo");
    }

    private static ObjectNode options(Arguments args, String key) throws IOException {
        String value = args.options().get(key);
        if (value == null) {
            return obj();
        }
        JsonNode node = Formats.parse(read(Path.of(value), MAX_INPUT));
        if (!(node instanceof ObjectNode object)) {
            throw error("INVALID_CONTEXT", "configurazione", "Atteso un oggetto JSON");
        }
        return object;
    }

    private static Selection open(String id, String name, ObjectNode options) throws IOException {
        return open(id, name, options, false);
    }

    private static Selection open(String id, String name, ObjectNode options, boolean partial) throws IOException {
        boolean automatic = id.equals("auto");
        FormatAdapter adapter = automatic ? null : Formats.byId(id);
        byte[] bytes = read(Path.of(name), automatic ? MAX_INPUT : adapter.spec().maxBytes());
        if (automatic) {
            adapter = Formats.detect(bytes);
        }
        if (!adapter.spec().id().equals("pdf-acroform")) {
            options = obj();
        }
        if (partial && adapter.spec().id().equals("json-batch")) {
            return new Selection(adapter, adapter.read(bytes));
        }
        return new Selection(adapter, Formats.from(adapter, bytes, options));
    }

    private static ObjectNode summary(Selection picked) {
        var format = picked.format().spec();
        var result = obj().put("formato", format.id()).put("versione", format.version())
                .put("stato", format.state()).put("verificaEsterna", format.externalCheck())
                .put("numeroDeleghe", picked.data().delegations().size());
        result.set("avvisi", Payload.JSON.valueToTree(picked.data().warnings()));
        if (picked.data().context().has("reportImportazione")) {
            result.set("reportImportazione", picked.data().context().get("reportImportazione"));
        }
        return result;
    }

    private static void report(PrintStream out, boolean json, ObjectNode result, String message) throws IOException {
        if (json) {
            print(out, result);
        } else {
            out.println(message);
            result.path("avvisi").forEach(value -> out.println(value.asText()));
            if (result.has("reportImportazione")) {
                print(out, result.get("reportImportazione"));
            }
        }
    }

    private static void print(PrintStream out, JsonNode node) throws IOException {
        out.println(new String(Formats.json(node), StandardCharsets.UTF_8));
    }

    private static void problem(PrintStream out, boolean json, String code, String field, String message) {
        if (json) {
            out.println(issue(code, field, message));
        } else {
            out.println("Errore " + code + " [" + clean(field) + "] " + clean(message));
        }
    }

    private static ObjectNode issue(String code, String field, String message) {
        return obj().put("ok", false).put("codice", code).put("campo", clean(field))
                .put("messaggio", clean(message));
    }

    private static String clean(String text) {
        return text == null ? "" : text.replaceAll("[\\p{Cc}]", " ");
    }

    private static void help(String command, PrintStream out, boolean json) throws IOException {
        if (!command.isEmpty() && !USAGE.containsKey(command)) {
            throw error("BAD_USAGE", "comando", "Comando sconosciuto");
        }
        List<String> commands = command.isEmpty() ? USAGE.values().stream().sorted().toList()
                : List.of(USAGE.get(command));
        if (json) {
            var details = obj().put("versione", VERSION).put("opzioneComuni", "--json, --help");
            details.set("comandi", Payload.JSON.valueToTree(commands));
            print(out, details);
        } else {
            out.println("F24Q " + VERSION);
            commands.forEach(out::println);
            out.println("Opzioni comuni: --json, --help");
        }
    }

    private static byte[] read(Path path, int maxBytes) throws IOException {
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(maxBytes + 1);
            if (bytes.length > maxBytes) {
                throw error("INPUT_LIMIT", "file", "File oltre il limite previsto");
            }
            return bytes;
        }
    }

    private static void writeNew(Path path, byte[] bytes) throws IOException {
        Path output = path.toAbsolutePath();
        Path parent = output.getParent();
        Path temporary = Files.getFileStore(parent).supportsFileAttributeView("posix")
                ? Files.createTempFile(parent, ".f24q-", ".tmp",
                        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
                : Files.createTempFile(parent, ".f24q-", ".tmp");
        try {
            Files.write(temporary, bytes);
            Files.move(temporary, output);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private record Selection(FormatAdapter format, Conversion data) {}

    private record Arguments(List<String> items, Map<String, String> options, Set<String> flags, boolean help) {
        static Arguments parse(String[] args) {
            var items = new ArrayList<String>();
            var options = new HashMap<String, String>();
            var flags = new java.util.HashSet<String>();
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--json", "--help", "--fiscal", "--partial", "--solo-qr" -> flags.add(arg);
                    case "--map", "--context", "--evidence" -> {
                        if (i + 1 == args.length || args[i + 1].startsWith("--") || options.containsKey(arg)) {
                            throw error("BAD_USAGE", arg, "Serve un solo file per questa opzione");
                        }
                        options.put(arg, args[++i]);
                    }
                    default -> {
                        if (arg.startsWith("--")) {
                            throw error("BAD_USAGE", "opzioni", "Opzione non riconosciuta");
                        }
                        items.add(arg);
                    }
                }
            }
            return new Arguments(items, options, flags, flags.contains("--help"));
        }

        void expect(int count) {
            expect(count, Set.of());
        }

        void expect(int count, Set<String> allowed) {
            if (items.size() != count || !allowed.containsAll(options.keySet())
                    || (flags.contains("--fiscal") && !allowed.contains("--fiscal"))
                    || (flags.contains("--partial") && !allowed.contains("--partial"))
                    || (flags.contains("--solo-qr") && !allowed.contains("--solo-qr"))) {
                throw error("BAD_USAGE", "comando", "Argomenti non validi. Consultare --help");
            }
        }
    }

    private Main() {}
}
