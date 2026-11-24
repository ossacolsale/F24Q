package it.f24q;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

import static it.f24q.Telematic.*;

final class PdfFlat implements FormatAdapter {
    private static final FormatSpec SPEC = new FormatSpec("pdf-f24", "Tax Automation Lab F24 1.0.1",
            "locally-validated", "not-applicable", "import", "F24 ordinario digitale, tre copie, ER/RG/EL", 16_777_216);
    private static final String[] IMAGES = {
            "5904f58e984d923bb72c71ba1e2c8733d1f4c355538b38a53d1b1b0b69cb56b1",
            "4cba35d57f4a5d3f931b0f2f67f76fab39e9df502f2ccb88f33433de62278d69",
            "86a3c59eee05e54b6bdd5d1e5fb48aac6fb3cd1baee64a6dc6fb8d1ce8d643f4"
    };
    private static final String[] PALETTES = {
            "b23b82f3b11d3c95d87e9ae719f2781982761cfa6eafa5371f09500efe2477cb",
            "516d39ddce8decb03c802a9f279b688477d14e523c7d62d546402f50baa5bd7e",
            "77e68a68851187e4bd6f1100f5bdc3af9ea79be3e13351bd754584d4a1b2d9a2"
    };
    private static final Set<COSName> FONT_KEYS = names("Type", "BaseFont", "Subtype", "Encoding", "FirstChar", "LastChar");
    private static final Set<COSName> IMAGE_KEYS = names("Length", "Type", "Subtype", "Width", "Height",
            "ColorSpace", "BitsPerComponent", "DecodeParms", "Filter");
    private static final Set<COSName> PALETTE_KEYS = names("Length", "Filter");
    private static final float WIDTH = 595.276f;
    private static final float HEIGHT = 841.890f;

    @Override public FormatSpec spec() {
        return SPEC;
    }

    @Override public boolean recognizes(byte[] bytes) {
        if (bytes.length < 5 || bytes.length > SPEC.maxBytes()
                || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            return false;
        }
        try (var document = Loader.loadPDF(bytes)) {
            return recognizedMetadata(document);
        } catch (IOException failure) {
            return false;
        }
    }

    private static boolean recognizedMetadata(PDDocument document) {
        var info = document.getDocumentInformation();
        return document.getNumberOfPages() == 3 && "Tax Automation Lab".equals(info.getAuthor())
                && "Generatore F24 v1.0.1".equals(info.getCreator()) && "jsPDF 4.2.1".equals(info.getProducer());
    }

    @Override public Conversion read(byte[] input) throws IOException {
        try (var document = Loader.loadPDF(input)) {
            layout(recognizedMetadata(document) && !document.isEncrypted()
                    && document.getDocumentCatalog().getAcroForm(null) == null
                    && !document.getDocumentCatalog().getCOSObject().containsKey(COSName.getPDFName("OCProperties"))
                    && document.getSignatureDictionaries().isEmpty());
            ObjectNode first = null;
            for (int index = 0; index < 3; index++) {
                var page = document.getPage(index);
                var copy = readCopy(new Cells(readRuns(page, index)));
                if (first == null) {
                    first = copy;
                } else if (!first.equals(copy)) {
                    throw error("PDF_COPY_MISMATCH", "copie", "Le tre copie riportano dati diversi");
                }
            }
            try {
                Payload.validate(first);
            } catch (IllegalArgumentException failure) {
                throw error("INVALID_PDF_FIELDS", "pdf", failure.getMessage());
            }
            return Conversion.single(first);
        }
    }

