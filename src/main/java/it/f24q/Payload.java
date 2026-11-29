package it.f24q;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.TreeSet;

final class Payload {
    static final int MAX_JSON = 32_768;
    static final JsonMapper JSON = JsonMapper.builder(JsonFactory.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(JsonWriteFeature.COMBINE_UNICODE_SURROGATES_IN_UTF8)
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxNestingDepth(8).maxNumberLength(19).maxStringLength(1_024).build())
            .build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    static JsonNode parse(byte[] bytes) throws IOException {
        if (bytes.length > MAX_JSON) {
            throw new IOException("Il documento supera 32768 byte");
        }
        String utf8 = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        return JSON.readTree(utf8);
    }

    static JsonNode sorted(JsonNode node) {
        if (node.isObject()) {
            var names = new TreeSet<String>();
            node.fieldNames().forEachRemaining(names::add);
            ObjectNode result = JSON.createObjectNode();
            for (String name : names) {
                result.set(name, sorted(node.get(name)));
            }
            return result;
        }
        if (node.isArray()) {
            var result = JSON.createArrayNode();
            for (JsonNode child : node) {
                result.add(sorted(child));
            }
            return result;
        }
        return node;
    }

    static void validate(JsonNode document) {
        shape(document, "$", "schemaVersion", "contribuente", "coobbligato", "codiceUfficio",
                "codiceAtto", "identificativoOperazione", "righe", "saldoFinaleCentesimi",
                "dataVersamento", "indirizzi", "contatti", "provenienza");
        JsonNode version = document.path("schemaVersion");
        if (!version.isIntegralNumber() || !version.bigIntegerValue().equals(BigInteger.ONE)) {
            throw invalid("schemaVersion", "atteso l'intero 1");
        }
        JsonNode person = document.path("contribuente");
        shape(person, "contribuente", "codiceFiscale", "partitaIva", "nome", "cognome",
                "denominazione", "comuneNascita", "provinciaNascita", "dataNascita", "sesso");
        code(person, "codiceFiscale", "[A-Z0-9]{16}|[0-9]{11}", true);
        code(person, "partitaIva", "[0-9]{11}", false);
        texts(person, "nome", "cognome", "denominazione", "comuneNascita", "provinciaNascita");
        code(person, "sesso", "[MF]", false);
        date(person, "dataNascita");

        if (document.has("coobbligato")) {
            JsonNode other = document.get("coobbligato");
            shape(other, "coobbligato", "codiceFiscale", "codiceIdentificativo");
            code(other, "codiceFiscale", "[A-Z0-9]{16}|[0-9]{11}", true);
            code(other, "codiceIdentificativo", "[0-9]{2}", true);
        }
        code(document, "codiceUfficio", "[A-Z0-9]{1,3}", false);
        code(document, "codiceAtto", "[0-9]{1,11}", false);
        code(document, "identificativoOperazione", "[A-Z0-9]{1,20}", false);
        date(document, "dataVersamento");

        if (document.has("indirizzi")) {
            JsonNode addresses = document.get("indirizzi");
            shape(addresses, "indirizzi", "sedeLegale", "domicilioFiscale", "residenza");
            addresses.properties().iterator().forEachRemaining(entry -> {
                JsonNode address = entry.getValue();
                String[] keys = {"via", "civico", "dettaglio", "frazione", "comune",
                        "provincia", "cap", "paese"};
                shape(address, "indirizzi." + entry.getKey(), keys);
                texts(address, keys);
            });
        }
        optionalTexts(document, "contatti", "email", "pec", "telefono");
        optionalTexts(document, "provenienza", "tipo", "attendibilita", "nota");

        JsonNode rows = document.path("righe");
        if (!rows.isArray() || rows.isEmpty() || rows.size() > 10) {
            throw invalid("righe", "attesi da 1 a 10 elementi");
        }
        BigInteger total = BigInteger.ZERO;
        for (int index = 0; index < rows.size(); index++) {
            try {
                total = total.add(validateRow(rows.get(index)));
            } catch (IllegalArgumentException error) {
                throw invalid("righe[" + index + "]", error.getMessage());
            }
        }
        long balance = unsigned(document.path("saldoFinaleCentesimi"), "saldoFinaleCentesimi");
        if (!total.equals(BigInteger.valueOf(balance))) {
            throw invalid("saldoFinaleCentesimi", "deve coincidere con la somma dei debiti meno i crediti");
        }
    }

