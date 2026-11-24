package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox;
import org.apache.pdfbox.pdmodel.interactive.form.PDNonTerminalField;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.apache.pdfbox.text.PDFTextStripperByArea;

import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static it.f24q.Telematic.*;

final class PdfAcroForm implements FormatAdapter {
    private static final FormatSpec SPEC = new FormatSpec("pdf-acroform", "mappa esplicita v1",
            "locally-validated", "not-applicable", "import", "AcroForm con valori e aspetto verificabili", 16_777_216);

    @Override public FormatSpec spec() {
        return SPEC;
    }

    @Override public boolean recognizes(byte[] bytes) {
        if (bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D'
                || bytes[3] != 'F' || bytes[4] != '-') {
            return false;
        }
        try (var document = Loader.loadPDF(bytes)) {
            return document.getDocumentCatalog().getAcroForm() != null;
        } catch (IOException error) {
            return false;
        }
    }

    @Override public Conversion read(byte[] bytes) throws IOException {
        return read(bytes, obj());
    }

    @Override public Conversion read(byte[] bytes, ObjectNode options) throws IOException {
        fields(options, "mappa PDF", "campi");
        JsonNode mapping = options.path("campi");
        if (!mapping.isObject() || mapping.isEmpty()) {
            if (options.isEmpty()) {
                try (var document = Loader.loadPDF(bytes)) {
                    Conversion known = PdfSemplificato.readIfKnown(document);
                    if (known != null) return known;
                }
            }
            throw error("MISSING_PDF_MAPPING", "campi", "Serve --map con una mappa AcroForm esplicita");
        }
        if (mapping.size() > 400) {
            throw error("INPUT_LIMIT", "campi", "La mappa AcroForm supera il limite di 400 campi");
        }
        var targets = new HashSet<String>();
        for (var entry : mapping.properties()) {
            fields(entry.getValue(), "mappa PDF", "percorso", "tipo");
            String target = required(entry.getValue(), "percorso");
            checkPath(target);
            if (!targets.add(target)) {
                throw error("AMBIGUOUS_PDF_FIELD", target, "Destinazione mappata più volte");
            }
        }
        ObjectNode data = obj().put("schemaVersion", 1);
        var seen = new HashSet<String>();
        var restored = new ArrayList<String>();
        var missing = new ArrayList<String>();
        try (var document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted() || !document.getSignatureDictionaries().isEmpty()
                    || document.getNumberOfPages() < 1 || document.getNumberOfPages() > 10) {
                throw error("UNSUPPORTED_PDF", "pdf", "Atteso PDF non cifrato, non firmato, di massimo dieci pagine");
            }
            var form = document.getDocumentCatalog().getAcroForm(null);
            if (form == null || form.hasXFA() || form.getNeedAppearances()) {
                throw error("UNSUPPORTED_PDF", "pdf", "Atteso AcroForm con aspetto stabile, senza XFA");
            }
            var appearances = new ArrayList<VisibleText>();
            for (var field : form.getFieldTree()) {
                if (field instanceof PDNonTerminalField) {
                    continue;
                }
                String name = field.getFullyQualifiedName();
                if (name == null || !seen.add(name)) {
                    throw error("AMBIGUOUS_PDF_FIELD", "campi", "Nome di campo assente o duplicato");
                }
                String raw = field.getValueAsString();
                JsonNode entry = mapping.path(name);
                if (entry.isMissingNode()) {
                    throw error("UNMAPPED_PDF_FIELD", "campi", "Presente un campo senza corrispondenza nella mappa");
                }
                fields(entry, "mappa PDF", "percorso", "tipo");
                String path = required(entry, "percorso");
                String type = required(entry, "tipo");
                checkPath(path);
                if (field instanceof PDCheckBox checkbox && type.equals("flag")) {
                    if (checkbox.getWidgets().isEmpty()) {
                        throw ambiguous(path);
                    }
                    for (var widget : checkbox.getWidgets()) {
                        var state = widget.getAppearanceState();
                        var appearancesForWidget = widget.getAppearance();
                        if (state == null || appearancesForWidget == null
                                || appearancesForWidget.getNormalAppearance() == null
                                || !appearancesForWidget.getNormalAppearance().isSubDictionary()
                                || !appearancesForWidget.getNormalAppearance().getSubDictionary().containsKey(state)
                                || !(state.getName().equals("Off") || state.getName().equals(checkbox.getOnValue()))) {
                            throw ambiguous(path);
                        }
                        boolean checked = state.getName().equals(checkbox.getOnValue());
                        if (checked != checkbox.isChecked()
                                || widget.isHidden() || widget.isInvisible() || widget.isNoView()
                                || visiblePage(document, widget) == null) {
                            throw ambiguous(path);
                        }
                    }
                    assign(data, path, Payload.JSON.getNodeFactory().booleanNode(checkbox.isChecked()));
                } else if (field instanceof PDTextField && !type.equals("flag")) {
                    // Anche un campo vuoto può avere un contenuto stampato obsoleto.
                    collectVisibleText(document, field, raw == null ? "" : raw, path, appearances);
                    if (raw == null || raw.isBlank()) {
                        missing.add(path);
                        continue;
                    }
                    assign(data, path, value(raw, type, path));
                } else {
                    throw error("AMBIGUOUS_PDF_FIELD", path, "Tipo AcroForm incompatibile con la mappa");
                }
                restored.add(path);
            }
            for (var entry : mapping.properties()) {
                if (!seen.contains(entry.getKey())) {
                    String path = required(entry.getValue(), "percorso");
                    checkPath(path);
                    missing.add(path);
                }
            }
            var terminalFields = new ArrayList<org.apache.pdfbox.pdmodel.interactive.form.PDField>();
            for (var field : form.getFieldTree()) {
                if (!(field instanceof PDNonTerminalField)) {
                    terminalFields.add(field);
                }
            }
            form.flatten(terminalFields, false);
            for (VisibleText item : appearances) {
                var extractor = new PDFTextStripperByArea();
                extractor.addRegion("valore", item.area());
                extractor.extractRegions(item.page());
                String displayed = extractor.getTextForRegion("valore").strip();
                if (!item.value().equals(displayed)) {
                    throw ambiguous(item.path());
                }
            }
        } catch (ConversionError failure) {
            throw withAudit(failure, restored, missing);
        }
        try {
            Payload.validate(data);
        } catch (IllegalArgumentException error) {
            throw withAudit(error("INCOMPLETE_PDF", missing.isEmpty() ? "campi" : String.join(", ", missing),
                    "Validazione dei dati ricostruiti fallita: " + error.getMessage()), restored, missing);
        }
        var audit = obj().put("origine", "AcroForm /V e aspetto").put("esito", "importato");
        audit.set("recuperati", Payload.JSON.valueToTree(restored));
        audit.set("mancanti", Payload.JSON.valueToTree(missing));
        audit.putArray("ambigui");
        audit.putArray("errori");
        return new Conversion(List.of(data), obj().set("reportImportazione", audit), List.of());
    }

    private static ConversionError withAudit(ConversionError failure, List<String> restored, List<String> missing) {
        var audit = obj().put("origine", "AcroForm /V e aspetto").put("esito", "rifiutato");
        audit.set("recuperati", Payload.JSON.valueToTree(restored));
        audit.set("mancanti", Payload.JSON.valueToTree(missing));
        var ambiguous = audit.putArray("ambigui");
        if (failure.code.equals("AMBIGUOUS_PDF_FIELD")) {
            ambiguous.add(failure.field);
        }
        audit.putArray("errori").add(failure.code);
        return new ConversionError(failure.code, failure.field, failure.getMessage(), audit);
    }

    private static void collectVisibleText(PDDocument document,
                                           org.apache.pdfbox.pdmodel.interactive.form.PDField field,
                                           String raw, String path, List<VisibleText> out) throws IOException {
        if (field.getWidgets().isEmpty() || !raw.equals(raw.strip()) || raw.contains("\n") || raw.contains("\r")) {
            throw ambiguous(path);
        }
        for (var widget : field.getWidgets()) {
            PDPage page = visiblePage(document, widget);
            var rect = widget.getRectangle();
            if (page == null || rect == null || rect.getWidth() <= 0 || rect.getHeight() <= 0
                    || widget.isHidden() || widget.isInvisible() || widget.isNoView()
                    || widget.getAppearance() == null || widget.getNormalAppearanceStream() == null
                    || page.getRotation() != 0 || page.getCropBox().getLowerLeftX() != 0
                    || page.getCropBox().getLowerLeftY() != 0
                    || Math.abs(page.getCropBox().getWidth()) > 2000 || Math.abs(page.getCropBox().getHeight()) > 2000) {
                throw ambiguous(path);
            }
            out.add(new VisibleText(page, new Rectangle2D.Float(rect.getLowerLeftX(),
                    page.getCropBox().getHeight() - rect.getUpperRightY(),
                    rect.getWidth(), rect.getHeight()), raw, path));
        }
    }

    private static PDPage visiblePage(PDDocument document,
                                      org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget widget)
            throws IOException {
        PDPage found = null;
        for (PDPage page : document.getPages()) {
            boolean contains = page.getAnnotations().stream()
                    .anyMatch(candidate -> candidate.getCOSObject() == widget.getCOSObject());
            if (contains) {
                if (found != null) {
                    return null;
                }
                found = page;
            }
        }
        return found;
    }

    private static ConversionError ambiguous(String path) {
        return error("AMBIGUOUS_PDF_FIELD", path, "Il valore interattivo e l'aspetto visibile non sono verificabili insieme");
    }

    private static void checkPath(String path) {
        if (!path.matches("[A-Za-z]+(?:\\.(?:[A-Za-z]+|[1-9]|10)){0,3}")
                || path.equals("schemaVersion") || path.matches("(?i).*\\b(iban|bban|conto|abi|cab|cin)\\b.*")) {
            throw error("INVALID_PDF_MAPPING", "campi", "Percorso fiscale non ammesso");
        }
    }

    private static JsonNode value(String raw, String type, String path) {
        var factory = Payload.JSON.getNodeFactory();
        try {
            return switch (type) {
                case "testo" -> factory.textNode(raw);
                case "intero" -> {
                    if (!raw.matches("[0-9]{1,19}")) {
                        throw ambiguous(path);
                    }
                    yield factory.numberNode(Long.parseLong(raw));
                }
                case "euro-it" -> {
                    if (!raw.matches("(?:[0-9]{1,17}|[0-9]{1,3}(?:\\.[0-9]{3})+),[0-9]{2}")) {
                        throw ambiguous(path);
                    }
                    yield factory.numberNode(new BigDecimal(raw.replace(".", "").replace(',', '.'))
                            .movePointRight(2).longValueExact());
                }
                default -> throw error("INVALID_PDF_MAPPING", path, "Tipo di conversione non riconosciuto");
            };
        } catch (ArithmeticException | NumberFormatException error) {
            throw ambiguous(path);
        }
    }

    private static void assign(ObjectNode data, String path, JsonNode value) {
        String[] keys = path.split("\\.");
        ObjectNode target = data;
        int start = 0;
        if (keys[0].equals("righe")) {
            if (keys.length != 3 || !keys[1].matches("[1-9]|10")) {
                throw error("INVALID_PDF_MAPPING", path, "Atteso un indice di rigo fra 1 e 10");
            }
            int index = Integer.parseInt(keys[1]) - 1;
            ArrayNode rows = data.withArray("righe");
            while (rows.size() <= index) {
                rows.addObject();
            }
            target = (ObjectNode) rows.get(index);
            start = 2;
        }
        for (int i = start; i < keys.length - 1; i++) {
            JsonNode child = target.path(keys[i]);
            if (child.isMissingNode()) {
                target = target.putObject(keys[i]);
            } else if (child instanceof ObjectNode object) {
                target = object;
            } else {
                throw error("INVALID_PDF_MAPPING", path, "Percorsi in conflitto");
            }
        }
        String field = keys[keys.length - 1];
        if (target.has(field)) {
            throw error("AMBIGUOUS_PDF_FIELD", path, "Più valori mappati sullo stesso campo");
        }
        target.set(field, value);
    }

    @Override public byte[] write(Conversion input) {
        throw error("UNSUPPORTED_DIRECTION", SPEC.id(), "AcroForm disponibile in sola lettura");
    }

    private record VisibleText(PDPage page, Rectangle2D area, String value, String path) {}
}
