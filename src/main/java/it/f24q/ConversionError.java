package it.f24q;

import com.fasterxml.jackson.databind.node.ObjectNode;

/** Rifiuto strutturato di un formato, di un campo o del contesto di conversione. */
public final class ConversionError extends IllegalArgumentException {
    final String code;
    final String field;
    final ObjectNode report;

    ConversionError(String code, String field, String message) {
        this(code, field, message, null);
    }

    ConversionError(String code, String field, String message, ObjectNode report) {
        super(message);
        this.code = code;
        this.field = field;
        this.report = report;
    }

    /** Codice stabile utilizzato anche nella diagnostica JSON della CLI. */
    public String code() { return code; }

    /** Campo, posizione o fase a cui si riferisce il rifiuto. */
    public String field() { return field; }

    /** Copia del rapporto di importazione, oppure null quando è assente. */
    public ObjectNode report() { return report == null ? null : report.deepCopy(); }
}