    private static ObjectNode readCopy(Cells cells) {
        var result = obj().put("schemaVersion", 1);
        var payer = result.putObject("contribuente");
        String cf = cells.sequence(116.4f, 120.7f, 14.4f, 16, "codiceFiscale");
        boolean person = cf.length() == 16;
        if (!cf.matches("[0-9]{11}|[A-Z0-9]{16}")) {
            throw badField("codiceFiscale");
        }
        payer.put("codiceFiscale", cf);
        String name = cells.text(140.6f, 114, 411, "anagrafica");
        if (name.isEmpty()) {
            throw badField("anagrafica");
        }
        payer.put(person ? "cognome" : "denominazione", name);
        if (person) {
            present(payer, "nome", cells.text(140.6f, 416, 568, "nome"));
            String day = cells.text(164.6f, 114, 143, "giornoNascita");
            String month = cells.text(164.6f, 144, 172, "meseNascita");
            String year = cells.text(164.6f, 172, 229, "annoNascita");
            if (!(day.isEmpty() && month.isEmpty() && year.isEmpty())) {
                if (!(day.length() == 2 && month.length() == 2 && year.length() == 4)) {
                    throw badField("dataNascita");
                }
                payer.put("dataNascita", isoDate(day + month + year, "dataNascita"));
            }
            present(payer, "sesso", cells.text(164.6f, 242, 258, "sesso"));
            present(payer, "comuneNascita", cells.text(164.6f, 271, 533, "comuneNascita"));
            present(payer, "provinciaNascita", cells.text(164.6f, 538, 568, "provinciaNascita"));
        }
        var address = obj();
        present(address, "comune", cells.text(188.6f, 114, 324, "domicilio.comune"));
        present(address, "provincia", cells.text(188.6f, 330, 359, "domicilio.provincia"));
        present(address, "via", cells.text(188.6f, 365, 568, "domicilio.via"));
        if (!address.isEmpty()) {
            result.putObject("indirizzi").set("domicilioFiscale", address);
        }
        present(result, "identificativoOperazione",
                cells.sequence(501, 322.24f, 14.4f, 18, "identificativoOperazione"));
        var rows = result.putArray("righe");
        for (var section : Section.values()) {
            Totals totals = Totals.ZERO;
            boolean gap = false;
            for (float y : section.baselines) {
                var row = section.row(cells, y);
                if (row == null) {
                    gap = true;
                } else {
                    if (gap) {
                        throw badField(section.name());
                    }
                    rows.add(row);
                    totals = totals.add(row);
                }
            }
            section.checkTotals(cells, totals);
        }
        if (result.has("identificativoOperazione") && rows.valueStream().noneMatch(r -> r.path("sezione").asText().equals("EL"))) {
            throw badField("identificativoOperazione");
        }
        Long balance = cells.money(717.6f, 555.7f, "saldoFinale");
        if (balance == null) {
            throw badField("saldoFinale");
        }
        result.put("saldoFinaleCentesimi", balance);
        String payment = cells.sequence(788.3f,
                new float[]{34.4f, 49.0f, 63.6f, 78.0f, 92.3f, 106.5f, 120.7f, 134.9f}, "dataVersamento");
        result.put("dataVersamento", isoDate(payment, "dataVersamento"));
        if (!cells.remaining.isEmpty()) {
            throw error("UNREPRESENTABLE_PDF", "pdf", "Testo presente fuori dai campi supportati");
        }
        return result;
    }

    private enum Section {
        ER(321.6f, 249.1f, 261.3f, 273.3f, 285.3f, 297.3f, 309.3f),
        RG(489.7f, 441.0f, 453.3f, 465.3f, 477.3f),
        EL(573.6f, 525.1f, 537.3f, 549.3f, 561.3f);

        final float total;
        final float[] baselines;

        Section(float total, float... baselines) {
            this.total = total;
            this.baselines = baselines;
        }

        ObjectNode row(Cells cells, float y) {
            String tax = cells.text(y, 156, 215, "codiceTributo");
            if (tax.isEmpty()) {
                return null;
            }
            var row = obj().put("sezione", name()).put("codiceTributo", tax);
            present(row, "rateazioneMeseRif", cells.text(y, 221, 265, "rateazioneMeseRif"));
            present(row, "annoRiferimento", cells.text(y, 272, 316, "annoRiferimento"));
            if (this != ER) {
                String entity = cells.text(y, 19, this == RG ? 50 : 65, "codiceEnte");
                if (!entity.matches(this == RG ? "[0-9]{2}" : "[A-Z][0-9]{3}")) {
                    throw badField("codiceEnte");
                }
                row.put("codiceEnte", entity);
            }
            if (this == EL) {
                for (int i = 0; i < FLAGS.size(); i++) {
                    float x = 71 + 14.2f * i;
                    String flag = cells.text(y, x, x + 14, FLAGS.get(i));
                    if (!flag.isEmpty()) {
                        if (!flag.equals("X")) {
                            throw badField(FLAGS.get(i));
                        }
                        row.put(FLAGS.get(i), true);
                    }
                }
                String count = cells.text(y, 128, 148, "numeroImmobili");
                if (!count.isEmpty()) {
                    if (!count.matches("[0-9]{1,3}")) {
                        throw badField("numeroImmobili");
                    }
                    row.put("numeroImmobili", Integer.parseInt(count));
                }
            }
            amount(row, zeroIfBlank(cells.money(y, 383, "debito")), zeroIfBlank(cells.money(y, 469.3f, "credito")));
            return row;
        }

