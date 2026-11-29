package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class PdfDemo {
    private static final float MM = 72 / 25.4f;
    private static final float MODULE = 0.40f * MM;
    private static final String SUBJECT = "F24Q PDF DEMO v1";
    private static final Color WARNING = new Color(160, 25, 25);
    private static final Set<String> METADATA = Set.of("contatti", "provenienza");

    static byte[] render(JsonNode data, String qrText) throws IOException {
        ByteMatrix matrix = Qr.matrix(qrText);
        try (var document = openTemplate()) {
            var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            var bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            var omitted = new LinkedHashSet<String>();
            var front = document.getPage(0);
            try (var stream = new PDPageContentStream(document, front,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                float height = front.getMediaBox().getHeight();
                for (float offset : new float[]{0, 408}) {
                    stream.setNonStrokingColor(WARNING);
                    drawText(stream, bold, 8, 274, height - 24 - offset,
                            "DEMO F24Q - NON PAGABILE");
                    stream.setNonStrokingColor(Color.BLACK);
                    fill(data, new Fields(stream, font, height - offset, omitted));
                }
            }

            for (String key : new String[]{"dataVersamento", "indirizzi", "contatti", "provenienza"}) {
                if (data.has(key)) {
                    omitted.add(key);
                }
            }
            var back = new PDPage(PDRectangle.A4);
            document.addPage(back);
            try (var stream = new PDPageContentStream(document, back)) {
                drawBack(stream, back, matrix, omitted, font, bold);
            }
            document.getDocumentInformation().setTitle("F24 semplificato - Demo F24Q");
            document.getDocumentInformation().setSubject(SUBJECT);
            var output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        }
    }

    static PDDocument openTemplate() throws IOException {
        String path = System.getProperty("f24q.template");
        if (path == null || path.isBlank()) {
            throw new ConversionError("PDF_TEMPLATE_REQUIRED", "f24q.template",
                    "Per questo profilo PDF indicare -Df24q.template=/percorso/modello.pdf prima di -jar");
        }
        try (var input = Files.newInputStream(Path.of(path))) {
            byte[] bytes = input.readNBytes(53_165);
            if (bytes.length != 53_164 || !OfficialReport.hash(bytes).equals(
                    "54d19bde466846da94579ef7bf7609e20f70146401e9fc3df324861461146167")) {
                throw new IOException("Il modello PDF differisce dal fondo AdE verificato");
            }
            return Loader.loadPDF(bytes);
        }
    }

    // Recupera il QR della pagina 2 di un PDF demo. Non inferisce i dati dal fronte.
    static String readBack(byte[] input) throws IOException {
        try (var document = Loader.loadPDF(input)) {
            if (!SUBJECT.equals(document.getDocumentInformation().getSubject())
                    || document.getNumberOfPages() != 2) {
                throw new IOException("Atteso un PDF demo F24Q a due pagine");
            }
            var page = document.getPage(1).getCropBox();
            if (!(page.getWidth() >= 590 && page.getWidth() <= 600
                    && page.getHeight() >= 838 && page.getHeight() <= 846)) {
                throw new IOException("Dimensioni del retro PDF demo non riconosciute");
            }
            return Qr.readImage(new PDFRenderer(document).renderImageWithDPI(1, 220));
        }
    }

    static boolean recognizes(byte[] input) {
        try (var document = Loader.loadPDF(input)) {
            return SUBJECT.equals(document.getDocumentInformation().getSubject());
        } catch (IOException error) {
            return false;
        }
    }

    static Conversion importDemo(byte[] input) throws IOException {
        String text = readBack(input);
        JsonNode data = Wire.decode(text);
        var omissions = new LinkedHashSet<String>();
        byte[] reference = render(data, text);
        try (var actual = Loader.loadPDF(input); var expected = Loader.loadPDF(reference)) {
            var page = actual.getPage(0);
            if (page.getRotation() != 0 || !recognizesFront(page.getCropBox())) {
                throw new ConversionError("PDF_FRONT_MISMATCH", "fronte",
                        "Dimensioni o orientamento del fronte differenti dal modello demo");
            }
            var actualPixels = new PDFRenderer(actual).renderImageWithDPI(0, 120);
            var expectedPixels = new PDFRenderer(expected).renderImageWithDPI(0, 120);
            int width = expectedPixels.getWidth();
            int height = expectedPixels.getHeight();
            if (actualPixels.getWidth() != width || actualPixels.getHeight() != height
                    || !java.util.Arrays.equals(actualPixels.getRGB(0, 0, width, height, null, 0, width),
                    expectedPixels.getRGB(0, 0, width, height, null, 0, width))) {
                throw new ConversionError("PDF_FRONT_MISMATCH", "fronte",
                        "Il fronte visibile differisce dal fronte ricostruito dai dati del QR");
            }
            var reader = new org.apache.pdfbox.text.PDFTextStripper();
            reader.setStartPage(2);
            reader.setEndPage(2);
            if (reader.getText(expected).contains("Fronte incompleto")) {
                omissions.add("Sul fronte mancano campi fiscali presenti nel QR");
            }
        }
        var recovered = new java.util.ArrayList<String>();
        paths(data, "$", recovered);
        var audit = Telematic.obj().put("origine", "QR e confronto raster del fronte")
                .put("esito", "importato");
        audit.set("recuperati", Payload.JSON.valueToTree(recovered));
        audit.set("mancantiSulFronte", Payload.JSON.valueToTree(omissions));
        audit.putArray("mancanti");
        audit.putArray("ambigui");
        audit.putArray("errori");
        return new Conversion(List.of(data), Telematic.obj().set("reportImportazione", audit),
                List.copyOf(omissions));
    }

    private static void paths(JsonNode node, String path, List<String> recovered) {
        if (node.isObject() && !node.isEmpty()) {
            for (var entry : node.properties()) {
                paths(entry.getValue(), path + "." + entry.getKey(), recovered);
            }
        } else if (node.isArray() && !node.isEmpty()) {
            for (int index = 0; index < node.size(); index++) {
                paths(node.get(index), path + "[" + (index + 1) + "]", recovered);
            }
        } else {
            recovered.add(path);
        }
    }

    private static boolean recognizesFront(PDRectangle page) {
        return page.getWidth() >= 590 && page.getWidth() <= 600
                && page.getHeight() >= 838 && page.getHeight() <= 846;
    }

    static void fillStaticCopy(PDPageContentStream layer, PDFont font, float top,
                               JsonNode data, Set<String> omitted) throws IOException {
        var form = new Fields(layer, font, top, omitted);
        fill(data, form);
        if (data.has("dataVersamento")) {
            String date = data.get("dataVersamento").textValue();
            form.center(date.substring(8), "dataVersamento", 41, 401, 27);
            form.center(date.substring(5, 7), "dataVersamento", 69, 401, 26);
            form.center(date.substring(0, 4), "dataVersamento", 113, 401, 46);
        }
    }

    private static void fill(JsonNode data, Fields form) throws IOException {
        JsonNode person = data.get("contribuente");
        form.boxes(person, "codiceFiscale", 120.6f, 14.4f, 106.5f, 16);
        form.boxes(data, "codiceUfficio", 362.4f, 14.4f, 106.5f, 3);
        form.boxes(data, "codiceAtto", 415.2f, 14.4f, 106.5f, 11);
        String surname = person.has("denominazione") ? "denominazione" : "cognome";
        form.left(person, surname, 116, 128, 284);
        form.left(person, "nome", 418, 128, 146);
        if (person.has("denominazione") && person.has("cognome")) {
            form.omitted.add("cognome (casella condivisa con denominazione)");
        }
        if (person.has("partitaIva")) {
            form.omitted.add("partitaIva");
        }
        if (person.has("dataNascita")) {
            String value = person.get("dataNascita").textValue();
            form.characters(value.substring(8), "dataNascita", 120.4f, 14.4f, 153);
            form.characters(value.substring(5, 7), "dataNascita", 149.2f, 14.4f, 153);
            form.characters(value.substring(0, 4), "dataNascita", 178.0f, 14.4f, 153);
        }
        form.center(person, "sesso", 249.5f, 153, 12);
        form.left(person, "comuneNascita", 275, 153, 250);
        if (person.has("provinciaNascita")) {
            String province = person.get("provinciaNascita").textValue();
            if (province.matches("[A-Z]{2}")) {
                form.characters(province, "provinciaNascita", 545.8f, 14.4f, 153);
            } else {
                form.omitted.add("provinciaNascita");
            }
        }
        if (data.has("coobbligato")) {
            JsonNode other = data.get("coobbligato");
            form.boxes(other, "codiceFiscale", 192.8f, 14.4f, 178.5f, 16);
            form.boxes(other, "codiceIdentificativo", 546.4f, 14.4f, 178.5f, 2);
        }
        form.boxes(data, "identificativoOperazione", 321.8f, 14.4f, 189, 18);
        int index = 0;
        for (JsonNode row : data.get("righe")) {
            float y = 214 + 12 * index++;
            form.boxes(row, "sezione", 41.4f, 14.4f, y, 2);
            form.center(row, "codiceTributo", 96, y, 30);
            form.boxes(row, "codiceEnte", 122.9f, 10.8f, y, 4);
            form.center(row, "numeroImmobili", 255, y, 20);
            form.center(row, "rateazioneMeseRif", 286, y, 32);
            form.center(row, "annoRiferimento", 325, y, 32);
            form.flag(row, "ravv", 174, y);
            form.flag(row, "immobVariati", 194, y);
            form.flag(row, "acconto", 214, y);
            form.flag(row, "saldo", 233.5f, y);
            form.money(row, "detrazioneCentesimi", 381, 388.8f, y, 29);
            form.money(row, "debitoCentesimi", 467, 473.4f, y, 59);
            form.money(row, "creditoCentesimi", 549.5f, 556.2f, y, 59);
        }
        form.money(data, "saldoFinaleCentesimi", 549.5f, 556.2f, 334, 59);
    }

    private static void drawBack(PDPageContentStream stream, PDPage page, ByteMatrix matrix,
                                 Set<String> omitted, PDFont font, PDFont bold) throws IOException {
        float width = page.getMediaBox().getWidth();
        float height = page.getMediaBox().getHeight();
        stream.setNonStrokingColor(WARNING);
        drawText(stream, bold, 15, 56, height - 56, "F24Q - Documento dimostrativo");
        stream.setNonStrokingColor(Color.BLACK);
        drawText(stream, font, 10, 56, height - 74, "NON PAGABILE - Stampa A4 fronte-retro al 100%, lato lungo.");
        float length = 100 * MM;
        stream.setLineWidth(0.5f);
        stream.moveTo(56, 56);
        stream.lineTo(56 + length, 56);
        for (float x : new float[]{56, 56 + length}) {
            stream.moveTo(x, 53);
            stream.lineTo(x, 59);
        }
        stream.stroke();
        drawText(stream, font, 9, 56, 66, "Riferimento di stampa: 100 mm tra le tacche");
        float side = (matrix.getWidth() + 2 * Qr.QUIET) * MODULE;
        float left = (width - side) / 2;
        float top = height - 125;
        for (int y = 0; y < matrix.getHeight(); y++) {
            for (int x = 0; x < matrix.getWidth(); x++) {
                if (matrix.get(x, y) == 1) {
                    stream.addRect(left + (x + Qr.QUIET) * MODULE,
                            top - (y + Qr.QUIET + 1) * MODULE, MODULE, MODULE);
                }
            }
        }
        stream.fill();
        if (!omitted.isEmpty()) {
            float y = top - side - 32;
            boolean missingFiscal = omitted.stream().anyMatch(key -> !METADATA.contains(key));
            if (missingFiscal) {
                stream.setNonStrokingColor(WARNING);
                drawText(stream, bold, 10, 56, y, "Fronte incompleto - campi fiscali disponibili nel QR");
                stream.setNonStrokingColor(Color.BLACK);
            }
            for (String key : omitted) {
                if (!METADATA.contains(key)) {
                    y -= 12;
                    drawText(stream, font, 9, 56, y, key);
                }
            }
            for (String key : List.of("contatti", "provenienza")) {
                if (omitted.contains(key)) {
                    drawText(stream, font, 9, 56, y -= 14, "Solo nel QR - " + key);
                }
            }
        }
    }

    private static void drawText(PDPageContentStream stream, PDFont font, float size,
                                 float x, float y, String text) throws IOException {
        stream.beginText();
        stream.setFont(font, size);
        stream.newLineAtOffset(x, y);
        stream.showText(text);
        stream.endText();
    }

    private record Fields(PDPageContentStream stream, PDFont font, float top, Set<String> omitted) {
        private static final float SIZE = 7;

        private void boxes(JsonNode values, String key, float first, float step, float y, int count)
                throws IOException {
            if (!values.has(key)) {
                return;
            }
            String value = values.get(key).asText();
            if (value.length() > count) {
                omitted.add(key);
                return;
            }
            characters(value, key, first, step, y);
        }

        private void characters(String value, String key, float first, float step, float y)
                throws IOException {
            for (int index = 0; index < value.length(); index++) {
                center(value.substring(index, index + 1), key, first + index * step, y, step);
            }
        }

        private void left(JsonNode values, String key, float left, float y, float available)
                throws IOException {
            if (values.has(key)) {
                draw(values.get(key).asText(), key, left, y, available, 0);
            }
        }

        private void center(JsonNode values, String key, float center, float y, float available)
                throws IOException {
            if (values.has(key)) {
                center(values.get(key).asText(), key, center, y, available);
            }
        }

        private void center(String value, String label, float center, float y, float available)
                throws IOException {
            draw(value, label, center, y, available, 0.5f);
        }

        private void flag(JsonNode row, String key, float center, float y) throws IOException {
            if (row.path(key).asBoolean()) {
                center("X", key, center, y, 10);
            }
        }

        private void money(JsonNode values, String key, float end, float decimal, float y, float space)
                throws IOException {
            if (!values.has(key)) {
                return;
            }
            var amount = BigDecimal.valueOf(values.get(key).longValue(), 2);
            String[] parts = amount.toPlainString().split("\\.");
            if (draw(parts[0], key, end, y, space, 1)) {
                characters(parts[1], key, decimal, 7.1f, y);
            }
        }

        private boolean draw(String value, String label, float anchor, float y,
                             float available, float alignment) throws IOException {
            float width;
            try {
                width = font.getStringWidth(value) / 1_000 * SIZE;
            } catch (IllegalArgumentException unsupportedGlyph) {
                omitted.add(label);
                return false;
            }
            if (width > available) {
                omitted.add(label);
                return false;
            }
            drawText(stream, font, SIZE, anchor - alignment * width, top - y, value);
            return true;
        }
    }

    private PdfDemo() {}
}
