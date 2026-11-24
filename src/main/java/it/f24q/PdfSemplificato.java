package it.f24q;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.form.*;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static it.f24q.Telematic.*;

/** Mappatura del semplificato editabile pubblicato da Genzano. */
final class PdfSemplificato {
    private static final String[] BACKGROUND = {
            "3368e168b893ce91bbebd855bf18648345b92f36abf9e1d3d7587640eee114a6",
            "0a66fa689d675752566a12f82b8cf782d3af32fb203c878c23a2d73f089a1845"
    };
    private static final String FIELDS = "8ae3dfd9b9ef4d8cac55bb45198adfb974cc4429b1ef4a7f7e5a27dc4f8fee78";
    private static final Set<String> NONFISCAL = Set.of("del.a", "pro.del", "sc.ist", "agen", "assn", "azien",
            "sport", "emess", "bpv", "addeb");
    private static final String[] BOXES = {"rav", "var", "acc", "sal"};

    static Conversion readIfKnown(PDDocument document) throws IOException {
        if (document.getNumberOfPages() != 2 || document.isEncrypted()
                || !document.getSignatureDictionaries().isEmpty()) return null;
        var form = document.getDocumentCatalog().getAcroForm(null);
        if (form == null || form.hasXFA() || form.getNeedAppearances()) return null;
        var fields = new TreeMap<String, PDField>();
        var shape = new TreeSet<String>();
        for (var field : form.getFieldTree()) {
            if (field instanceof PDNonTerminalField) continue;
            String name = field.getFullyQualifiedName();
            if (name == null || fields.put(name, field) != null) return null;
            shape.add(name + ":" + field.getClass().getSimpleName() + ":"
                    + field.getWidgets().stream().map(w -> String.valueOf(w.getRectangle())).toList());
        }
        if (!FIELDS.equals(hash(String.join("\n", shape).getBytes(StandardCharsets.UTF_8)))) return null;
        for (int i = 0; i < 2; i++) {
            var page = document.getPage(i);
            var box = page.getCropBox();
            if (page.getRotation() != 0 || page.getUserUnit() != 1 || box.getLowerLeftX() != 0
                    || box.getLowerLeftY() != 0 || Math.abs(box.getWidth() - 595.22f) > .1f
                    || Math.abs(box.getHeight() - 842) > .1f) throw ambiguous("pdf");
            try (var content = page.getContents()) {
                if (!BACKGROUND[i].equals(hash(content.readNBytes(2_000_001)))) throw ambiguous("sfondo");
            }
        }
        var candidate = new PdfSemplificato(fields);
        candidate.verify(document.getPage(0), document.getPage(1));
        return Conversion.single(candidate.payload());
    }

    private final TreeMap<String, PDField> fields;
    private final TreeMap<String, String> values = new TreeMap<>();
    private final ObjectNode data = obj().put("schemaVersion", 1);

    private PdfSemplificato(TreeMap<String, PDField> fields) {
        this.fields = fields;
    }

