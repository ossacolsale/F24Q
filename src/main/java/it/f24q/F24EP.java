package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static it.f24q.Telematic.*;

/** Modello D v. 2016, ente in proprio, IMU/TARI e crediti documentati, a saldo zero. */
final class F24EP implements FormatAdapter {
    private static final int WIDTH = 1898;
    private static final String END = "\r\n";
    private static final int FIRST_ROW = 123;
    private static final int ROW_WIDTH = 71;
    private static final int SLOTS = 22;
    private static final String ZERO_AMOUNT = "0".repeat(15);
    private static final FormatSpec SPEC = new FormatSpec("f24ep-zero-2016",
            "2015/154279 · allegato 2, modello D v. 2016", "experimental-historical", "sample-passed",
            "import/export", "Ente in proprio, IMU/TARI e crediti selezionati, saldo zero, senza coordinate", 8 * 1024 * 1024);

    @Override public FormatSpec spec() { return SPEC; }

    @Override public boolean recognizes(byte[] bytes) {
        return bytes.length >= 20 && bytes[0] == 'A'
                && new String(bytes, 15, 5, StandardCharsets.US_ASCII).equals("F24EP");
    }

    @Override public Conversion read(byte[] bytes) {
        var records = FixedRecord.read(bytes, WIDTH, END);
        if (records.size() < 4) throw invalidSequence();
        var header = records.get(0);
        start(header, "A");
        header.expect(16, "F24EP14");
        String code = entityCode(header.text(23, 16));
        String name = header.text(216, 60);
        header.expect(522, "001");
        long declaredGroups = header.number(525, 3);
        var context = obj().put("formato", SPEC.id()).put("accettaSpecifiche", true);
        present(context, "campoUtente", header.text(528, 100));
        header.expect(628, "1");
        header.finish();

        var groups = context.putArray("gruppi");
        var documents = new ArrayList<JsonNode>();
        int cursor = 1;
        while (cursor < records.size() - 1) {
            var group = records.get(cursor++);
            int progress = groups.size() + 1;
            start(group, "M");
            group.expect(2, code);
            group.expect(18, FixedRecord.padded(8, progress, "M.progressivo"));
            group.expect(91, "E");
            equal(name, group.text(518, 55), "M.denominazione");
            group.expect(1768, "14" + code);
            group.expect(1783, "00");
            group.expect(1786, "0000000000");
            String email = email(group.text(1809, 60));
            group.expect(1869, "EURO");
            equal("0,00", group.text(1873, 15), "M.saldo");
            String date = date(group.text(1888, 10), DAY, "M.dataVersamento");
            group.finish();
            int count = 0;
            while (cursor < records.size() - 1 && records.get(cursor).peek(1) == 'V') {
                documents.add(readDelegation(records.get(cursor++), code, name, date, progress));
                count++;
                if (count > 999) throw invalidSequence();
            }
            if (count == 0) throw invalidSequence();
            groups.addObject().put("numeroDeleghe", count).put("emailEnte", email);
        }
        if (groups.size() != declaredGroups) throw invalidSequence();
        var trailer = records.get(records.size() - 1);
        start(trailer, "Z");
        trailer.expect(16, FixedRecord.padded(9, documents.size(), "Z.numeroV"));
        trailer.expect(25, FixedRecord.padded(9, groups.size(), "Z.numeroM"));
        trailer.finish();
        return new Conversion(documents, context, List.of("F24EP, profilo sperimentale a saldo zero"));
    }

