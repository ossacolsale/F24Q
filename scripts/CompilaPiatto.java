import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;

/** Compilazione di collaudo autonoma sul fondo AdE. Non usa la mappatura dell'importatore. */
class CompilaPiatto {
    private static final PDType1Font FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

    public static void main(String[] args) throws Exception {
        var data = new ObjectMapper().readTree(Path.of(args[1]).toFile());
        try (var pdf = Loader.loadPDF(Path.of(args[0]).toFile())) {
            var page = pdf.getPage(0);
            page.getResources().put(COSName.getPDFName("F24Overlay"), FONT);
            try (var layer = new PDPageContentStream(pdf, page, PDPageContentStream.AppendMode.APPEND, true, false)) {
                layer.saveGraphicsState();
                layer.setNonStrokingColor(0f);
                front(new Copy(layer, page.getMediaBox().getHeight()), data);
                front(new Copy(layer, page.getMediaBox().getHeight() - 408), data);
                layer.restoreGraphicsState();
            }
            pdf.save(args[2]);
        }
    }

    private static void front(Copy copy, JsonNode data) throws IOException {
        var payer = data.path("contribuente");
        copy.boxes(payer.path("codiceFiscale").asText(), 120.6f, 14.4f, 106.5f);
        copy.boxes(data.path("codiceUfficio").asText(), 362.4f, 14.4f, 106.5f);
        copy.boxes(data.path("codiceAtto").asText(), 415.2f, 14.4f, 106.5f);
        copy.text(payer.path("cognome").asText(payer.path("denominazione").asText()), 116, 128, 0);
        copy.text(payer.path("nome").asText(), 418, 128, 0);
        if (payer.has("dataNascita")) {
            String[] date = payer.path("dataNascita").asText().split("-");
            copy.boxes(date[2], 120.4f, 14.4f, 153);
            copy.boxes(date[1], 149.2f, 14.4f, 153);
            copy.boxes(date[0], 178, 14.4f, 153);
        }
        copy.text(payer.path("sesso").asText(), 249.5f, 153, .5f);
        copy.text(payer.path("comuneNascita").asText(), 275, 153, 0);
        copy.boxes(payer.path("provinciaNascita").asText(), 545.8f, 14.4f, 153);
        copy.boxes(data.at("/coobbligato/codiceFiscale").asText(), 192.8f, 14.4f, 178.5f);
        copy.boxes(data.at("/coobbligato/codiceIdentificativo").asText(), 546.4f, 14.4f, 178.5f);
        copy.boxes(data.path("identificativoOperazione").asText(), 321.8f, 14.4f, 189);

        int index = 0;
        for (JsonNode row : data.path("righe")) {
            int baseline = 214 + 12 * index++;
            copy.boxes(row.path("sezione").asText(), 41.4f, 14.4f, baseline);
            copy.text(row.path("codiceTributo").asText(), 96, baseline, .5f);
            copy.boxes(row.path("codiceEnte").asText(), 122.9f, 10.8f, baseline);
            for (var square : java.util.Map.of("ravv", 174f, "immobVariati", 194f, "acconto", 214f, "saldo", 233.5f).entrySet()) {
                if (row.path(square.getKey()).asBoolean()) copy.text("X", square.getValue(), baseline, .5f);
            }
            for (var col : java.util.Map.of("numeroImmobili", 255, "rateazioneMeseRif", 286, "annoRiferimento", 325).entrySet()) {
                copy.text(row.path(col.getKey()).asText(), col.getValue(), baseline, .5f);
            }
            copy.amount(row.get("detrazioneCentesimi"), 381, 388.8f, baseline);
            copy.amount(row.get("debitoCentesimi"), 467, 473.4f, baseline);
            copy.amount(row.get("creditoCentesimi"), 549.5f, 556.2f, baseline);
        }
        copy.amount(data.get("saldoFinaleCentesimi"), 549.5f, 556.2f, 334);
        if (data.has("dataVersamento")) {
            String[] date = data.path("dataVersamento").asText().split("-");
            copy.text(date[2], 41, 401, .5f);
            copy.text(date[1], 69, 401, .5f);
            copy.text(date[0], 113, 401, .5f);
        }
    }

    private record Copy(PDPageContentStream layer, float top) {
        void text(String value, float anchor, float baseline, float alignment) throws IOException {
            if (value.isEmpty()) return;
            layer.beginText();
            layer.setFont(FONT, 7);
            layer.newLineAtOffset(anchor - FONT.getStringWidth(value) * .007f * alignment, top - baseline);
            layer.showText(value);
            layer.endText();
        }

        void boxes(String value, float center, float step, float baseline) throws IOException {
            for (int i = 0; i < value.length(); i++) {
                text(value.substring(i, i + 1), center + i * step, baseline, .5f);
            }
        }

        void amount(JsonNode value, float end, float cents, float baseline) throws IOException {
            if (value == null) return;
            String amount = BigDecimal.valueOf(value.asLong(), 2).toPlainString();
            text(amount.substring(0, amount.length() - 3), end, baseline, 1);
            boxes(amount.substring(amount.length() - 2), cents, 7.1f, baseline);
        }
    }
}