    private void verify(PDPage first, PDPage second) throws IOException {
        var pageWidgets = new HashSet<org.apache.pdfbox.cos.COSDictionary>();
        int cartigli = 0;
        for (var annotation : first.getAnnotations()) {
            if (annotation instanceof PDAnnotationWidget && pageWidgets.add(annotation.getCOSObject())) continue;
            var box = annotation.getRectangle();
            if (!"FreeText".equals(annotation.getSubtype()) || box == null || box.getLowerLeftY() < 824
                    || box.getLowerLeftX() < 515 || box.getUpperRightX() > 578 || ++cartigli > 2) {
                throw ambiguous("annotazioni");
            }
        }
        if (!second.getAnnotations().isEmpty()) throw ambiguous("annotazioni");
        try (var appearances = new PDDocument()) {
            var shown = new ArrayList<Shown>();
            for (var entry : fields.entrySet()) {
                String name = entry.getKey();
                PDField field = entry.getValue();
                String value = field instanceof PDComboBox choice
                        ? String.join("", choice.getValue()) : field.getValueAsString();
                values.put(name, value.strip());
                for (var widget : field.getWidgets()) {
                    if (!pageWidgets.remove(widget.getCOSObject())) throw ambiguous(name);
                    if (field instanceof PDPushButton || field instanceof PDCheckBox) continue;
                    if (widget.isHidden() || widget.isInvisible() || widget.isNoView()) {
                        if (!name.matches("som[12]")) throw ambiguous(name);
                        continue;
                    }
                    var stream = widget.getNormalAppearanceStream();
                    if (stream == null) {
                        if (!value.isBlank()) throw ambiguous(name);
                        continue;
                    }
                    var bounds = stream.getBBox();
                    var widgetBounds = widget.getRectangle();
                    if (bounds == null || Math.abs(bounds.getWidth() - widgetBounds.getWidth()) > 1
                            || Math.abs(bounds.getHeight() - widgetBounds.getHeight()) > 1) throw ambiguous(name);
                    if (!value.isBlank()) verifyAppearance(stream, name);
                    var page = new PDPage(bounds);
                    appearances.addPage(page);
                    try (var content = new PDPageContentStream(appearances, page)) {
                        content.drawForm(stream);
                    }
                    shown.add(new Shown(name, value.strip(),
                            name.startsWith("mp.sez.") || field instanceof PDTextField text && text.isComb()));
                }
            }
            if (!pageWidgets.isEmpty()) throw ambiguous("annotazioni");
            for (int i = 0; i < shown.size(); i++) {
                var item = shown.get(i);
                var bounds = appearances.getPage(i).getCropBox();
                var stripper = new PDFTextStripper() {
                    @Override protected void processTextPosition(org.apache.pdfbox.text.TextPosition text) {
                        float x = text.getXDirAdj();
                        float y = bounds.getHeight() - text.getYDirAdj();
                        if (!item.value.isBlank() && (!(x >= 0 && x + text.getWidthDirAdj() <= bounds.getWidth() + 0.1f)
                                || !(y > 0 && y < bounds.getHeight()) || !(text.getWidthDirAdj() > 0))) {
                            throw ambiguous(item.name);
                        }
                        super.processTextPosition(text);
                    }
                };
                stripper.setStartPage(i + 1);
                stripper.setEndPage(i + 1);
                String display = stripper.getText(appearances).strip();
                // I totali del modello possono usare la virgola grafica del fondo.
                if (!appearanceText(item.compact, display).equals(appearanceText(item.compact, item.value))
                        && !(item.value.equals("0") && display.equals("0,00"))) {
                    throw ambiguous(item.name);
                }
            }
        }
        for (String name : NONFISCAL) {
            if (!blank(name) && !(name.equals("sc.ist") && value(name).equals("Off"))) throw ambiguous(name);
        }
        for (var widget : fields.get("sc.ist").getWidgets()) {
            if (widget.getAppearanceState() != null && !COSName.Off.equals(widget.getAppearanceState())) {
                throw ambiguous("sc.ist");
            }
        }
    }

    private static String appearanceText(boolean compact, String value) {
        return compact ? value.replaceAll("\\s+", "") : value;
    }

    private static void verifyAppearance(org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream stream,
                                         String name) throws IOException {
        var matrix = stream.getMatrix();
        var bounds = stream.getBBox();
        if (matrix.getScaleX() != 1 || matrix.getScaleY() != 1 || matrix.getShearX() != 0
                || matrix.getShearY() != 0 || matrix.getTranslateX() != 0 || matrix.getTranslateY() != 0
                || bounds.getLowerLeftX() != 0 || bounds.getLowerLeftY() != 0
                || stream.getCOSObject().containsKey(COSName.GROUP)) throw ambiguous(name);
        var whitelist = Set.of("q", "Q", "BMC", "EMC", "re", "W", "n", "BT", "ET", "Tf", "g",
                "rg", "cs", "sc", "Td", "Tm", "Tj", "TJ");
        var reader = new PDFStreamParser(stream);
        var operands = new ArrayList<Object>();
        int tokens = 0;
        try {
            for (Object token; (token = reader.parseNextToken()) != null;) {
                if (++tokens > 2000) throw ambiguous(name);
                if (!(token instanceof Operator operator)) {
                    operands.add(token);
                    continue;
                }
                String op = operator.getName();
                if (!whitelist.contains(op)) throw ambiguous(name);
                if (op.equals("re") && !(operands.size() == 4
                        && close(operands.get(0), 1) && close(operands.get(1), 1)
                        && close(operands.get(2), bounds.getWidth() - 2)
                        && close(operands.get(3), bounds.getHeight() - 2))) {
                    throw ambiguous(name);
                }
                if (op.equals("cs") && !(operands.equals(java.util.List.of(COSName.DEVICERGB))
                        || operands.equals(java.util.List.of(COSName.DEVICEGRAY)))) throw ambiguous(name);
                if (Set.of("sc", "g", "rg").contains(op) && (operands.isEmpty()
                        || !operands.stream().allMatch(v -> v instanceof COSNumber n
                                && n.floatValue() >= 0 && n.floatValue() <= 0.55f))) throw ambiguous(name);
                operands.clear();
            }
        } finally {
            reader.close();
        }
    }

    private static boolean close(Object operand, float expected) {
        return operand instanceof COSNumber value && Math.abs(value.floatValue() - expected) < 0.02f;
    }