    @Override public byte[] write(Conversion input) {
        if (input.delegations().isEmpty()) throw invalidSequence();
        var context = input.context();
        fields(context, "contesto", "formato", "accettaSpecifiche", "campoUtente", "gruppi");
        if (context.has("formato")) equal(SPEC.id(), text(context, "formato"), "contesto.formato");
        if (!context.path("accettaSpecifiche").isBoolean() || !context.path("accettaSpecifiche").booleanValue()) {
            throw error("MISSING_FIELD", "contesto.accettaSpecifiche", "Attesa conferma esplicita nel contesto");
        }
        var groups = context.path("gruppi");
        if (!groups.isArray() || groups.isEmpty() || groups.size() > 999) {
            throw error("INVALID_CONTEXT", "contesto.gruppi", "Atteso un array da uno a 999 gruppi");
        }
        if ((input.delegations().size() + (long) groups.size() + 2) * (WIDTH + END.length()) > SPEC.maxBytes()) {
            throw error("OUTPUT_LIMIT", "fornitura", "La fornitura supera il limite F24EP");
        }
        var entity = input.delegations().get(0).get("contribuente");
        String code = entityCode(required(entity, "codiceFiscale"));
        String name = required(entity, "denominazione");

        var records = new ArrayList<FixedRecord>();
        var header = make("A");
        header.put(16, "F24EP14");
        header.put(23, 16, code);
        header.put(216, 60, name);
        header.put(522, "001");
        header.num(525, 3, groups.size());
        header.put(528, 100, text(context, "campoUtente"));
        header.put(628, "1");
        records.add(header);

        int cursor = 0;
        for (int i = 0; i < groups.size(); i++) {
            var config = groups.get(i);
            fields(config, "contesto.gruppi", "numeroDeleghe", "emailEnte");
            var count = config.path("numeroDeleghe");
            int available = input.delegations().size() - cursor;
            if (!count.isIntegralNumber() || !count.canConvertToInt() || count.intValue() < 1
                    || count.intValue() > Math.min(999, available)) throw invalidSequence();
            var sample = input.delegations().get(cursor);
            String date = required(sample, "dataVersamento");
            var group = make("M");
            group.put(2, code);
            group.num(18, 8, i + 1L);
            group.put(91, "E");
            group.put(518, 55, name);
            group.put(1768, "14" + code);
            group.put(1783, "00");
            group.put(1786, "0000000000");
            group.put(1809, 60, email(required(config, "emailEnte")));
            group.put(1869, "EURO0,00");
            group.put(1888, formattedDate(sample, "dataVersamento", DAY));
            records.add(group);
            for (int j = 0; j < count.intValue(); j++) {
                var document = input.delegations().get(cursor++);
                equal(code, required(document.get("contribuente"), "codiceFiscale"), "M.codiceFiscale");
                equal(name, required(document.get("contribuente"), "denominazione"), "M.denominazione");
                equal(date, required(document, "dataVersamento"), "M.dataVersamento");
                records.add(writeDelegation(document, code, i + 1));
            }
        }
        if (cursor != input.delegations().size()) throw invalidSequence();
        var trailer = make("Z");
        trailer.num(16, 9, cursor);
        trailer.num(25, 9, groups.size());
        records.add(trailer);

        byte[] encoded = FixedRecord.write(records, END);
        var recovered = read(encoded).delegations();
        for (int i = 0; i < cursor; i++) {
            var paths = differences(input.delegations().get(i), recovered.get(i));
            if (!paths.isEmpty()) throw outside("delega " + (i + 1) + " " + String.join(", ", paths));
        }
        return encoded;
    }

    private static ObjectNode readDelegation(FixedRecord record, String code, String name,
                                             String paymentDate, int progress) {
        start(record, "V");
        record.expect(2, code);
        record.expect(18, FixedRecord.padded(8, progress, "V.progressivo"));
        record.expect(90, "D");
        record.expect(94, "0".repeat(11));
        var data = obj().put("schemaVersion", 1).put("dataVersamento", paymentDate);
        data.putObject("contribuente").put("codiceFiscale", code).put("denominazione", name);
        var rows = data.putArray("righe");
        long debit = 0;
        long credit = 0;
        boolean gap = false;
        for (int slot = 0; slot < SLOTS; slot++) {
            int pos = FIRST_ROW + ROW_WIDTH * slot;
            if (record.peek(pos) == ' ') {
                record.expect(pos + 41, ZERO_AMOUNT + ZERO_AMOUNT);
                gap = true;
                continue;
            }
            if (gap || slot >= 10) throw outside("V.righi");
            var row = rows.addObject();
            String tax = record.text(pos + 1, 6);
            String type = type(tax);
            record.expect(pos, type);
            row.put("sezione", section(type)).put("codiceTributo", tax);
            present(row, "codiceEnte", taxEntity(type, record.text(pos + 7, 5)));
            long amountDebit = record.number(pos + 41, 15);
            long amountCredit = record.number(pos + 56, 15);
            String refA = record.text(pos + 29, 6);
            String refB = record.text(pos + 35, 6);
            if (localDebit(type)) {
                if (amountDebit == 0 || amountCredit != 0) throw outside("V.importo IMU/TARI");
                row.put("debitoCentesimi", amountDebit);
                readLocalReferences(row, type, refA, refB);
            } else {
                if (!refA.isEmpty() || amountDebit != 0 || amountCredit == 0) throw outside("V.riferimentoA o credito");
                row.put("creditoCentesimi", amountCredit).put("annoRiferimento", year(refB));
            }
            debit += amountDebit;
            credit += amountCredit;
        }
        zeroBalance(debit, credit);
        record.expect(1743, FixedRecord.padded(15, debit, "V.totaleDebito")
                + FixedRecord.padded(15, credit, "V.totaleCredito") + "P" + ZERO_AMOUNT);
        record.expect(1793, ZERO_AMOUNT);
        record.expect(1808, formattedDate(data, "dataVersamento", DMY));
        record.finish();
        data.put("saldoFinaleCentesimi", 0);
        FiscalChecks.validate(data);
        return data;
    }

