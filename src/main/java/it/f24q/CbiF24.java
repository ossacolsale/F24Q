package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static it.f24q.Telematic.*;

/** Profilo storico, sezione 7.1 CBI-F24-001 v6.15. */
final class CbiF24 implements FormatAdapter {
    static final String ID = "cbi-f24-f4-2015";
    private static final int WIDTH = 120;
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final FormatSpec SPEC = new FormatSpec(ID, "CBI-F24-001 6.15 · F4/EF",
            "experimental-historical", "not-run", "import/export",
            "ER, RG, EL; solo saldo positivo; attestazione destinatario 1", 8 * 1024 * 1024);

    private enum Section {
        ER("01", "02", 13, 15, 13, 6), RG("05", "06", 15, 17, 15, 4),
        EL("07", "08", 17, 19, 17, 4);
        final String row;
        final String total;
        final int rowNumber;
        final int tax;
        final int totalStart;
        final int max;

        Section(String row, String total, int rowNumber, int tax, int totalStart, int max) {
            this.row = row;
            this.total = total;
            this.rowNumber = rowNumber;
            this.tax = tax;
            this.totalStart = totalStart;
            this.max = max;
        }
    }

    @Override public FormatSpec spec() {
        return SPEC;
    }

    @Override public boolean recognizes(byte[] input) {
        return input.length >= WIDTH && input[0] == ' ' && input[1] == 'F' && input[2] == '4';
    }

    @Override public Conversion read(byte[] bytes) {
        List<FixedRecord> records = FixedRecord.read(bytes, WIDTH, lineSeparator(bytes));
        if (records.size() < 8) {
            throw error("INVALID_SEQUENCE", "F4/EF", "Fornitura CBI incompleta");
        }
        var header = records.get(0);
        header.expect(2, "F4");
        ObjectNode context = obj().put("formato", ID);
        readEnvelope(header, context);
        header.expect(105, "2$");
        context.put("veicolatore", header.text(107, 5));
        header.expect(114, "E");
        header.finish();
        checkEnvelope(context);
        context.put("terminatoriCRLF", !lineSeparator(bytes).isEmpty());
        var cursor = new Cursor(records);
        var delegations = new ArrayList<JsonNode>();
        var details = context.putArray("deleghe");
        long total = 0;
        long protocol = 0;
        String abiAttestazione = null;
        while (cursor.hasDetail()) {
            int ordinal = delegations.size() + 1;
            ObjectNode detail = details.addObject();
            ObjectNode delegation = obj().put("schemaVersion", 1);
            long nextProtocol = read10(cursor.next(), delegation, detail, ordinal);
            if (nextProtocol <= protocol) {
                throw error("INVALID_SEQUENCE", "10.protocollo", "Protocolli non crescenti");
            }
            protocol = nextProtocol;
            read20(cursor.next(), delegation, detail, ordinal);
            checkDates(context, delegation);
            Totals totals = readTaxes(cursor, delegation, detail, ordinal);
            readPayment(cursor.next(), delegation, detail, context, totals, ordinal);
            readReceipt(cursor.next(), detail, ordinal);
            checkPayment(delegation, detail, context, totals);
            String abi = detail.path("abiAttestazione").asText();
            if (abiAttestazione != null) {
                equal(abi, abiAttestazione, "50-02.abi");
            }
            abiAttestazione = abi;
            FiscalChecks.validate(delegation);
            total = Math.addExact(total, totals.balance());
            delegations.add(delegation);
        }
        var footer = records.get(records.size() - 1);
        footer.expect(2, "EF");
        var bottom = obj();
        readEnvelope(footer, bottom);
        for (String field : List.of("mittente", "ricevente", "creazione", "supporto", "riferimenti")) {
            equal(text(bottom, field), text(context, field), "F4/EF." + field);
        }
        footer.expect(46, FixedRecord.padded(7, delegations.size(), "EF.numeroDeleghe"));
        footer.expect(53, FixedRecord.padded(15, total, "EF.totale"));
        footer.expect(68, "0".repeat(15));
        footer.expect(83, FixedRecord.padded(7, records.size(), "EF.numeroRecord"));
        footer.expect(114, "E");
        footer.finish();
        return new Conversion(delegations, context, List.of("CBI storico, senza convalida bancaria"));
    }