    private static BigInteger validateRow(JsonNode row) {
        shape(row, "riga", "sezione", "codiceTributo", "codiceEnte", "annoRiferimento",
                "rateazioneMeseRif", "ravv", "immobVariati", "acconto", "saldo", "numeroImmobili",
                "detrazioneCentesimi", "debitoCentesimi", "creditoCentesimi");
        code(row, "sezione", "ER|RG|EL", true);
        code(row, "codiceTributo", "[A-Z0-9]{4}", true);
        code(row, "codiceEnte", "[A-Z0-9]{1,4}", false);
        code(row, "annoRiferimento", "[0-9]{4}", false);
        code(row, "rateazioneMeseRif", "[0-9]{4}", false);
        for (String flag : Set.of("ravv", "immobVariati", "acconto", "saldo")) {
            if (row.has(flag) && !row.get(flag).isBoolean()) {
                throw invalid(flag, "atteso un booleano");
            }
        }
        if (row.has("numeroImmobili") && unsigned(row.get("numeroImmobili"), "numeroImmobili") > 999) {
            throw invalid("numeroImmobili", "massimo 999");
        }
        if (row.has("detrazioneCentesimi")) {
            unsigned(row.get("detrazioneCentesimi"), "detrazioneCentesimi");
        }
        boolean debit = row.has("debitoCentesimi");
        if (debit == row.has("creditoCentesimi")) {
            throw invalid("importo", "atteso esattamente un importo a debito oppure a credito");
        }
        String key = debit ? "debitoCentesimi" : "creditoCentesimi";
        BigInteger amount = BigInteger.valueOf(unsigned(row.get(key), key));
        return debit ? amount : amount.negate();
    }

    private static long unsigned(JsonNode value, String key) {
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 0) {
            throw invalid(key, "atteso un intero fra 0 e " + Long.MAX_VALUE);
        }
        return value.longValue();
    }

    private static void shape(JsonNode object, String path, String... keys) {
        if (object == null || !object.isObject()) {
            throw invalid(path, "atteso un oggetto");
        }
        Set<String> allowed = Set.of(keys);
        object.properties().iterator().forEachRemaining(entry -> {
            if (!allowed.contains(entry.getKey())) {
                throw invalid(path, "campo sconosciuto");
            }
            if (entry.getValue().isNull()) {
                throw invalid(path + "." + entry.getKey(), "omettere il campo se assente");
            }
        });
    }

    private static void optionalTexts(JsonNode object, String key, String... names) {
        if (object.has(key)) {
            JsonNode child = object.get(key);
            shape(child, key, names);
            texts(child, names);
        }
    }

    private static void texts(JsonNode object, String... names) {
        for (String name : names) {
            if (!object.has(name)) {
                continue;
            }
            JsonNode field = object.get(name);
            String text = field.asText();
            if (!field.isTextual() || text.isBlank() || text.length() > 1_024
                    || text.codePoints().anyMatch(Character::isISOControl)
                    || !StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
                throw invalid(name, "atteso testo Unicode non vuoto di massimo 1024 unità UTF-16");
            }
        }
    }

    private static void code(JsonNode object, String name, String regex, boolean required) {
        if (required || object.has(name)) {
            JsonNode field = object.path(name);
            if (!field.isTextual() || !field.textValue().matches(regex)) {
                throw invalid(name, "atteso testo nel formato " + regex);
            }
        }
    }

    private static void date(JsonNode object, String name) {
        code(object, name, "[0-9]{4}-[0-9]{2}-[0-9]{2}", false);
        if (object.has(name)) {
            try {
                if (LocalDate.parse(object.get(name).textValue()).getYear() == 0) {
                    throw invalid(name, "l'anno deve essere positivo");
                }
            } catch (DateTimeParseException error) {
                throw invalid(name, "data di calendario non valida");
            }
        }
    }

    private static IllegalArgumentException invalid(String field, String reason) {
        return new IllegalArgumentException(field + ": " + reason);
    }

    private Payload() {}
}