    private static FixedRecord writeDelegation(JsonNode data, String code, int progress) {
        if (data.path("saldoFinaleCentesimi").longValue() != 0) throw outside("saldoFinaleCentesimi");
        var record = make("V");
        record.put(2, code);
        record.num(18, 8, progress);
        record.put(90, "D");
        record.put(94, "0".repeat(11));
        long debit = 0;
        long credit = 0;
        var rows = data.path("righe");
        for (int slot = 0; slot < SLOTS; slot++) {
            int pos = FIRST_ROW + ROW_WIDTH * slot;
            long amountDebit = 0;
            long amountCredit = 0;
            if (slot < rows.size()) {
                var row = rows.get(slot);
                String tax = required(row, "codiceTributo");
                String type = type(tax);
                equal(section(type), required(row, "sezione"), "righe.sezione");
                record.put(pos, type);
                record.put(pos + 1, 6, tax);
                record.put(pos + 7, 5, taxEntity(type, text(row, "codiceEnte")));
                String year = year(required(row, "annoRiferimento"));
                if (localDebit(type)) {
                    amountDebit = row.path("debitoCentesimi").longValue();
                    if (amountDebit == 0) throw outside("righe.debitoCentesimi");
                    writeLocalReferences(row, type, year, record, pos);
                } else {
                    amountCredit = row.path("creditoCentesimi").longValue();
                    if (amountCredit == 0) throw outside("righe.creditoCentesimi");
                    record.put(pos + 35, 6, year);
                }
            }
            record.num(pos + 41, 15, amountDebit);
            record.num(pos + 56, 15, amountCredit);
            debit += amountDebit;
            credit += amountCredit;
        }
        zeroBalance(debit, credit);
        record.num(1743, 15, debit);
        record.num(1758, 15, credit);
        record.put(1773, "P" + ZERO_AMOUNT);
        record.put(1793, ZERO_AMOUNT);
        record.put(1808, formattedDate(data, "dataVersamento", DMY));
        return record;
    }

    private static String imuReference(JsonNode row) {
        for (String flag : FLAGS) {
            if (!row.path(flag).isBoolean()) throw outside("righe." + flag);
        }
        boolean advance = row.path("acconto").booleanValue();
        boolean balance = row.path("saldo").booleanValue();
        int count = row.path("numeroImmobili").intValue();
        if ((!advance && !balance) || count < 1) throw outside("righe.acconto/saldo/numeroImmobili");
        return (advance ? (balance ? "U" : "A") : "S") + (row.path("ravv").booleanValue() ? "R" : "N")
                + (row.path("immobVariati").booleanValue() ? "V" : "N") + FixedRecord.padded(3, count, "numeroImmobili");
    }