        void checkTotals(Cells cells, Totals totals) {
            String field = "totali." + name();
            String sign = cells.text(total, 488.5f, 495.5f, field);
            String expectedSign = totals.equals(Totals.ZERO) ? "" : totals.balance() < 0 ? "-" : "+";
            if (zeroIfBlank(cells.money(total, 383, field)) != totals.debit()
                    || zeroIfBlank(cells.money(total, 469.3f, field)) != totals.credit()
                    || zeroIfBlank(cells.money(total, 555.7f, field)) != Math.abs(totals.balance())
                    || !expectedSign.equals(sign)) {
                throw badField(field);
            }
        }
    }

    private static String isoDate(String digits, String field) {
        if (!digits.matches("[0-9]{8}")) {
            throw badField(field);
        }
        return digits.substring(4) + "-" + digits.substring(2, 4) + "-" + digits.substring(0, 2);
    }

    private static long zeroIfBlank(Long amount) {
        return amount == null ? 0 : amount;
    }

    private static final class Cells {
        final List<Run> remaining;

        Cells(List<Run> runs) {
            remaining = runs;
        }

        private Run take(float y, float left, float right, String field) {
            Run found = null;
            for (Run run : remaining) {
                if (Math.abs(run.y - y) <= 1.8f && run.x >= left && run.right() <= right) {
                    if (found != null) {
                        throw badField(field);
                    }
                    found = run;
                }
            }
            remaining.remove(found);
            return found;
        }

        String text(float y, float left, float right, String field) {
            Run run = take(y, left, right, field);
            return run == null ? "" : run.text;
        }

        String sequence(float y, float start, float step, int count, String field) {
            float[] positions = new float[count];
            for (int i = 0; i < count; i++) {
                positions[i] = start + i * step;
            }
            return sequence(y, positions, field);
        }

        String sequence(float y, float[] positions, String field) {
            var out = new StringBuilder();
            boolean blank = false;
            for (float x : positions) {
                Run run = take(y, x - 3.6f, x + 3.6f, field);
                if (run == null) {
                    blank = true;
                } else if (blank || run.text.length() != 1 || Math.abs((run.x + run.right()) / 2 - x) > 0.6f) {
                    throw badField(field);
                } else {
                    out.append(run.text);
                }
            }
            return out.toString();
        }

        Long money(float y, float euroRight, String field) {
            Run units = take(y, euroRight - 60, euroRight + 0.5f, field);
            String cents = sequence(y, new float[]{euroRight + 7.7f, euroRight + 14.8f}, field);
            if (units == null && cents.isEmpty()) {
                return null;
            }
            if (units == null || Math.abs(units.right() - euroRight) > 0.6f
                    || !units.text.matches("[0-9]{1,15}") || !cents.matches("[0-9]{2}")) {
                throw badField(field);
            }
            return Long.parseLong(units.text + cents);
        }
    }

    private static List<Run> readRuns(PDPage page, int index) throws IOException {
        layout(page.getRotation() == 0 && page.getUserUnit() == 1 && page.getAnnotations().isEmpty()
                && expectedBox(page.getMediaBox()) && expectedBox(page.getCropBox()) && page.getResources() != null);
        var reader = new PDFStreamParser(page);
        try {
            number(reader);
            op(reader, "w");
            exact(reader, 0);
            op(reader, "G");
            op(reader, "q");
            for (float value : new float[]{WIDTH, 0, 0, HEIGHT, 0, 0}) {
                exact(reader, value);
            }
            op(reader, "cm");
            var image = page.getResources().getXObject(token(reader, COSName.class));
            layout(image instanceof PDImageXObject raster && verifiedImage(raster, index));
            op(reader, "Do");
            op(reader, "Q");

            var runs = new ArrayList<Run>();
            var vetted = new HashSet<COSName>();
            for (Object next; (next = reader.parseNextToken()) != null;) {
                layout(runs.size() < 500);
                op(next, "BT");
                COSName name = token(reader, COSName.class);
                if (vetted.add(name)) {
                    var font = page.getResources().getFont(name);
                    layout(font != null && font.getCOSObject().keySet().equals(FONT_KEYS)
                            && COSName.TYPE1.equals(font.getCOSObject().getCOSName(COSName.SUBTYPE))
                            && "WinAnsiEncoding".equals(font.getCOSObject().getNameAsString(COSName.ENCODING))
                            && Set.of("Courier", "Courier-Bold").contains(font.getName()));
                }
                float size = number(reader);
                layout(size >= 5 && size <= 12);
                op(reader, "Tf");
                number(reader);
                op(reader, "TL");
                exact(reader, 0.067f);
                op(reader, "g");
                float x = number(reader);
                float y = HEIGHT - number(reader);
                op(reader, "Td");
                String value = new String(token(reader, COSString.class).getBytes(), StandardCharsets.ISO_8859_1);
                if (!value.matches("[ -~]{1,100}") || !value.equals(value.strip())) {
                    throw badField("testo");
                }
                op(reader, "Tj");
                op(reader, "ET");
                var run = new Run(x, y, size, value);
                layout(x >= 0 && run.right() <= WIDTH && y >= 0 && y <= HEIGHT);
                runs.add(run);
            }
            return runs;
        } finally {
            reader.close();
        }
    }

