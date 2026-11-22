package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.CRC32C;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;

final class Wire {
    private static final String PREFIX = "F24Q1:";
    private static final String STRESS_PREFIX = "F24QSX:";
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";
    static final int MAX_TEXT = 3_391; // Model 2, versione 40, M, modalità alfanumerica.

    static String encode(JsonNode data) throws IOException {
        Payload.validate(data);
        byte[] json = Payload.JSON.writeValueAsBytes(Payload.sorted(data));
        if (json.length > Payload.MAX_JSON) {
            throw new IOException("Il documento supera 32768 byte");
        }
        byte[] frame = ByteBuffer.allocate(json.length + Integer.BYTES)
                .put(json).putInt(checksum(json)).array();
        var compressed = new ByteArrayOutputStream();
        var deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try (var output = new DeflaterOutputStream(compressed, deflater)) {
            output.write(frame);
        } finally {
            deflater.end();
        }
        String text = PREFIX + base45(compressed.toByteArray());
        if (text.length() > MAX_TEXT) {
            throw new IOException("Capienza superata per un singolo QR con correzione M");
        }
        return text;
    }

    static JsonNode decode(String text) throws IOException {
        byte[] frame = inflate(text, PREFIX, Payload.MAX_JSON + Integer.BYTES);
        if (frame.length <= Integer.BYTES) {
            throw new IOException("Payload QR incompleto");
        }
        int jsonSize = frame.length - Integer.BYTES;
        byte[] json = Arrays.copyOf(frame, jsonSize);
        if (checksum(json) != ByteBuffer.wrap(frame, jsonSize, Integer.BYTES).getInt()) {
            throw new IOException("CRC-32C del payload non valido");
        }
        JsonNode data = Payload.parse(json);
        Payload.validate(data);
        return data;
    }

    static JsonNode inspectStress(String text) throws IOException {
        JsonNode data = Payload.parse(inflate(text, STRESS_PREFIX, Payload.MAX_JSON));
        if (data == null || !data.isObject() || !data.path("schemaVersion").isInt()
                || data.path("schemaVersion").intValue() != 0) {
            throw new IOException("Atteso un oggetto SX con schemaVersion 0");
        }
        return data;
    }

    private static byte[] inflate(String text, String prefix, int limit) throws IOException {
        if (text.length() > MAX_TEXT || !text.startsWith(prefix)) {
            throw new IOException("Prefisso o lunghezza QR non validi. Atteso " + prefix);
        }
        byte[] compressed = unbase45(text.substring(prefix.length()));
        byte[] result = new byte[limit + 1];
        Inflater inflater = new Inflater();
        inflater.setInput(compressed);
        int count = 0;
        try {
            while (!inflater.finished() && count < result.length) {
                int read = inflater.inflate(result, count, result.length - count);
                if (read == 0 && !inflater.finished()) {
                    throw new IOException("Stream zlib incompleto o con dizionario");
                }
                count += read;
            }
            if (!inflater.finished() || inflater.getRemaining() != 0 || count > limit) {
                throw new IOException("Stream zlib concatenato oppure oltre limite");
            }
            return Arrays.copyOf(result, count);
        } catch (DataFormatException error) {
            throw new IOException("Stream zlib non valido", error);
        } finally {
            inflater.end();
        }
    }

    private static int checksum(byte[] json) {
        var crc = new CRC32C();
        crc.update(json);
        return (int) crc.getValue();
    }

    private static String base45(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < bytes.length; i += 2) {
            boolean pair = i + 1 < bytes.length;
            int value = Byte.toUnsignedInt(bytes[i]);
            if (pair) {
                value = value * 256 + Byte.toUnsignedInt(bytes[i + 1]);
            }
            result.append(ALPHABET.charAt(value % 45));
            result.append(ALPHABET.charAt(value / 45 % 45));
            if (pair) {
                result.append(ALPHABET.charAt(value / 2_025));
            }
        }
        return result.toString();
    }

    private static byte[] unbase45(String input) throws IOException {
        if (input.length() % 3 == 1) {
            throw new IOException("Lunghezza Base45 non valida");
        }
        var result = new ByteArrayOutputStream();
        for (int i = 0; i < input.length(); i += 3) {
            int value = digit(input, i) + 45 * digit(input, i + 1);
            if (i + 2 < input.length()) {
                value += 2_025 * digit(input, i + 2);
                if (value > 65_535) {
                    throw new IOException("Gruppo Base45 fuori intervallo");
                }
                result.write(value / 256);
            } else if (value > 255) {
                throw new IOException("Ultimo gruppo Base45 fuori intervallo");
            }
            result.write(value % 256);
        }
        return result.toByteArray();
    }

    private static int digit(String input, int index) throws IOException {
        int digit = ALPHABET.indexOf(input.charAt(index));
        if (digit < 0) {
            throw new IOException("Carattere Base45 non valido");
        }
        return digit;
    }

    private Wire() {}
}
