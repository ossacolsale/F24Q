package it.f24q;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static it.f24q.Telematic.obj;
import static org.junit.jupiter.api.Assertions.*;

final class PdfImportTest {
    @Test
    void importsMappedValuesOnlyWhenAcroFormAppearanceCorresponds() throws Exception {
        var adapter = new PdfAcroForm();
        var fixture = fixture(false);
        var output = adapter.read(fixture.bytes(), fixture.mapping());
        assertEquals("SNTSMP80A42H501J", output.single().at("/contribuente/codiceFiscale").asText());
        assertEquals(123_450, output.single().at("/righe/0/debitoCentesimi").asLong());
        assertEquals(5, output.context().at("/reportImportazione/recuperati").size());
        assertEquals(1, output.context().at("/reportImportazione/mancanti").size());
        var stale = fixture(true);
        assertEquals("AMBIGUOUS_PDF_FIELD", assertThrows(ConversionError.class,
                () -> adapter.read(stale.bytes(), stale.mapping())).code);
    }

    @Test
    void requiresMappingAndRejectsUnmappedOrConflictingFields() throws Exception {
        var adapter = new PdfAcroForm();
        var fixture = fixture(false);
        var map = fixture.mapping();
        assertEquals("MISSING_PDF_MAPPING", assertThrows(ConversionError.class,
                () -> adapter.read(fixture.bytes())).code);
        ((ObjectNode) map.get("campi")).remove("codice");
        assertEquals("UNMAPPED_PDF_FIELD", assertThrows(ConversionError.class,
                () -> adapter.read(fixture.bytes(), map)).code);
        ((ObjectNode) map.get("campi")).putObject("codice").put("percorso", "righe.1.sezione")
                .put("tipo", "testo");
        assertEquals("AMBIGUOUS_PDF_FIELD", assertThrows(ConversionError.class,
                () -> adapter.read(fixture.bytes(), map)).code);
    }

    @Test
    @EnabledIfSystemProperty(named = "f24q.template", matches = ".*\\S.*")
    void demoRefusesAVisibleFrontAlteredAfterPrinting() throws Exception {
        var data = InteroperabilityTest.example();
        byte[] original = PdfDemo.render(data, Wire.encode(data));
        assertEquals(data, PdfDemo.importDemo(original).single());
        try (var pdf = Loader.loadPDF(original); var buffer = new ByteArrayOutputStream()) {
            try (var stream = new PDPageContentStream(pdf, pdf.getPage(0),
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                stream.addRect(90, 500, 20, 15);
                stream.fill();
            }
            pdf.save(buffer);
            assertEquals("PDF_FRONT_MISMATCH", assertThrows(ConversionError.class,
                    () -> PdfDemo.importDemo(buffer.toByteArray())).code);
        }
    }

    private record Fixture(byte[] bytes, ObjectNode mapping) {}
    private record Cell(String name, String path, String type, String value) {}

    private static Fixture fixture(boolean stale) throws Exception {
        var options = obj();
        var mappings = options.putObject("campi");
        try (var pdf = new PDDocument(); var buffer = new ByteArrayOutputStream()) {
            var page = new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            var form = new PDAcroForm(pdf);
            pdf.getDocumentCatalog().setAcroForm(form);
            var resources = new PDResources();
            resources.put(COSName.getPDFName("Helv"), new PDType1Font(Standard14Fonts.FontName.HELVETICA));
            form.setDefaultResources(resources);
            form.setDefaultAppearance("/Helv 11 Tf 0 g");
            int y = 750;
            for (Cell cell : List.of(
                    new Cell("codice", "contribuente.codiceFiscale", "testo", "SNTSMP80A42H501J"),
                    new Cell("sezione", "righe.1.sezione", "testo", "ER"),
                    new Cell("tributo", "righe.1.codiceTributo", "testo", "4001"),
                    new Cell("debito", "righe.1.debitoCentesimi", "euro-it", "1.234,50"),
                    new Cell("saldo", "saldoFinaleCentesimi", "intero", "123450"))) {
                var field = new PDTextField(form);
                field.setPartialName(cell.name());
                form.getFields().add(field);
                var widget = field.getWidgets().get(0);
                widget.setRectangle(new PDRectangle(60, y, 230, 22));
                widget.setPage(page);
                page.getAnnotations().add(widget);
                field.setValue(cell.value());
                if (stale && cell.name().equals("debito")) {
                    field.getCOSObject().setString(COSName.V, "1.234,60");
                }
                mappings.putObject(cell.name()).put("percorso", cell.path()).put("tipo", cell.type());
                y -= 40;
            }
            mappings.putObject("nomeAssente").put("percorso", "contribuente.nome").put("tipo", "testo");
            pdf.save(buffer);
            return new Fixture(buffer.toByteArray(), options);
        }
    }
}