    private static boolean verifiedImage(PDImageXObject image, int index) throws IOException {
        var stream = image.getCOSObject();
        if (!stream.keySet().equals(IMAGE_KEYS) || !COSName.FLATE_DECODE.equals(stream.getCOSName(COSName.FILTER))
                || image.getWidth() != 2481 || image.getHeight() != 3508 || image.getBitsPerComponent() != 4
                || !(stream.getDictionaryObject(COSName.DECODE_PARMS) instanceof COSDictionary params)
                || !params.keySet().equals(names("Predictor", "Colors", "BitsPerComponent", "Columns"))
                || params.getInt("Predictor") != 11 || params.getInt("Colors") != 1
                || params.getInt("BitsPerComponent") != 4 || params.getInt("Columns") != 2481
                || !(stream.getDictionaryObject(COSName.COLORSPACE) instanceof COSArray color)
                || color.size() != 4 || !COSName.INDEXED.equals(color.getObject(0))
                || !COSName.DEVICERGB.equals(color.getObject(1)) || !COSInteger.get(15).equals(color.getObject(2))
                || !(color.getObject(3) instanceof COSStream palette) || !PALETTE_KEYS.containsAll(palette.keySet())) {
            return false;
        }
        try (var imageBytes = stream.createRawInputStream(); var paletteBytes = palette.createInputStream()) {
            return IMAGES[index].equals(hash(imageBytes.readNBytes(250_000)))
                    && PALETTES[index].equals(hash(paletteBytes.readNBytes(49)));
        }
    }

    private static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static Set<COSName> names(String... keys) {
        return Set.copyOf(java.util.Arrays.stream(keys).map(COSName::getPDFName).toList());
    }

    private static boolean expectedBox(PDRectangle box) {
        return box.getLowerLeftX() == 0 && box.getLowerLeftY() == 0
                && Math.abs(box.getWidth() - WIDTH) < 0.01 && Math.abs(box.getHeight() - HEIGHT) < 0.01;
    }

    private static float number(PDFStreamParser reader) throws IOException {
        float value = token(reader, COSNumber.class).floatValue();
        layout(Float.isFinite(value));
        return value;
    }

    private static void exact(PDFStreamParser reader, float value) throws IOException {
        layout(Math.abs(number(reader) - value) < 0.002f);
    }

    private static <T> T token(PDFStreamParser reader, Class<T> type) throws IOException {
        Object next = reader.parseNextToken();
        layout(type.isInstance(next));
        return type.cast(next);
    }

    private static void op(PDFStreamParser reader, String name) throws IOException {
        op(reader.parseNextToken(), name);
    }

    private static void op(Object next, String name) {
        layout(next instanceof Operator operator && name.equals(operator.getName()));
    }

    private static void layout(boolean valid) {
        if (!valid) {
            throw error("UNSUPPORTED_PDF_LAYOUT", "pdf", "Atteso il layout piatto Tax Automation Lab riconosciuto");
        }
    }

    private static ConversionError badField(String field) {
        return error("AMBIGUOUS_PDF_FIELD", field, "Campo PDF assente, ambiguo o incoerente con il layout");
    }

    @Override public byte[] write(Conversion input) {
        throw error("UNSUPPORTED_DIRECTION", SPEC.id(), "PDF piatto disponibile in sola lettura");
    }

    private record Run(float x, float y, float size, String text) {
        float right() {
            return x + size * 0.6f * text.length();
        }
    }
}