    private static void readLocalReferences(ObjectNode row, String type, String refA, String refB) {
        if (type.equals("G")) {
            if (!refA.matches("[ASU][RN][VN][0-9]{3}") || refA.endsWith("000")) throw outside("V.riferimentoA IMU");
            row.put("annoRiferimento", year(refB));
            row.put("numeroImmobili", Integer.parseInt(refA.substring(3)));
            row.put("acconto", refA.charAt(0) != 'S').put("saldo", refA.charAt(0) != 'A');
            row.put("ravv", refA.charAt(1) == 'R').put("immobVariati", refA.charAt(2) == 'V');
            return;
        }
        if (!refA.matches("(?:RA|00)[0-9]{4}") || !refB.matches("[0-9]{6}") || refB.endsWith("00")) {
            throw outside("V.riferimenti TARI");
        }
        row.put("annoRiferimento", year(refA.substring(2))).put("ravv", refA.startsWith("RA"));
        row.put("rateazioneMeseRif", installment(refB.substring(0, 4)));
        row.put("numeroImmobili", Integer.parseInt(refB.substring(4)));
    }

    private static void writeLocalReferences(JsonNode row, String type, String year, FixedRecord record, int pos) {
        if (type.equals("G")) {
            record.put(pos + 29, imuReference(row));
            record.put(pos + 35, 6, year);
            return;
        }
        int count = row.path("numeroImmobili").intValue();
        if (!row.path("ravv").isBoolean() || count < 1 || count > 99) throw outside("righe.ravv/numeroImmobili TARI");
        record.put(pos + 29, (row.path("ravv").booleanValue() ? "RA" : "00") + year);
        record.put(pos + 35, installment(required(row, "rateazioneMeseRif")) + FixedRecord.padded(2, count, "numeroImmobili"));
    }

    private static String installment(String value) {
        if (!value.matches("[0-9]{4}")) throw outside("righe.rateazioneMeseRif");
        int current = Integer.parseInt(value.substring(0, 2));
        int total = Integer.parseInt(value.substring(2));
        if (current == 0 || current > total) throw outside("righe.rateazioneMeseRif");
        return value;
    }

    private static boolean localDebit(String type) { return type.equals("G") || type.equals("5"); }

    private static String type(String tax) {
        if (tax.matches("35[0-9]E")) return "G";
        return switch (tax) {
            case "365E", "368E" -> "5";
            case "150E", "151E", "152E", "155E", "156E", "157E", "158E", "159E", "166E", "167E", "168E" -> "F";
            case "153E", "160E" -> "R";
            case "154E", "161E" -> "S";
            default -> throw outside("righe.codiceTributo");
        };
    }

    private static String section(String type) {
        return switch (type) {
            case "F" -> "ER";
            case "R" -> "RG";
            default -> "EL";
        };
    }

    private static String taxEntity(String type, String entity) {
        String pattern = switch (type) {
            case "F" -> "";
            case "R" -> "0[1-9]|1[0-9]|2[01]";
            default -> "[A-Z][0-9]{3}";
        };
        if (!entity.matches(pattern)) throw outside("righe.codiceEnte");
        return entity;
    }

    private static String year(String value) {
        if (!value.matches("[0-9]{4}") || value.equals("0000")) throw outside("righe.annoRiferimento");
        return value;
    }

    private static void zeroBalance(long debit, long credit) {
        if (debit == 0 || debit != credit) throw outside("saldoFinaleCentesimi");
    }

    private static String entityCode(String code) {
        if (!code.matches("[0-9]{11}")) throw outside("contribuente.codiceFiscale");
        FiscalChecks.code(code, "contribuente.codiceFiscale");
        return code;
    }

    private static String email(String value) {
        if (!value.matches("[^ @]+@[^ @]+\\.[^ @]+")) throw error("INVALID_FIELD", "contesto.emailEnte", "Atteso il recapito dell’ente");
        return value;
    }

    private static FixedRecord make(String kind) {
        var record = new FixedRecord(WIDTH, kind);
        record.put(1, kind);
        record.put(WIDTH, "A");
        return record;
    }

    private static void start(FixedRecord record, String kind) {
        record.expect(1, kind);
        record.expect(WIDTH, "A");
    }

    private static ConversionError invalidSequence() {
        return error("INVALID_SEQUENCE", "fornitura F24EP", "Sequenza, gruppi o numero di deleghe non conformi");
    }

    private static ConversionError outside(String field) {
        return error("UNREPRESENTABLE", field, "Valore fuori dal profilo F24EP in proprio a saldo zero");
    }
}