    private ObjectNode payload() {
        var person = data.putObject("contribuente").put("codiceFiscale", value("cf.cont"));
        put(person, "cog.con", value("cf.cont").length() == 11 ? "denominazione" : "cognome");
        put(person, "nom.con", "nome");
        put(person, "com", "comuneNascita");
        put(person, "pr", "provinciaNascita");
        put(person, "sex", "sesso");
        date(person, "dataNascita", "dat.nas.g", "dat.nas.m", "dat.nas.a");
        date(data, "dataVersamento", "datg", "datm", "datan");
        put(data, "cu.con", "codiceUfficio");
        put(data, "ca.con", "codiceAtto");
        if (!blank("cf.er") || !blank("ci.er")) {
            data.putObject("coobbligato").put("codiceFiscale", value("cf.er")).put("codiceIdentificativo", value("ci.er"));
        }
        var rows = data.putArray("righe");
        boolean gap = false;
        long debits = 0;
        long credits = 0;
        for (int i = 0; i < 10; i++) {
            String end = "." + i;
            var row = obj();
            String section = value("mp.sez" + end);
            put(row, "mp.ct" + end, "codiceTributo");
            put(row, "mp.ce" + end, "codiceEnte");
            put(row, "mp.rat" + end, "rateazioneMeseRif");
            put(row, "mp.anri" + end, "annoRiferimento");
            if (!blank("mp.ni" + end)) {
                String count = value("mp.ni" + end);
                if (!count.matches("[0-9]{1,3}")) throw ambiguous("mp.ni" + end);
                row.put("numeroImmobili", Integer.parseInt(count));
            }
            flags(row, "mp.sceg" + end);
            money(row, "mp.det" + end, "detrazioneCentesimi");
            money(row, "mp.debver" + end, "debitoCentesimi");
            money(row, "mp.cred" + end, "creditoCentesimi");
            if (section.isEmpty() && row.isEmpty()) {
                gap = true;
                continue;
            }
            if (gap) throw ambiguous("righe");
            row.put("sezione", section.replace(" ", ""));
            rows.add(row);
            debits = Math.addExact(debits, row.path("debitoCentesimi").asLong());
            credits = Math.addExact(credits, row.path("creditoCentesimi").asLong());
        }
        money(data, "mp.tot", "saldoFinaleCentesimi");
        if (data.path("saldoFinaleCentesimi").asLong(-1) != debits - credits) {
            throw ambiguous("mp.tot");
        }
        // som1 e som2 sono celle ausiliarie del modulo. I valori iniziali 0 sono conservati dal template.
        Payload.validate(data);
        return data;
    }

    private void flags(ObjectNode row, String name) {
        var field = fields.get(name);
        var widgets = field.getWidgets();
        String canonical = value(name);
        var selected = new ArrayList<String>();
        for (int i = 0; i < BOXES.length; i++) {
            boolean checked = checked(widgets.get(i), BOXES[i], name);
            if (checked != checked(widgets.get(i + 4), BOXES[i], name)) throw ambiguous(name);
            if (checked) {
                row.put(FLAGS.get(i), true);
                selected.add(BOXES[i]);
            }
        }
        if (!((selected.isEmpty() && canonical.equals("Off"))
                || (selected.size() == 1 && canonical.equals(selected.get(0))))) {
            throw ambiguous(name);
        }
    }

    private static boolean checked(PDAnnotationWidget widget, String state, String name) {
        if (widget.isHidden() || widget.isInvisible() || widget.isNoView()) throw ambiguous(name);
        var active = widget.getAppearanceState();
        if (active == null || COSName.Off.equals(active)) return false;
        var appearance = widget.getAppearance();
        if (!active.getName().equals(state) || appearance == null || appearance.getNormalAppearance() == null
                || !appearance.getNormalAppearance().isSubDictionary()
                || !appearance.getNormalAppearance().getSubDictionary().containsKey(active)) throw ambiguous(name);
        return true;
    }

    private void date(ObjectNode node, String key, String g, String m, String a) {
        if (blank(g) && blank(m) && blank(a)) return;
        if (!value(g).matches("[0-9]{2}") || !value(m).matches("[0-9]{2}") || !value(a).matches("[0-9]{4}")) {
            throw ambiguous(key);
        }
        node.put(key, value(a) + "-" + value(m) + "-" + value(g));
    }

    private void money(ObjectNode node, String source, String key) {
        String value = value(source);
        if (value.isEmpty()) return;
        if (source.equals("mp.tot") && value.equals("0")) {
            node.put(key, 0);
            return;
        }
        if (!value.matches("(?:[0-9]{1,15}|[0-9]{1,3}(?:\\.[0-9]{3}){1,4}),[0-9]{2}")) {
            throw ambiguous(source);
        }
        node.put(key, Long.parseLong(value.replace(".", "").replace(",", "")));
    }

    private void put(ObjectNode node, String source, String key) { present(node, key, value(source)); }
    private String value(String name) { return values.get(name); }
    private boolean blank(String name) { return value(name).isEmpty(); }

    private static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static ConversionError ambiguous(String field) {
        return error("AMBIGUOUS_PDF_FIELD", field, "Campo o copia incoerente nel semplificato Genzano");
    }

    private record Shown(String name, String value, boolean compact) {}
}