    @Override public byte[] write(Conversion batch) {
        validate(batch);
        JsonNode context = batch.context();
        fields(context, "contesto", "formato", "mittente", "ricevente", "creazione", "supporto",
                "riferimenti", "veicolatore", "terminatoriCRLF", "deleghe");
        if (context.has("formato")) {
            equal(text(context, "formato"), ID, "contesto.formato");
        }
        checkEnvelope(context);
        JsonNode details = context.path("deleghe");
        if (!details.isArray() || details.isEmpty() || details.size() != batch.delegations().size()) {
            throw error("INVALID_CONTEXT", "contesto.deleghe", "Serve il contesto locale di ciascuna delega");
        }
        if (context.has("terminatoriCRLF") && !context.get("terminatoriCRLF").isBoolean()) {
            throw error("INVALID_CONTEXT", "contesto.terminatoriCRLF", "Atteso un booleano");
        }
        String separator = context.path("terminatoriCRLF").asBoolean() ? "\r\n" : "";
        var records = new ArrayList<FixedRecord>();
        var head = envelope("F4", context);
        head.put(105, "2$");
        head.put(107, required(context, "veicolatore"));
        records.add(head);
        long sum = 0;
        for (int index = 0; index < details.size(); index++) {
            JsonNode detail = details.get(index);
            fields(detail, "contesto.deleghe", "protocollo", "aziendaAnnoDiverso",
                    "ufficioRighe", "attoRighe", "operazioneRighe", "cab", "conto", "cin",
                    "flagFirmatario", "titolare", "tipoTitolare", "paese", "checkDigit",
                    "mittenteFisico", "abiAttestazione", "cabAttestazione", "codiceCliente",
                    "denominazioneAttestazione");
            JsonNode data = batch.delegations().get(index);
            checkDates(context, data);
            int ordinal = index + 1;
            records.add(write10(data, detail, ordinal));
            records.add(write20(data, detail, ordinal));
            Totals totals = writeTaxes(records, data, detail, ordinal);
            records.add(writePayment(data, detail, context, totals, ordinal));
            records.add(writeReceipt(detail, ordinal));
            if ((records.size() + 1L) * (WIDTH + separator.length()) > SPEC.maxBytes()) {
                throw error("OUTPUT_LIMIT", "fornitura", "La fornitura supera il limite CBI");
            }
            sum = Math.addExact(sum, totals.balance());
        }
        var footer = envelope("EF", context);
        footer.num(46, 7, details.size());
        footer.num(53, 15, sum);
        footer.num(68, 15, 0);
        footer.num(83, 7, records.size() + 1);
        records.add(footer);
        byte[] bytes = FixedRecord.write(records, separator);
        lossless(batch.delegations(), read(bytes).delegations());
        return bytes;
    }

    @Override public void validate(Conversion batch) {
        batch.delegations().forEach(FiscalChecks::validate);
    }

    private static String lineSeparator(byte[] input) {
        return input.length > WIDTH + 1 && input[WIDTH] == '\r' && input[WIDTH + 1] == '\n' ? "\r\n" : "";
    }

    private static void readEnvelope(FixedRecord record, ObjectNode out) {
        out.put("mittente", record.text(4, 5)).put("ricevente", record.digits(9, 5))
                .put("creazione", record.digits(14, 6)).put("supporto", record.text(20, 20));
        present(out, "riferimenti", record.text(40, 6));
    }

    private static FixedRecord envelope(String code, JsonNode context) {
        var record = new FixedRecord(WIDTH, code);
        record.put(2, code);
        record.put(4, required(context, "mittente"));
        record.put(9, required(context, "ricevente"));
        record.put(14, required(context, "creazione"));
        record.put(20, 20, required(context, "supporto"));
        record.put(40, 6, text(context, "riferimenti"));
        record.put(114, "E");
        return record;
    }

    private static void checkEnvelope(JsonNode context) {
        pattern(context, "mittente", "[A-Z0-9]{5}");
        pattern(context, "ricevente", "[0-9]{5}");
        pattern(context, "creazione", "[0-9]{6}");
        pattern(context, "veicolatore", "[A-Z0-9]{5}");
        required(context, "supporto");
    }

    private static void checkDates(JsonNode context, JsonNode data) {
        String raw = required(context, "creazione");
        LocalDate payment = LocalDate.parse(required(data, "dataVersamento"));
        String year = String.format(java.util.Locale.ROOT, "%02d", payment.getYear() / 100);
        LocalDate created = LocalDate.parse(date(raw.substring(0, 4) + year + raw.substring(4),
                DMY, "F4.creazione"));
        if (created.isAfter(payment)) {
            throw error("INCONSISTENT", "F4.creazione", "Creazione successiva alla data di pagamento");
        }
    }

