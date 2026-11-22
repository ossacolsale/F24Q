package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Telematic {
    static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("ddMMuuuu")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-uuuu")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);
    static final List<String> FLAGS = List.of("ravv", "immobVariati", "acconto", "saldo");

    static ObjectNode obj() {
        return Payload.JSON.createObjectNode();
    }

    static void fields(JsonNode node, String path, String... keys) {
        if (node == null || !node.isObject()) {
            throw error("INVALID_CONTEXT", path, "Atteso un oggetto");
        }
        var allowed = Set.of(keys);
        for (var entry : node.properties()) {
            if (!allowed.contains(entry.getKey()) || entry.getValue().isNull()) {
                throw error("INVALID_CONTEXT", path, "Campo sconosciuto o nullo");
            }
        }
    }

    static String text(JsonNode node, String key) {
        JsonNode value = node.path(key);
        if (value.isMissingNode()) {
            return "";
        }
        if (!value.isTextual() || value.textValue().isBlank()) {
            throw error("INVALID_FIELD", key, "Atteso un testo non vuoto");
        }
        return value.textValue();
    }

    static String required(JsonNode node, String key) {
        String value = text(node, key);
        if (value.isEmpty()) {
            throw error("MISSING_FIELD", key, "Campo obbligatorio per il tracciato");
        }
        return value;
    }

    static void present(ObjectNode node, String field, String value) {
        if (!value.isEmpty()) {
            node.put(field, value);
        }
    }

    static String formattedDate(JsonNode node, String key, DateTimeFormatter format) {
        try {
            return LocalDate.parse(required(node, key)).format(format);
        } catch (java.time.DateTimeException e) {
            throw error("INVALID_DATE", key, "Data di calendario non valida");
        }
    }

    static String date(String value, DateTimeFormatter format, String key) {
        try {
            var parsed = LocalDate.parse(value, format);
            if (parsed.getYear() > 0) {
                return parsed.toString();
            }
        } catch (java.time.DateTimeException ignored) {
            // Il valore grezzo non viene riportato nei diagnostici.
        }
        throw error("INVALID_DATE", key, "Data di calendario non valida");
    }

    static ObjectNode fiscal(JsonNode original) {
        ObjectNode normalized = original.deepCopy();
        normalized.remove("provenienza");
        for (JsonNode element : normalized.path("righe")) {
            var row = (ObjectNode) element;
            FLAGS.forEach(flag -> {
                if (row.has(flag) && !row.path(flag).asBoolean()) {
                    row.remove(flag);
                }
            });
            for (String numeric : List.of("numeroImmobili", "detrazioneCentesimi")) {
                if (row.has(numeric) && row.path(numeric).asLong() == 0) {
                    row.remove(numeric);
                }
            }
        }
        return normalized;
    }

    static List<String> differences(JsonNode first, JsonNode second) {
        var paths = new ArrayList<String>();
        diff(first, second, "$", paths);
        return List.copyOf(paths);
    }

    private static void diff(JsonNode first, JsonNode second, String path, List<String> paths) {
        if (first.isObject() && second.isObject()) {
            var names = new java.util.TreeSet<String>();
            first.fieldNames().forEachRemaining(names::add);
            second.fieldNames().forEachRemaining(names::add);
            for (String key : names) {
                diff(first.path(key), second.path(key), path + "." + key, paths);
            }
        } else if (first.isArray() && second.isArray() && first.size() == second.size()) {
            for (int index = 0; index < first.size(); index++) {
                diff(first.get(index), second.get(index), path + "[" + (index + 1) + "]", paths);
            }
        } else if (!(first.isIntegralNumber() && second.isIntegralNumber()
                ? first.bigIntegerValue().equals(second.bigIntegerValue()) : first.equals(second))) {
            paths.add(path);
        }
    }

    static void lossless(List<JsonNode> expected, List<JsonNode> decoded) {
        if (expected.size() != decoded.size()) {
            throw error("UNREPRESENTABLE", "deleghe", "Numero di deleghe alterato");
        }
        for (int index = 0; index < expected.size(); index++) {
            var paths = differences(fiscal(expected.get(index)), fiscal(decoded.get(index)));
            if (!paths.isEmpty()) {
                throw error("UNREPRESENTABLE", String.join(", ", paths),
                        "La delega " + (index + 1) + " perderebbe dati nel formato di destinazione");
            }
        }
    }

    static void iban(String value) {
        if (!value.matches("IT[0-9]{2}[A-Z][0-9]{10}[A-Z0-9]{12}")) {
            throw error("BANK_FORMAT", "contesto.iban", "IBAN italiano non valido");
        }
        String rotated = value.substring(4) + value.substring(0, 4);
        int mod = 0;
        for (int index = 0; index < rotated.length(); index++) {
            char c = rotated.charAt(index);
            mod = c <= '9' ? (mod * 10 + c - '0') % 97 : (mod * 100 + c - 'A' + 10) % 97;
        }
        if (mod != 1) {
            throw error("BANK_FORMAT", "contesto.iban", "Controllo IBAN non superato");
        }
    }

    static void bban(String abi, String cab, String account, String cin) {
        if (!abi.matches("[0-9]{5}") || !cab.matches("[0-9]{5}")
                || !account.matches("[A-Z0-9]{12}") || !cin.matches("[A-Z]")) {
            throw error("BANK_FORMAT", "contesto.bban", "Coordinate BBAN incomplete o malformate");
        }
        String data = abi + cab + account;
        String odd = "BAFHJNPRTVBAFHJNPRTVCESULDGIMOQKWZYX";
        int sum = 0;
        for (int i = 0; i < data.length(); i++) {
            char value = data.charAt(i);
            boolean number = value <= '9';
            int index = number ? value - '0' : value - 'A';
            sum += i % 2 == 0 ? odd.charAt(number ? index : index + 10) - 'A' : index;
        }
        if (cin.charAt(0) != 'A' + sum % 26) {
            throw error("BANK_FORMAT", "contesto.bban", "Controllo CIN non superato");
        }
    }

    static ConversionError error(String code, String field, String message) {
        return new ConversionError(code, field, message);
    }

    static void equal(String actual, String expected, String key) {
        if (!actual.equals(expected)) {
            throw error("INCONSISTENT", key, "Valori incoerenti fra i record");
        }
    }

    record Totals(long debit, long credit) {
        static final Totals ZERO = new Totals(0, 0);

        Totals add(JsonNode row) {
            try {
                return new Totals(Math.addExact(debit, row.path("debitoCentesimi").asLong()),
                        Math.addExact(credit, row.path("creditoCentesimi").asLong()));
            } catch (ArithmeticException error) {
                throw Telematic.error("OVERFLOW", "importi", "Somma degli importi oltre limite");
            }
        }

        long balance() {
            return debit - credit;
        }

        String sign() {
            return balance() < 0 ? "N" : "P";
        }
    }

    static void amount(ObjectNode row, long debit, long credit) {
        if ((debit == 0) == (credit == 0)) {
            throw error("UNREPRESENTABLE", "righe.importo",
                    "Il tracciato richiede un solo importo positivo per rigo");
        }
        if (debit > 0) {
            row.put("debitoCentesimi", debit);
        } else {
            row.put("creditoCentesimi", credit);
        }
    }

    private Telematic() {}
}
