package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.TreeMap;

/** Sottoinsieme deterministico CBOR del wire F24Q2. */
final class Cbor {
    // Identificativi normativi: non riordinare né riutilizzare.
    private static final List<String> KEYS = List.of(
            "acconto", "annoRiferimento", "attendibilita", "cap", "civico", "codiceAtto",
            "codiceEnte", "codiceFiscale", "codiceIdentificativo", "codiceTributo", "codiceUfficio",
            "cognome", "comune", "comuneNascita", "contatti", "contribuente", "coobbligato",
            "creditoCentesimi", "dataNascita", "dataVersamento", "debitoCentesimi", "denominazione",
            "detrazioneCentesimi", "dettaglio", "domicilioFiscale", "email", "frazione",
            "identificativoOperazione", "immobVariati", "indirizzi", "nome", "nota", "numeroImmobili",
            "paese", "partitaIva", "pec", "provenienza", "provincia", "provinciaNascita",
            "rateazioneMeseRif", "ravv", "residenza", "righe", "saldo", "saldoFinaleCentesimi",
            "schemaVersion", "sedeLegale", "sesso", "sezione", "telefono", "tipo", "via");
    private static final List<String> SECTIONS = List.of("ER", "RG", "EL");
    private static final long[] MIN_ARGUMENT = {24, 256, 65_536, 4_294_967_296L};

    static byte[] encode(JsonNode validated) {
        var out = new ByteArrayOutputStream();
        write(out, validated);
        return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream out, JsonNode value) {
        if (value.isObject()) {
            var fields = new TreeMap<Integer, JsonNode>();
            value.properties().forEach(field -> fields.put(KEYS.indexOf(field.getKey()), field.getValue()));
            head(out, 5, fields.size());
            fields.forEach((key, item) -> {
                head(out, 0, key);
                if (KEYS.get(key).equals("sezione")) head(out, 0, SECTIONS.indexOf(item.asText()));
                else write(out, item);
            });
        } else if (value.isArray()) {
            head(out, 4, value.size());
            value.forEach(item -> write(out, item));
        } else if (value.isTextual()) {
            byte[] encoded = value.textValue().getBytes(StandardCharsets.UTF_8);
            head(out, 3, encoded.length);
            out.writeBytes(encoded);
        } else if (value.isBoolean()) {
            out.write(value.booleanValue() ? 0xf5 : 0xf4);
        } else {
            head(out, 0, value.longValue());
        }
    }

    private static void head(ByteArrayOutputStream out, int type, long value) {
        if (value < 24) {
            out.write(type << 5 | (int) value);
            return;
        }
        int code = 0;
        while (code < MIN_ARGUMENT.length - 1 && value >= MIN_ARGUMENT[code + 1]) code++;
        out.write(type << 5 | 24 + code);
        for (int shift = ((1 << code) - 1) * 8; shift >= 0; shift -= 8) out.write((int) (value >>> shift));
    }

    static JsonNode decode(byte[] data) throws IOException {
        var reader = new Reader(ByteBuffer.wrap(data));
        JsonNode value = reader.value(1);
        if (reader.bytes().hasRemaining()) throw malformed("byte residui");
        return value;
    }

    private record Reader(ByteBuffer bytes) {
        JsonNode value(int depth) throws IOException {
            if (depth > 8) throw malformed("annidamento");
            int first = next();
            if (first == 0xf4 || first == 0xf5) return Payload.JSON.getNodeFactory().booleanNode(first == 0xf5);
            int type = first >>> 5;
            if (type != 0 && type != 3 && type != 4 && type != 5) throw malformed("tipo non ammesso");
            long arg = argument(first);
            if (type == 0) return arg <= Integer.MAX_VALUE
                    ? Payload.JSON.getNodeFactory().numberNode((int) arg)
                    : Payload.JSON.getNodeFactory().numberNode(arg);
            if (arg > bytes.remaining()) throw malformed("lunghezza oltre il payload");
            int length = (int) arg;
            if (type == 3) {
                var text = bytes.slice();
                text.limit(length);
                String value = StandardCharsets.UTF_8.newDecoder().decode(text).toString();
                bytes.position(bytes.position() + length);
                return Payload.JSON.getNodeFactory().textNode(value);
            }
            if (type == 4) {
                if (length > 10) throw malformed("array oltre dieci elementi");
                var items = Payload.JSON.createArrayNode();
                for (int i = 0; i < length; i++) items.add(value(depth + 1));
                return items;
            }
            if (length > KEYS.size()) throw malformed("troppi campi");
            var result = Payload.JSON.createObjectNode();
            int previous = -1;
            for (int i = 0; i < length; i++) {
                long id = unsigned();
                if (id <= previous || id >= KEYS.size()) throw malformed("chiave sconosciuta, duplicata o fuori ordine");
                previous = (int) id;
                String key = KEYS.get(previous);
                if (key.equals("sezione")) {
                    long section = unsigned();
                    if (section >= SECTIONS.size()) throw malformed("sezione sconosciuta");
                    result.put(key, SECTIONS.get((int) section));
                } else {
                    result.set(key, value(depth + 1));
                }
            }
            return result;
        }

        private long unsigned() throws IOException {
            int first = next();
            if (first >>> 5 != 0) throw malformed("atteso intero senza segno");
            return argument(first);
        }

        private long argument(int first) throws IOException {
            int info = first & 31;
            if (info < 24) return info;
            if (info > 27) throw malformed("lunghezza indefinita o codifica riservata");
            int code = info - 24;
            long value = 0;
            for (int i = 0; i < 1 << code; i++) value = value << 8 | next();
            if (value < MIN_ARGUMENT[code]) throw malformed("intero fuori intervallo o codifica non minima");
            return value;
        }

        private int next() throws IOException {
            if (!bytes.hasRemaining()) throw malformed("payload troncato");
            return Byte.toUnsignedInt(bytes.get());
        }
    }

    private static IOException malformed(String reason) {
        return new IOException("CBOR F24Q non valido: " + reason);
    }

    private Cbor() {}
}