    private static long read10(FixedRecord record, ObjectNode data, ObjectNode detail, int ordinal) {
        expect(record, "10", "", ordinal);
        var person = data.putObject("contribuente").put("codiceFiscale", record.text(11, 16));
        if (person.path("codiceFiscale").asText().length() == 16) {
            person.put("cognome", record.text(27, 24)).put("nome", record.text(51, 20))
                    .put("sesso", record.text(71, 1)).put("comuneNascita", record.text(72, 25))
                    .put("provinciaNascita", record.text(97, 2))
                    .put("dataNascita", date(record.digits(99, 8), YMD, "10.dataNascita"));
        } else {
            person.put("denominazione", record.text(27, 44));
            record.expect(99, "00000000");
        }
        String protocol = record.digits(107, 7);
        detail.put("protocollo", protocol);
        record.finish();
        return Long.parseLong(protocol);
    }

    private static FixedRecord write10(JsonNode data, JsonNode detail, int ordinal) {
        var record = detail("10", "", ordinal);
        JsonNode person = data.path("contribuente");
        String cf = required(person, "codiceFiscale");
        record.put(11, 16, cf);
        if (cf.length() == 16) {
            record.put(27, 24, required(person, "cognome"));
            record.put(51, 20, required(person, "nome"));
            record.put(71, required(person, "sesso"));
            record.put(72, 25, required(person, "comuneNascita"));
            record.put(97, pattern(person, "provinciaNascita", "[A-Z]{2}"));
            record.put(99, formattedDate(person, "dataNascita", YMD));
        } else {
            record.put(27, 44, required(person, "denominazione"));
            record.put(99, "00000000");
        }
        record.put(107, pattern(detail, "protocollo", "[0-9]{7}"));
        return record;
    }

    private static void read20(FixedRecord record, ObjectNode data, ObjectNode detail, int ordinal) {
        expect(record, "20", "", ordinal);
        data.putObject("indirizzi").putObject("domicilioFiscale")
                .put("comune", record.text(11, 25)).put("provincia", record.text(36, 2))
                .put("via", record.text(38, 35));
        data.put("dataVersamento", date(record.digits(73, 8), YMD, "20.dataPagamento"));
        String exercise = record.digits(81, 1);
        if (exercise.equals("1") && data.at("/contribuente/codiceFiscale").asText().length() == 11) {
            detail.put("aziendaAnnoDiverso", true);
        } else {
            equal(exercise, "0", "20.flagAnno");
        }
        String cf = record.text(82, 16);
        String role = record.text(98, 2);
        if (!cf.isEmpty() || !role.isEmpty()) {
            data.putObject("coobbligato").put("codiceFiscale", cf).put("codiceIdentificativo", role);
        }
        record.finish();
    }

    private static FixedRecord write20(JsonNode data, JsonNode options, int ordinal) {
        var record = detail("20", "", ordinal);
        JsonNode address = data.at("/indirizzi/domicilioFiscale");
        record.put(11, 25, required(address, "comune"));
        record.put(36, pattern(address, "provincia", "[A-Z]{2}"));
        record.put(38, 35, required(address, "via"));
        record.put(73, formattedDate(data, "dataVersamento", YMD));
        if (options.has("aziendaAnnoDiverso") && !options.get("aziendaAnnoDiverso").isBoolean()) {
            throw error("INVALID_CONTEXT", "aziendaAnnoDiverso", "Atteso booleano");
        }
        record.put(81, options.path("aziendaAnnoDiverso").asBoolean() ? "1" : "0");
        record.put(82, 16, text(data.path("coobbligato"), "codiceFiscale"));
        record.put(98, 2, text(data.path("coobbligato"), "codiceIdentificativo"));
        return record;
    }

