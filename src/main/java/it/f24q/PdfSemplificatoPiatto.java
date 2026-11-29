package it.f24q;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static it.f24q.Telematic.*;

/** Revisione statica AdE fornita localmente, con un livello digitale verificabile. */
final class PdfSemplificatoPiatto implements FormatAdapter {
    private static final FormatSpec SPEC = new FormatSpec("pdf-semplificato", "AdE statico, profilo testo v1",
            "locally-validated", "not-applicable", "import/export",
            "Una pagina A4, due copie, fondo locale verificato, solo campi rileggibili senza perdita", 2_097_152);
    private static final float WIDTH = 595.276f;
    private static final float HEIGHT = 841.89f;
    private static final int MAX_BASE = 100_000;
    private static final int MAX_LAYER = 65_536;
    private static final COSName OVERLAY = COSName.getPDFName("F24Overlay");
    private static final COSName LAYERS = COSName.getPDFName("OCProperties");
    private static final Set<COSName> FONT_KEYS = Set.of(COSName.TYPE, COSName.SUBTYPE, COSName.BASE_FONT, COSName.ENCODING);

    @Override public FormatSpec spec() { return SPEC; }

    @Override public boolean recognizes(byte[] bytes) {
        if (bytes.length < 5 || bytes.length > SPEC.maxBytes() || bytes[0] != '%'
                || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F' || bytes[4] != '-') return false;
        try (var document = Loader.loadPDF(bytes); var template = PdfDemo.openTemplate()) {
            return match(document, template) != null;
        } catch (IOException | ConversionError failure) {
            return false;
        }
    }

    @Override public Conversion read(byte[] bytes) throws IOException {
        try (var document = Loader.loadPDF(bytes); var template = PdfDemo.openTemplate()) {
            var layer = match(document, template);
            if (layer == null) throw unsupported("Revisione del fondo o struttura PDF non riconosciuta");
            var page = document.getPage(0);
            var all = runs(page, stream(layer, MAX_LAYER));
            var first = readCopy(all, 0);
            var second = readCopy(all, 408);
            if (!all.isEmpty()) throw unsupported("Testo residuo fuori dai campi fiscali riconosciuti");
            if (!first.equals(second)) throw error("PDF_COPY_MISMATCH", "copie", "Le due copie del semplificato non concordano");
            Payload.validate(first);
            return Conversion.single(first);
        }
    }

    @Override public byte[] write(Conversion input) throws IOException {
        var data = input.single();
        byte[] encoded;
        try (var document = PdfDemo.openTemplate(); var output = new ByteArrayOutputStream()) {
            var page = document.getPage(0);
            var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            page.getResources().put(OVERLAY, font);
            var omitted = new LinkedHashSet<String>();
            float top = page.getMediaBox().getHeight();
            try (var layer = new PDPageContentStream(document, page,
                    PDPageContentStream.AppendMode.APPEND, true, false)) {
                layer.saveGraphicsState();
                layer.setNonStrokingColor(0f);
                PdfDemo.fillStaticCopy(layer, font, top, data, omitted);
                PdfDemo.fillStaticCopy(layer, font, top - 408, data, omitted);
                layer.restoreGraphicsState();
            }
            if (!omitted.isEmpty()) {
                throw error("UNREPRESENTABLE", String.join(", ", omitted), "Campi fuori dalle caselle o dal font del PDF");
            }
            document.save(output);
            encoded = output.toByteArray();
        }
        List<String> changed;
        try {
            changed = differences(data, read(encoded).single());
        } catch (ConversionError failure) {
            throw error("UNREPRESENTABLE", failure.field, failure.getMessage());
        }
        if (!changed.isEmpty()) {
            throw error("UNREPRESENTABLE", String.join(", ", changed), "Il PDF non conserva tutti i campi della delega");
        }
        return encoded;
    }

    private static PDStream match(PDDocument document, PDDocument template) throws IOException {
        if (document.isEncrypted() || document.getNumberOfPages() != 1
                || !document.getSignatureDictionaries().isEmpty()
                || document.getDocumentCatalog().getAcroForm(null) != null) return null;
        var catalog = document.getDocumentCatalog().getCOSObject();
        var originalCatalog = template.getDocumentCatalog().getCOSObject();
        if (!catalog.keySet().equals(originalCatalog.keySet())) return null;
        var page = document.getPage(0);
        var originalPage = template.getPage(0);
        var crop = page.getCropBox();
        var media = page.getMediaBox();
        if (page.getRotation() != 0 || page.getUserUnit() != 1 || !page.getAnnotations().isEmpty()
                || !box(crop) || !box(media) || page.getResources() == null
                || page.getCOSObject().containsKey(COSName.GROUP)) return null;
        var streams = page.getContentStreams();
        if (!streams.hasNext()) return null;
        var background = stream(streams.next(), MAX_BASE);
        var reference = stream(template.getPage(0).getContentStreams().next(), MAX_BASE);
        if (!Arrays.equals(background, reference) || !streams.hasNext()) return null;
        PDStream layer = streams.next();
        if (streams.hasNext()) return null;
        int[] budget = {6000};
        if (!sameTree(catalog.getDictionaryObject(LAYERS), originalCatalog.getDictionaryObject(LAYERS), budget, 0)
                || !sameTree(pageSettings(page), pageSettings(originalPage), budget, 0)
                || !sameTree(baseResources(page), originalPage.getResources().getCOSObject(), budget, 0)) {
            throw unsupported("Risorse o geometria del fondo AdE alterate");
        }
        return layer;
    }

    private static COSDictionary pageSettings(PDPage page) {
        var extras = new COSDictionary(page.getCOSObject());
        for (var key : List.of(COSName.PARENT, COSName.CONTENTS, COSName.RESOURCES)) extras.removeItem(key);
        return extras;
    }

    private static COSDictionary baseResources(PDPage page) {
        var resources = new COSDictionary(page.getResources().getCOSObject());
        if (!(resources.getDictionaryObject(COSName.FONT) instanceof COSDictionary source)
                || !source.containsKey(OVERLAY)) throw unsupported("Risorsa tipografica del livello assente");
        var fonts = new COSDictionary(source);
        fonts.removeItem(OVERLAY);
        resources.setItem(COSName.FONT, fonts);
        return resources;
    }

    // Confronta il grafo atteso, comprese le risorse compresse del fondo, senza renderizzare dati non fidati.
    private static boolean sameTree(COSBase actual, COSBase expected, int[] budget, int depth) throws IOException {
        if (--budget[0] < 0 || depth > 32) throw unsupported("Risorse PDF oltre il limite");
        if (actual == null || expected == null) return actual == expected;
        if (actual.getClass() != expected.getClass()) return false;
        if (expected instanceof COSDictionary reference) {
            var dictionary = (COSDictionary) actual;
            if (!dictionary.keySet().equals(reference.keySet())) return false;
            for (var name : reference.keySet()) {
                if (!sameTree(dictionary.getDictionaryObject(name), reference.getDictionaryObject(name), budget, depth + 1)) {
                    return false;
                }
            }
            if (reference instanceof COSStream raw) {
                try (var a = ((COSStream) dictionary).createRawInputStream(); var b = raw.createRawInputStream()) {
                    byte[] left = a.readNBytes(1_048_577);
                    byte[] right = b.readNBytes(left.length + 1);
                    return left.length <= 1_048_576 && Arrays.equals(left, right);
                }
            }
            return true;
        }
        if (expected instanceof COSArray reference) {
            var array = (COSArray) actual;
            if (array.size() != reference.size()) return false;
            for (int i = 0; i < reference.size(); i++) {
                if (!sameTree(array.getObject(i), reference.getObject(i), budget, depth + 1)) return false;
            }
            return true;
        }
        return expected.equals(actual);
    }

    private static boolean box(org.apache.pdfbox.pdmodel.common.PDRectangle box) {
        return box.getLowerLeftX() == 0 && box.getLowerLeftY() == 0
                && Math.abs(box.getWidth() - WIDTH) < .01f && Math.abs(box.getHeight() - HEIGHT) < .01f;
    }

    private static byte[] stream(PDStream stream, int max) throws IOException {
        try (var input = stream.createInputStream()) {
            byte[] bytes = input.readNBytes(max + 1);
            if (bytes.length > max) throw unsupported("Livello PDF oltre il limite");
            return bytes;
        }
    }

    private static List<Run> runs(PDPage page, byte[] bytes) throws IOException {
        var parser = new PDFStreamParser(bytes);
        var result = new ArrayList<Run>();
        var font = overlayFont(page);
        try {
            op(parser.parseNextToken(), "q");
            if (number(parser) != 0) throw unsupported("Testo del livello digitale non nero");
            op(parser.parseNextToken(), "g");
            for (Object next; (next = parser.parseNextToken()) != null;) {
                if (next instanceof Operator operator && operator.getName().equals("Q")) {
                    if (parser.parseNextToken() != null) throw unsupported("Contenuto dopo il livello digitale");
                    return result;
                }
                if (result.size() >= 700) throw unsupported("Troppe caselle digitali");
                op(next, "BT");
                var name = token(parser, COSName.class);
                if (!OVERLAY.equals(name) || number(parser) != 7f) throw unsupported("Font del livello digitale non riconosciuto");
                op(parser.parseNextToken(), "Tf");
                float x = number(parser);
                float y = HEIGHT - number(parser);
                op(parser.parseNextToken(), "Td");
                byte[] encoded = token(parser, COSString.class).getBytes();
                if (encoded.length < 1 || encoded.length > 150) throw unsupported("Testo fuori limite");
                var value = new StringBuilder();
                for (byte glyph : encoded) {
                    String unicode = font.toUnicode(Byte.toUnsignedInt(glyph));
                    if (unicode == null || unicode.codePoints().anyMatch(Character::isISOControl)) {
                        throw unsupported("Carattere non rappresentabile");
                    }
                    value.append(unicode);
                }
                op(parser.parseNextToken(), "Tj");
                op(parser.parseNextToken(), "ET");
                String text = value.toString();
                if (!text.equals(text.strip()) || text.isEmpty()) throw unsupported("Spazi marginali ambigui");
                float width = font.getStringWidth(text) * .007f;
                if (width <= 0 || x < 0 || x + width > WIDTH || y < 10 || y > HEIGHT) {
                    throw unsupported("Testo fuori pagina");
                }
                result.add(new Run(x, y, width, text));
            }
            throw unsupported("Livello digitale incompleto");
        } finally {
            parser.close();
        }
    }

    private static org.apache.pdfbox.pdmodel.font.PDFont overlayFont(PDPage page) throws IOException {
        var fonts = (COSDictionary) page.getResources().getCOSObject().getDictionaryObject(COSName.FONT);
        if (!(fonts.getDictionaryObject(OVERLAY) instanceof COSDictionary font)
                || !font.keySet().equals(FONT_KEYS) || !COSName.FONT.equals(font.getCOSName(COSName.TYPE))
                || !"Helvetica".equals(font.getNameAsString(COSName.BASE_FONT))
                || !COSName.TYPE1.equals(font.getCOSName(COSName.SUBTYPE))
                || !COSName.getPDFName("WinAnsiEncoding").equals(font.getCOSName(COSName.ENCODING))) {
            throw unsupported("Font del livello digitale non riconosciuto");
        }
        return page.getResources().getFont(OVERLAY);
    }

    private static ObjectNode readCopy(List<Run> runs, int offset) {
        var f = new Fields(runs, offset);
        var data = obj().put("schemaVersion", 1);
        String cf = f.seq(106.5f, 120.6f, 14.4f, 16);
        var person = data.putObject("contribuente").put("codiceFiscale", cf);
        present(person, cf.length() == 11 ? "denominazione" : "cognome", f.left(128, 116, 284));
        present(person, "nome", f.left(128, 418, 146));
        present(person, "comuneNascita", f.left(153, 275, 250));
        present(person, "sesso", f.center(153, 249.5f, 12));
        present(person, "provinciaNascita", f.seq(153, 545.8f, 14.4f, 2));
        date(person, "dataNascita", f.seq(153, 120.4f, 14.4f, 2), f.seq(153, 149.2f, 14.4f, 2),
                f.seq(153, 178, 14.4f, 4));
        present(data, "codiceUfficio", f.seq(106.5f, 362.4f, 14.4f, 3));
        present(data, "codiceAtto", f.seq(106.5f, 415.2f, 14.4f, 11));
        String co = f.seq(178.5f, 192.8f, 14.4f, 16);
        String role = f.seq(178.5f, 546.4f, 14.4f, 2);
        if (!co.isEmpty() || !role.isEmpty()) data.putObject("coobbligato").put("codiceFiscale", co).put("codiceIdentificativo", role);
        present(data, "identificativoOperazione", f.seq(189, 321.8f, 14.4f, 18));
        var rows = data.putArray("righe");
        boolean gap = false;
        for (int i = 0; i < 10; i++) {
            float y = 214 + 12 * i;
            var row = obj();
            present(row, "sezione", f.seq(y, 41.4f, 14.4f, 2));
            present(row, "codiceTributo", f.center(y, 96, 30));
            present(row, "codiceEnte", f.seq(y, 122.9f, 10.8f, 4));
            present(row, "rateazioneMeseRif", f.center(y, 286, 32));
            present(row, "annoRiferimento", f.center(y, 325, 32));
            String count = f.center(y, 255, 20);
            if (!count.isEmpty()) {
                if (!count.matches("[0-9]{1,3}")) throw unsupported("Numero immobili ambiguo");
                row.put("numeroImmobili", Integer.parseInt(count));
            }
            float[] flags = {174, 194, 214, 233.5f};
            for (int flag = 0; flag < flags.length; flag++) {
                String value = f.center(y, flags[flag], 10);
                if (!value.isEmpty()) {
                    if (!value.equals("X")) throw unsupported("Flag non riconosciuto");
                    row.put(FLAGS.get(flag), true);
                }
            }
            money(row, "detrazioneCentesimi", f, y, 381, 388.8f, 29);
            money(row, "debitoCentesimi", f, y, 467, 473.4f, 59);
            money(row, "creditoCentesimi", f, y, 549.5f, 556.2f, 59);
            if (row.isEmpty()) gap = true;
            else {
                if (gap) throw unsupported("Righi discontinui");
                rows.add(row);
            }
        }
        money(data, "saldoFinaleCentesimi", f, 334, 549.5f, 556.2f, 59);
        date(data, "dataVersamento", f.center(401, 41, 27), f.center(401, 69, 26), f.center(401, 113, 46));
        return data;
    }

    private static void money(ObjectNode node, String key, Fields f, float y, float end, float decimals, int width) {
        String euro = f.take(y, end, 1, width);
        String cents = f.seq(y, decimals, 7.1f, 2);
        if (euro.isEmpty() && cents.isEmpty()) return;
        if (!euro.matches("[0-9]{1,17}") || !cents.matches("[0-9]{2}")) throw unsupported("Importo ambiguo");
        try {
            node.put(key, Long.parseLong(euro + cents));
        } catch (NumberFormatException failure) {
            throw unsupported("Importo oltre il limite F24Q");
        }
    }

    private static void date(ObjectNode node, String key, String day, String month, String year) {
        if (day.isEmpty() && month.isEmpty() && year.isEmpty()) return;
        if (!day.matches("[0-9]{2}") || !month.matches("[0-9]{2}") || !year.matches("[0-9]{4}")) {
            throw unsupported("Data nelle caselle incompleta");
        }
        node.put(key, year + "-" + month + "-" + day);
    }

    private record Fields(List<Run> runs, int offset) {
        String left(float y, float x, float space) { return take(y, x, 0, space); }
        String center(float y, float x, float space) { return take(y, x, .5f, space); }
        String take(float y, float anchor, float alignment, float space) {
            Run found = null;
            for (var run : runs) {
                if (Math.abs(run.y - offset - y) < .28f && Math.abs(run.x + alignment * run.width - anchor) < .28f
                        && run.width <= space) {
                    if (found != null) throw unsupported("Sovrapposizione nel campo");
                    found = run;
                }
            }
            runs.remove(found);
            return found == null ? "" : found.text;
        }

        String seq(float y, float first, float step, int count) {
            var result = new StringBuilder();
            boolean gap = false;
            for (int i = 0; i < count; i++) {
                String next = center(y, first + step * i, step);
                if (next.isEmpty()) gap = true;
                else {
                    if (gap || next.length() != 1) throw unsupported("Sequenza di caselle ambigua");
                    result.append(next);
                }
            }
            return result.toString();
        }
    }

    private record Run(float x, float y, float width, String text) {}
    private static ConversionError unsupported(String message) { return error("UNSUPPORTED_PDF_LAYOUT", "pdf", message); }

    private static void op(Object token, String name) {
        if (!(token instanceof Operator operator) || !operator.getName().equals(name)) {
            throw unsupported("Comando grafico non previsto nel livello digitale");
        }
    }

    private static <T> T token(PDFStreamParser parser, Class<T> type) throws IOException {
        Object token = parser.parseNextToken();
        if (!type.isInstance(token)) throw unsupported("Operando PDF inatteso");
        return type.cast(token);
    }

    private static float number(PDFStreamParser parser) throws IOException {
        float value = token(parser, COSNumber.class).floatValue();
        if (!Float.isFinite(value)) throw unsupported("Posizione non valida");
        return value;
    }
}
