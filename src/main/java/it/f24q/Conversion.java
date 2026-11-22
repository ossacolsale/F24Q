package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.List;

interface FormatAdapter {
    boolean recognizes(byte[] input);

    Conversion read(byte[] input) throws IOException;

    default Conversion read(byte[] input, ObjectNode options) throws IOException {
        if (!options.isEmpty()) {
            throw new ConversionError("INVALID_CONTEXT", "configurazione", "Opzioni di lettura non previste");
        }
        return read(input);
    }

    byte[] write(Conversion documents) throws IOException;

    default void validate(Conversion documents) {
        documents.delegations().forEach(Payload::validate);
    }

    FormatSpec spec();
}

record FormatSpec(String id, String version, String state, String externalCheck,
                  String directions, String limitations, int maxBytes) {}

record Conversion(List<JsonNode> delegations, ObjectNode context, List<String> warnings) {
    Conversion {
        delegations = List.copyOf(delegations);
        warnings = List.copyOf(warnings);
    }

    static Conversion single(JsonNode data) {
        return new Conversion(List.of(data), Payload.JSON.createObjectNode(), List.of());
    }

    JsonNode single() {
        if (delegations.size() != 1) {
            throw new ConversionError("MULTIPLE_DELEGATIONS", "fornitura",
                    "Selezionare una delega con extract oppure usare json-batch");
        }
        return delegations.get(0);
    }
}

final class ConversionError extends IllegalArgumentException {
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
}
