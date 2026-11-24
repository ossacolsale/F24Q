import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.pdfbox.Loader;
import java.nio.file.Path;
import java.math.BigDecimal;
import java.util.Map;

/** Fixture di collaudo scritta nei widget del modello originale tramite PDFBox. */
class CompilaSemplificato {
    public static void main(String[] args) throws Exception {
        var data = new ObjectMapper().readTree(Path.of(args[1]).toFile());
        try (var pdf = Loader.loadPDF(Path.of(args[0]).toFile())) {
            if (!pdf.getCurrentAccessPermission().canFillInForm()) {
                throw new IllegalArgumentException("Il documento non consente la compilazione");
            }
            pdf.setAllSecurityToBeRemoved(true);
            var form = pdf.getDocumentCatalog().getAcroForm(null);
            for (var entry : Map.of("cf.cont", "codiceFiscale", "cog.con", "cognome",
                    "nom.con", "nome", "com", "comuneNascita", "pr", "provinciaNascita").entrySet()) {
                form.getField(entry.getKey()).setValue(data.path("contribuente").path(entry.getValue()).asText());
            }
            form.getField("sex").setValue(" F");
            var birth = data.at("/contribuente/dataNascita").asText().split("-");
            form.getField("dat.nas.g").setValue(birth[2]);
            form.getField("dat.nas.m").setValue(birth[1]);
            form.getField("dat.nas.a").setValue(birth[0]);
            var payment = data.path("dataVersamento").asText().split("-");
            form.getField("datg").setValue(payment[2]);
            form.getField("datm").setValue(payment[1]);
            form.getField("datan").setValue(payment[0]);
            int index = 0;
            for (JsonNode row : data.path("righe")) {
                String suffix = "." + index++;
                String section = row.path("sezione").asText();
                form.getField("mp.sez" + suffix).setValue(section.charAt(0) + "   " + section.charAt(1));
                for (var entry : Map.of("ct", "codiceTributo", "ce", "codiceEnte", "ni", "numeroImmobili",
                        "rat", "rateazioneMeseRif", "anri", "annoRiferimento").entrySet()) {
                    if (row.has(entry.getValue())) {
                        form.getField("mp." + entry.getKey() + suffix).setValue(row.path(entry.getValue()).asText());
                    }
                }
                for (var entry : Map.of("debver", "debitoCentesimi", "cred", "creditoCentesimi").entrySet()) {
                    if (row.has(entry.getValue())) {
                        form.getField("mp." + entry.getKey() + suffix).setValue(money(row.path(entry.getValue()).asLong()));
                    }
                }
                if (row.path("saldo").asBoolean()) {
                    var field = form.getField("mp.sceg" + suffix);
                    field.getCOSObject().setName(org.apache.pdfbox.cos.COSName.V, "sal");
                    for (int i : new int[]{3, 7}) {
                        field.getWidgets().get(i).setAppearanceState("sal");
                    }
                }
            }
            form.getField("mp.tot").setValue(money(data.path("saldoFinaleCentesimi").asLong()));
            pdf.save(args[2]);
        }
    }

    private static String money(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',');
    }
}