    private static Totals readTaxes(Cursor cursor, ObjectNode data, ObjectNode metadata, int delegation) {
        var rows = data.putArray("righe");
        Totals overall = Totals.ZERO;
        for (Section section : Section.values()) {
            int index = 0;
            int deductions = 0;
            Totals totals = Totals.ZERO;
            while (cursor.matches("40", section.row)) {
                if (++index > section.max) {
                    throw error("UNREPRESENTABLE", section.name(), "Troppi righi per sezione");
                }
                FixedRecord record = cursor.next();
                expect(record, "40", section.row, delegation);
                record.expect(section.rowNumber, FixedRecord.padded(2, index, "40.progressivoTributo"));
                int reference = section.tax + 4;
                String ref = record.raw(reference, 8);
                if (!ref.equals("00000000")) {
                    throw error("UNREPRESENTABLE", "40.riferimenti",
                            "Riferimento valorizzato: serve la tabella CBI applicabile al tributo");
                }
                ObjectNode row = rows.addObject().put("sezione", section.name())
                        .put("codiceTributo", record.text(section.tax, 4));
                amount(row, record.number(reference + 8, 15), record.number(reference + 23, 15));
                switch (section) {
                    case ER -> {
                        commonField(data, metadata, "codiceUfficio", "ufficioRighe", record.text(57, 3), index);
                        String act = record.digits(60, 11);
                        commonField(data, metadata, "codiceAtto", "attoRighe",
                                act.equals("00000000000") ? "" : act, index);
                    }
                    case RG -> row.put("codiceEnte", region(record.digits(13, 2)));
                    case EL -> {
                        row.put("codiceEnte", record.text(13, 4));
                        for (int flag = 0; flag < FLAGS.size(); flag++) {
                            String value = record.digits(61 + flag, 1);
                            if (value.equals("1")) {
                                row.put(FLAGS.get(flag), true);
                            } else {
                                equal(value, "0", "40-07." + FLAGS.get(flag));
                            }
                        }
                        long buildings = record.number(65, 3);
                        long deduction = record.number(68, 15);
                        if (buildings > 0) {
                            row.put("numeroImmobili", buildings);
                        }
                        if (deduction > 0) {
                            row.put("detrazioneCentesimi", deduction);
                            deductions++;
                        }
                        commonField(data, metadata, "identificativoOperazione", "operazioneRighe",
                                record.text(83, 18), index);
                    }
                }
                totals = totals.add(row);
                overall = overall.add(row);
                record.finish();
            }
            if (deductions > 1) {
                throw error("INVALID_RECORD", "40-07.detrazione", "Più di una detrazione");
            }
            if (index > 0) {
                FixedRecord summary = cursor.next();
                expect(summary, "40", section.total, delegation);
                int pos = section.totalStart;
                summary.expect(pos, FixedRecord.padded(15, totals.debit(), "40.totaleDebito"));
                summary.expect(pos + 15, FixedRecord.padded(15, totals.credit(), "40.totaleCredito"));
                summary.expect(pos + 30, totals.sign());
                summary.expect(pos + 31, FixedRecord.padded(15, Math.abs(totals.balance()), "40.saldo"));
                summary.finish();
            }
        }
        return overall;
    }

    private static Totals writeTaxes(List<FixedRecord> records, JsonNode data, JsonNode options, int delegation) {
        Totals overall = Totals.ZERO;
        for (Section section : Section.values()) {
            var rows = new ArrayList<JsonNode>();
            data.path("righe").forEach(row -> {
                if (row.path("sezione").asText().equals(section.name())) {
                    rows.add(row);
                }
            });
            if (rows.size() > section.max) {
                throw error("UNREPRESENTABLE", section.name(), "Troppi righi per sezione");
            }
            Set<Integer> offices = section == Section.ER
                    ? fieldRows(data, options, "codiceUfficio", "ufficioRighe", rows.size()) : Set.of();
            Set<Integer> acts = section == Section.ER
                    ? fieldRows(data, options, "codiceAtto", "attoRighe", rows.size()) : Set.of();
            Set<Integer> operations = section == Section.EL
                    ? fieldRows(data, options, "identificativoOperazione", "operazioneRighe", rows.size()) : Set.of();
            Totals totals = Totals.ZERO;
            for (int i = 0; i < rows.size(); i++) {
                JsonNode row = rows.get(i);
                int ordinal = i + 1;
                var record = detail("40", section.row, delegation);
                record.num(section.rowNumber, 2, ordinal);
                record.put(section.tax, 4, required(row, "codiceTributo"));
                if (row.has("rateazioneMeseRif") || row.has("annoRiferimento")) {
                    throw error("UNREPRESENTABLE", "40.riferimenti",
                            "Riferimento valorizzato: serve la tabella CBI applicabile al tributo");
                }
                int reference = section.tax + 4;
                record.put(reference, "00000000");
                record.num(reference + 8, 15, row.path("debitoCentesimi").asLong());
                record.num(reference + 23, 15, row.path("creditoCentesimi").asLong());
                switch (section) {
                    case ER -> {
                        record.put(57, 3, offices.contains(ordinal) ? text(data, "codiceUfficio") : "");
                        record.put(60, acts.contains(ordinal)
                                ? pattern(data, "codiceAtto", "[0-9]{11}") : "00000000000");
                    }
                    case RG -> record.put(13, region(pattern(row, "codiceEnte", "[0-9]{2}")));
                    case EL -> {
                        record.put(13, 4, required(row, "codiceEnte"));
                        for (int f = 0; f < FLAGS.size(); f++) {
                            record.num(61 + f, 1, row.path(FLAGS.get(f)).asBoolean() ? 1 : 0);
                        }
                        record.num(65, 3, row.path("numeroImmobili").asLong());
                        record.num(68, 15, row.path("detrazioneCentesimi").asLong());
                        record.put(83, 18, operations.contains(ordinal) ? text(data, "identificativoOperazione") : "");
                    }
                }
                totals = totals.add(row);
                overall = overall.add(row);
                records.add(record);
            }
            if (!rows.isEmpty()) {
                var summary = detail("40", section.total, delegation);
                int pos = section.totalStart;
                summary.num(pos, 15, totals.debit());
                summary.num(pos + 15, 15, totals.credit());
                summary.put(pos + 30, totals.sign());
                summary.num(pos + 31, 15, Math.abs(totals.balance()));
                records.add(summary);
            }
        }
        return overall;
    }

