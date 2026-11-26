package it.f24q;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class FixedRecord {
    private final char[] data;
    private final boolean[] handled;
    private final String label;

    FixedRecord(int width, String label) {
        this.label = label;
        data = new char[width];
        handled = new boolean[width];
        Arrays.fill(data, ' ');
    }

    private FixedRecord(char[] data, String label) {
        this.data = data;
        this.label = label;
        handled = new boolean[data.length];
    }

    static List<FixedRecord> read(byte[] bytes, int width, String separator) {
        return read(bytes, width, separator, false);
    }

    static List<FixedRecord> read(byte[] bytes, int width, String separator, boolean finalDelimiterAbsent) {
        int stride = width + separator.length();
        int remainder = finalDelimiterAbsent ? width : 0;
        if (bytes.length < width || bytes.length % stride != remainder) {
            throw bad("fornitura", "Lunghezza in byte o terminatori non conformi");
        }
        var records = new ArrayList<FixedRecord>();
        for (int start = 0; start < bytes.length; start += stride) {
            String label = "record " + (records.size() + 1);
            char[] content = new char[width];
            for (int index = 0; index < width; index++) {
                int value = Byte.toUnsignedInt(bytes[start + index]);
                if (value < 32 || value > 126) {
                    throw bad(label + " byte " + (index + 1), "Atteso ASCII stampabile");
                }
                content[index] = (char) value;
            }
            int length = finalDelimiterAbsent && start + width == bytes.length ? 0 : separator.length();
            for (int index = 0; index < length; index++) {
                if (bytes[start + width + index] != separator.charAt(index)) {
                    throw bad(label, "Terminatore non conforme");
                }
            }
            records.add(new FixedRecord(content, label));
        }
        return records;
    }

    static byte[] write(List<FixedRecord> records, String delimiter) {
        var bytes = new ByteArrayOutputStream();
        byte[] separator = delimiter.getBytes(StandardCharsets.US_ASCII);
        for (FixedRecord record : records) {
            bytes.writeBytes(new String(record.data).getBytes(StandardCharsets.US_ASCII));
            bytes.writeBytes(separator);
        }
        return bytes.toByteArray();
    }

    char peek(int pos) {
        return data[pos - 1];
    }

    String raw(int pos, int width) {
        Arrays.fill(handled, pos - 1, pos - 1 + width, true);
        return new String(data, pos - 1, width);
    }

    String text(int pos, int width) {
        String value = raw(pos, width).stripTrailing();
        if (!value.equals(value.stripLeading())) {
            throw bad(at(pos), "Campo alfanumerico non allineato a sinistra");
        }
        return value;
    }

    String digits(int pos, int width) {
        String value = raw(pos, width);
        if (!value.matches("[0-9]+")) {
            throw bad(at(pos), "Attese cifre decimali");
        }
        return value;
    }

    long number(int pos, int width) {
        return Long.parseLong(digits(pos, width));
    }

    void expect(int pos, String value) {
        if (!raw(pos, value.length()).equals(value)) {
            throw bad(at(pos), "Valore fisso, progressivo, totale o filler non conforme");
        }
    }

    void finish() {
        for (int index = 0; index < data.length; index++) {
            if (!handled[index] && data[index] != ' ') {
                throw new ConversionError("UNREPRESENTABLE", at(index + 1),
                        "Campo non supportato o filler non conforme");
            }
        }
    }

    void put(int pos, int width, String value) {
        if (value.length() > width || !value.equals(value.strip())
                || !value.chars().allMatch(code -> code >= 32 && code <= 126)) {
            throw new ConversionError("UNREPRESENTABLE", at(pos),
                    "Campo testuale fuori lunghezza, non ASCII o con spazi marginali");
        }
        copy(pos, value + " ".repeat(width - value.length()));
    }

    void put(int pos, String value) {
        put(pos, value.length(), value);
    }

    void num(int pos, int width, long value) {
        copy(pos, padded(width, value, at(pos)));
    }

    static String padded(int width, long value, String field) {
        String digits = Long.toString(value);
        if (value < 0 || digits.length() > width) {
            throw new ConversionError("OVERFLOW", field, "Valore numerico fuori lunghezza");
        }
        return "0".repeat(width - digits.length()) + digits;
    }

    private void copy(int pos, String value) {
        value.getChars(0, value.length(), data, pos - 1);
    }

    private String at(int pos) {
        return label + " byte " + pos;
    }

    static ConversionError bad(String field, String message) {
        return new ConversionError("INVALID_RECORD", field, message);
    }
}