    private static String region(String value) {
        if (value.equals("00")) {
            throw error("INVALID_FIELD", "40-05.codiceEnte", "Codice regione non può essere nullo");
        }
        return value;
    }

    private static void commonField(ObjectNode data, ObjectNode options, String field, String indexes,
                                    String value, int index) {
        if (!value.isEmpty()) {
            if (data.has(field)) {
                equal(value, text(data, field), "40." + field);
            }
            data.put(field, value);
            options.withArray(indexes).add(index);
        }
    }

    private static Set<Integer> fieldRows(JsonNode data, JsonNode options, String field, String indexes, int size) {
        JsonNode selection = options.path(indexes);
        if (selection.isMissingNode()) {
            if (!data.has(field)) {
                return Set.of();
            }
            if (size == 1) {
                return Set.of(1);
            }
            throw error("MISSING_FIELD", "contesto." + indexes, "Indicare i righi cui applicare " + field);
        }
        if (!data.has(field) || !selection.isArray() || selection.isEmpty()) {
            throw error("INVALID_CONTEXT", "contesto." + indexes, "Selezione dei righi non valida");
        }
        var values = new java.util.HashSet<Integer>();
        for (JsonNode value : selection) {
            if (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < 1
                    || value.intValue() > size || !values.add(value.intValue())) {
                throw error("INVALID_CONTEXT", "contesto." + indexes, "Numero di rigo non valido o ripetuto");
            }
        }
        return values;
    }

    private static void readPayment(FixedRecord record, ObjectNode data, ObjectNode options,
                                    JsonNode context, Totals totals, int ordinal) {
        expect(record, "50", "01", ordinal);
        record.expect(13, required(context, "ricevente"));
        options.put("cab", record.digits(18, 5)).put("conto", record.text(23, 12));
        present(options, "cin", record.text(35, 1));
        record.expect(36, FixedRecord.padded(15, totals.balance(), "50-01.saldo"));
        data.put("saldoFinaleCentesimi", totals.balance());
        options.put("flagFirmatario", record.digits(51, 1));
        options.put("titolare", record.text(54, 16)).put("tipoTitolare", record.digits(70, 1));
        record.expect(71, formattedDate(data, "dataVersamento", YMD));
        record.expect(79, FixedRecord.padded(15, totals.credit(), "50-01.crediti"));
        record.expect(96, "3");
        present(options, "paese", record.text(97, 2));
        present(options, "checkDigit", record.text(99, 2));
        record.finish();
    }

    private static FixedRecord writePayment(JsonNode data, JsonNode options, JsonNode context,
                                            Totals totals, int ordinal) {
        checkPayment(data, options, context, totals);
        var record = detail("50", "01", ordinal);
        record.put(13, required(context, "ricevente"));
        record.put(18, required(options, "cab"));
        record.put(23, 12, required(options, "conto"));
        record.put(35, 1, text(options, "cin"));
        record.num(36, 15, totals.balance());
        record.put(51, required(options, "flagFirmatario"));
        record.put(54, 16, required(options, "titolare"));
        record.put(70, required(options, "tipoTitolare"));
        record.put(71, formattedDate(data, "dataVersamento", YMD));
        record.num(79, 15, totals.credit());
        record.put(96, "3");
        record.put(97, 2, text(options, "paese"));
        record.put(99, 2, text(options, "checkDigit"));
        return record;
    }

    private static void checkPayment(JsonNode data, JsonNode options, JsonNode context, Totals totals) {
        if (totals.balance() <= 0) {
            throw error("UNREPRESENTABLE", "50-01.saldo", "F4 storico richiede saldo strettamente positivo");
        }
        String abi = required(context, "ricevente");
        String cab = pattern(options, "cab", "[0-9]{5}");
        if (cab.equals("00000")) {
            throw error("BANK_FORMAT", "contesto.cab", "CAB non può essere nullo");
        }
        String account = pattern(options, "conto", "[A-Z0-9]{1,12}");
        String cin = text(options, "cin");
        String country = text(options, "paese");
        String check = text(options, "checkDigit");
        if (!cin.isEmpty()) {
            bban(abi, cab, account, cin);
        }
        if (!country.isEmpty() || !check.isEmpty()) {
            iban(country + check + cin + abi + cab + account);
        }
        String owner = required(options, "titolare");
        FiscalChecks.code(owner, "contesto.titolare");
        if (pattern(options, "tipoTitolare", "[23]").equals("2")) {
            equal(owner, data.at("/contribuente/codiceFiscale").asText(), "50-01.titolare");
        } else {
            equal(owner, required(options, "mittenteFisico"), "50-01.titolare");
        }
        String role = data.at("/coobbligato/codiceIdentificativo").asText();
        equal(pattern(options, "flagFirmatario", "[01]"),
                Set.of("02", "03", "07").contains(role) ? "1" : "0", "50-01.flagFirmatario");
    }

    private static void readReceipt(FixedRecord record, ObjectNode options, int ordinal) {
        expect(record, "50", "02", ordinal);
        options.put("mittenteFisico", record.text(13, 16)).put("abiAttestazione", record.digits(33, 5))
                .put("cabAttestazione", record.digits(38, 5));
        present(options, "codiceCliente", record.text(43, 20));
        if (record.peek(63) != '1') {
            throw error("UNREPRESENTABLE", "50-02.destinatario", "Supportata attestazione tipo 1");
        }
        record.expect(63, "1");
        present(options, "denominazioneAttestazione", record.text(64, 45));
        record.finish();
        FiscalChecks.code(options.path("mittenteFisico").asText(), "contesto.mittenteFisico");
    }

    private static FixedRecord writeReceipt(JsonNode options, int ordinal) {
        var record = detail("50", "02", ordinal);
        String sender = required(options, "mittenteFisico");
        FiscalChecks.code(sender, "contesto.mittenteFisico");
        record.put(13, 16, sender);
        record.put(33, pattern(options, "abiAttestazione", "[0-9]{5}"));
        record.put(38, pattern(options, "cabAttestazione", "[0-9]{5}"));
        record.put(43, 20, text(options, "codiceCliente"));
        record.put(63, "1");
        record.put(64, 45, text(options, "denominazioneAttestazione"));
        return record;
    }

    private static FixedRecord detail(String type, String subtype, int ordinal) {
        var record = new FixedRecord(WIDTH, type + "-" + subtype);
        record.put(2, type);
        record.num(4, 7, ordinal);
        if (!subtype.isEmpty()) {
            record.put(11, subtype);
        }
        return record;
    }

    private static void expect(FixedRecord record, String type, String subtype, int ordinal) {
        record.expect(2, type);
        record.expect(4, FixedRecord.padded(7, ordinal, "progressivoDelega"));
        if (!subtype.isEmpty()) {
            record.expect(11, subtype);
        }
    }

    private static String pattern(JsonNode options, String field, String regex) {
        String value = required(options, field);
        if (!value.matches(regex)) {
            throw error("INVALID_FIELD", field, "Campo fuori formato");
        }
        return value;
    }

    private static final class Cursor {
        private final List<FixedRecord> records;
        private int index = 1;

        Cursor(List<FixedRecord> records) {
            this.records = records;
        }

        boolean hasDetail() {
            return index < records.size() - 1;
        }

        boolean matches(String type, String subtype) {
            if (!hasDetail()) {
                return false;
            }
            var value = records.get(index);
            return value.peek(2) == type.charAt(0) && value.peek(3) == type.charAt(1)
                    && value.peek(11) == subtype.charAt(0) && value.peek(12) == subtype.charAt(1);
        }

        FixedRecord next() {
            if (!hasDetail()) {
                throw error("INVALID_SEQUENCE", "CBI", "Record di dettaglio mancante");
            }
            return records.get(index++);
        }
    }
}
