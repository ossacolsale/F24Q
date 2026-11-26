package it.f24q;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static it.f24q.CbiF24.WIDTH;
import static it.f24q.Telematic.obj;

/** Lettura diagnostica F4/EF, separata dall'adapter di conversione. */
final class CbiInspection {
    private static final int MAX_REPORTED_ISSUES = 10_000;
    private enum Section {
        ER(1, 13, 27, 13), INPS(3, 13, 52, 13), RG(5, 15, 29, 15),
        EL(7, 17, 31, 17), INAIL(9, 13, 41, 13), ALTRI_ENTI(11, 13, 49, 17),
        ACCISE(13, 13, 43, 13), ELIDE(17, 13, 41, 13);

        final int code;
        final int ordinal;
        final int amount;
        final int summary;

        Section(int code, int ordinal, int amount, int summary) {
            this.code = code;
            this.ordinal = ordinal;
            this.amount = amount;
            this.summary = summary;
        }

        boolean inV1() {
            return this == ER || this == RG || this == EL;
        }
    }

    private final ObjectNode report = obj();
    private final ObjectNode envelope = report.putObject("contenitore");
    private final ObjectNode specification = report.putObject("specificaStorica");
    private final ObjectNode model = report.putObject("modelloV1");
    private final ArrayNode issues = specification.putArray("anomalie");
    private final ObjectNode counts = envelope.putObject("conteggi");
    private final ArrayNode groups = report.putArray("deleghe");
    private final ObjectNode sections = report.putObject("sezioni");
    private final boolean fiscal;
    private boolean structure = true;
    private boolean unsupported;
    private int issueCount;
    private long protocol;
    private String receiptAbi;

    private CbiInspection(boolean fiscal) {
        this.fiscal = fiscal;
    }

    static ObjectNode inspect(byte[] input, boolean fiscal) {
        return new CbiInspection(fiscal).parse(input);
    }

    private ObjectNode parse(byte[] input) {
        model.put("stato", "indeterminato");
        specification.put("stato", "non-valutato").put("riferimento", "CBI-F24-001 6.15 §7.1");
        specification.putArray("limiti").add("Tabelle SIA, regole per tributo e verifiche del circuito non disponibili")
                .add("Per le sezioni diverse da Accise si leggono progressivi e importi, senza mappatura fiscale completa");
        envelope.put("stato", "non-riconosciuto").put("byte", input.length).put("larghezzaRecord", WIDTH);
        String separator = CbiF24.lineSeparator(input);
        boolean crlf = !separator.isEmpty();
        boolean noFinal = crlf && input.length % (WIDTH + 2) == WIDTH;
        List<FixedRecord> records;
        try {
            records = FixedRecord.read(input, WIDTH, separator, noFinal);
        } catch (ConversionError error) {
            envelope.put("campo", error.field).put("motivo", error.getMessage());
            return report;
        }
        envelope.put("record", records.size()).put("codifica", "ASCII stampabile")
                .put("delimitatore", crlf ? "CRLF" : "nessuno")
                .put("numeroDelimitatori", crlf ? records.size() - (noFinal ? 1 : 0) : 0)
                .put("terminatoreFinale", crlf && !noFinal);
        var head = at(records, 0);
        var tail = at(records, records.size() - 1);
        if (records.size() < 2 || !head.type.equals("F4") || !tail.type.equals("EF")) {
            envelope.put("motivo", "Attesi record di testa F4 e di coda EF");
            return report;
        }
        for (int i = 0; i < records.size(); i++) {
            var row = at(records, i);
            counts.put(row.type, counts.path(row.type).asInt() + 1);
            row.require(1, 1, " ", "filler");
        }
        header(head);
        int cursor = 1;
        Long total = 0L;
        while (cursor < records.size() - 1) {
            if (!at(records, cursor).type.equals("10")) {
                sequence(at(records, cursor++), 2, 3, "Atteso inizio delega 10");
                total = null;
                continue;
            }
            int end = cursor + 1;
            while (end < records.size() - 1 && !at(records, end).type.equals("10")) {
                end++;
            }
            total = add(total, delegation(records, cursor, end, head));
            cursor = end;
        }
        if (groups.isEmpty()) {
            sequence(tail, 2, 3, "Fornitura priva di deleghe");
        }
        footer(head, tail, records.size(), total);
        envelope.put("stato", structure ? "riconosciuto" : "sequenza-non-conforme");
        specification.put("stato", issueCount == 0 ? "verifica-parziale" : "non-conforme")
                .put("numeroAnomalie", issueCount).put("anomalieOmesse", issueCount - issues.size());
        if (unsupported) {
            model.put("stato", "incompatibile").put("motivo", "Sezioni fiscali fuori dal modello v1");
        } else if (structure) {
            verifyV1(input, noFinal);
        }
        return report;
    }

    private void verifyV1(byte[] input, boolean noFinal) {
        // Adatta il solo delimitatore in memoria, senza cambiare i campi o l'adapter.
        byte[] canonical = input;
        if (noFinal) {
            canonical = Arrays.copyOf(input, input.length + 2);
            canonical[input.length] = '\r';
            canonical[input.length + 1] = '\n';
        }
        try {
            new CbiF24().read(canonical);
            model.put("stato", "compatibile-con-adapter-storico");
        } catch (ConversionError error) {
            model.put("stato", "conversione-non-verificata").put("codice", error.code)
                    .put("campo", error.field).put("motivo", error.getMessage());
        }
    }

    private void header(Row row) {
        row.require(4, 5, "[A-Z0-9]{5}", "mittente");
        row.number(9, 5, "ricevente");
        String date = row.raw(14, 6);
        // L'anno a due cifre non identifica il secolo. Controlla qui giorno e mese.
        if (!date.matches("[0-9]{6}") || calendar("20" + date.substring(4)
                + date.substring(2, 4) + date.substring(0, 2)) == null) {
            row.issue(14, 19, "creazione", "Data GGMMAA non valida");
        }
        row.required(20, 20, "supporto");
        row.blank(46, 59);
        row.require(105, 2, "2\\$", "qualificatore");
        row.require(107, 5, "[A-Z0-9]{5}", "veicolatore");
        row.blank(112, 2);
        row.require(114, 1, "E", "divisa");
        row.blank(115, 6);
    }

    private void footer(Row head, Row tail, int size, Long total) {
        for (int[] field : new int[][]{{4, 5}, {9, 5}, {14, 6}, {20, 20}, {114, 1}}) {
            tail.same(field[0], field[1], head.raw(field[0], field[1]), "corrispondenzaF4");
        }
        Long declared = tail.number(53, 15, "totaleDichiarato");
        value(envelope, "saldoDichiaratoCentesimi", declared);
        value(envelope, "saldoDaRighiCentesimi", total);
        tail.equal(tail.number(46, 7, "numeroDeleghe"), (long) groups.size(), 46, 7, "numeroDeleghe");
        tail.equal(declared, total, 53, 15, "totaleDichiarato");
        tail.equal(tail.number(68, 15, "totaleCrediti"), 0L, 68, 15, "totaleCrediti");
        tail.equal(tail.number(83, 7, "numeroRecord"), (long) size, 83, 7, "numeroRecord");
        tail.blank(90, 24);
        tail.blank(115, 6);
    }

    private Long delegation(List<FixedRecord> records, int start, int end, Row head) {
        Row first = at(records, start);
        var group = groups.addObject();
        Long ordinal = first.number(4, 7, "progressivoDelega");
        value(group, "progressivo", ordinal);
        first.equal(ordinal, (long) groups.size(), 4, 7, "progressivoDelega");
        taxpayer(first);
        var groupSections = group.putObject("sezioni");
        var seen = new HashSet<Section>();
        var rows = group.putArray("righi");
        int cursor = start + 1;
        Row address = expect(records, cursor, end, "20");
        if (address != null) {
            cursor++;
            address(address, first, head);
        }
        Long debit = 0L;
        Long credit = 0L;
        Long creditsForPayment = 0L;
        boolean erOffice = false;
        boolean erAct = false;
        for (Section section : Section.values()) {
            String detail = code(section.code);
            String summary = code(section.code + 1);
            Row row = available(records, cursor, end);
            int count = 0;
            Long sectionDebit = 0L;
            Long sectionCredit = 0L;
            String office = null;
            String act = null;
            while (row != null && row.type.equals(detail)) {
                if (section == Section.ER) {
                    erOffice |= !row.raw(57, 3).isBlank();
                    erAct |= hasAct(row.raw(60, 11));
                }
                if (section == Section.ACCISE) {
                    String nextOffice = row.raw(73, 3);
                    String nextAct = row.raw(76, 11);
                    if (!nextOffice.isBlank()) {
                        if (erOffice) row.issue(73, 75, "ufficio", "Ufficio già valorizzato in Erario");
                        if (office != null) row.same(73, 3, office, "ufficioCostante");
                        office = nextOffice;
                    }
                    if (hasAct(nextAct)) {
                        if (erAct) row.issue(76, 86, "atto", "Atto già valorizzato in Erario");
                        if (act != null) row.same(76, 11, act, "attoCostante");
                        act = nextAct;
                    }
                }
                Amount amount = detail(row, rows.addObject(), section, ++count);
                sectionDebit = add(sectionDebit, amount.debit);
                sectionCredit = add(sectionCredit, amount.credit);
                row = available(records, ++cursor, end);
            }
            if (count == 0) {
                continue;
            }
            seen.add(section);
            unsupported |= !section.inV1();
            sections.put(section.name(), sections.path(section.name()).asInt() + count);
            var subtotal = groupSections.putObject(section.name()).put("numeroRighi", count);
            value(subtotal, "saldoDaRighiCentesimi", subtract(sectionDebit, sectionCredit));
            if (row != null && row.type.equals(summary)) {
                checkSubtotal(row, subtotal, section, sectionDebit, sectionCredit);
                cursor++;
            } else {
                sequence(row == null ? first : row, row == null ? 4 : 11, row == null ? 10 : 12,
                        "Subtotale mancante: " + summary);
            }
            debit = add(debit, sectionDebit);
            credit = add(credit, sectionCredit);
            if (section != Section.ACCISE && section != Section.ELIDE) {
                creditsForPayment = add(creditsForPayment, sectionCredit);
            }
        }
        if (seen.isEmpty()) {
            sequence(first, 4, 10, "Nessun rigo fiscale riconosciuto");
            debit = null;
        }
        if (seen.contains(Section.ELIDE) && seen.size() > 1
                || seen.contains(Section.ACCISE) && (seen.contains(Section.INAIL) || seen.contains(Section.ALTRI_ENTI))) {
            first.issue(4, 10, "combinazioneSezioni", "Sezioni incompatibili secondo §7.1");
        }
        Long balance = subtract(debit, credit);
        value(group, "saldoDaRighiCentesimi", balance);
        Row payment = expect(records, cursor, end, "50-01");
        if (payment != null) {
            cursor++;
            payment(payment, group, balance, creditsForPayment, head, first, address);
        }
        Row receipt = expect(records, cursor, end, "50-02");
        if (receipt != null) {
            cursor++;
            receipt(receipt);
            if (payment != null && payment.raw(70, 1).equals("3")) {
                payment.same(54, 16, receipt.raw(13, 16), "titolareMittente");
            }
            Row destination = available(records, cursor, end);
            if (destination != null && destination.type.equals("50-03")) {
                cursor++;
                destination.require(13, 5, "(?!00000)[0-9]{5}", "cap");
                destination.required(18, 25, "comune");
                destination.require(43, 2, "[A-Z]{2}", "provincia");
                destination.required(45, 34, "indirizzo");
                destination.blank(79, 42);
            } else if (receipt.raw(63, 1).equals("2")) {
                sequence(receipt, 63, 63, "Destinatario 2 richiede 50-03");
            }
        }
        for (int i = cursor; i < end; i++) {
            sequence(at(records, i), 2, 3, "Record inatteso nella sequenza della delega");
        }
        for (int i = start + 1; i < end; i++) {
            at(records, i).same(4, 7, first.raw(4, 7), "progressivoDelega");
        }
        return balance;
    }

    private void taxpayer(Row row) {
        row.fiscalCode(11, "codiceFiscale");
        row.required(27, 24, "cognomeDenominazione");
        if (row.raw(11, 16).stripTrailing().length() == 16) {
            row.required(51, 20, "nome");
            row.require(71, 1, "[MF]", "sesso");
            row.required(72, 25, "comuneNascita");
            row.require(97, 2, "[A-Z]{2}", "provinciaNascita");
            row.date(99, "dataNascita");
        } else {
            row.blank(71, 28);
            row.require(99, 8, " {8}|0{8}", "dataNascitaNonApplicabile");
        }
        Long next = row.number(107, 7, "protocollo");
        if (next != null) {
            if (next <= protocol) row.issue(107, 113, "protocollo", "Protocollo non crescente");
            protocol = next;
        }
        row.blank(114, 7);
    }

    private void address(Row row, Row taxpayer, Row head) {
        row.required(11, 25, "comune");
        row.require(36, 2, "[A-Z]{2}", "provincia");
        row.required(38, 35, "indirizzo");
        LocalDate payment = row.date(73, "dataPagamento");
        String date = head.raw(14, 6);
        if (payment != null) {
            int century = payment.getYear() / 100;
            LocalDate creation = calendar(century + date.substring(4) + date.substring(2, 4) + date.substring(0, 2));
            if (creation != null && creation.isAfter(payment)) {
                row.issue(73, 80, "dataPagamento", "Data di pagamento precedente alla creazione");
            }
        }
        boolean person = taxpayer.raw(11, 16).stripTrailing().length() == 16;
        row.require(81, 1, person ? "0" : "[01]", "flagAnno");
        if (!row.raw(82, 16).isBlank() || !row.raw(98, 2).isBlank()) {
            row.fiscalCode(82, "coobbligato");
            row.require(98, 2, "[0-9]{2}", "ruoloCoobbligato");
        }
        row.blank(100, 21);
    }

    private Amount detail(Row row, ObjectNode out, Section section, int count) {
        Long ordinal = row.number(section.ordinal, 2, "progressivoTributo");
        row.equal(ordinal, (long) count, section.ordinal, 2, "progressivoTributo");
        out.put("record", row.index).put("sezione", section.name());
        value(out, "progressivoTributo", ordinal);
        Long debit = row.number(section.amount, 15, "debito");
        Long credit = row.number(section.amount + 15, 15, "credito");
        value(out, "debitoCentesimi", debit);
        value(out, "creditoCentesimi", credit);
        if (section == Section.ACCISE) {
            row.required(15, 2, "ente");
            row.require(17, 2, "[A-Z]{2}| {2}", "provincia");
            row.require(19, 4, "[A-Z0-9]{4}", "tributo");
            row.require(76, 11, " {11}|[0-9]{11}", "atto");
            row.equal(credit, 0L, 58, 15, "creditoAccise");
            if (debit != null && debit == 0) row.issue(43, 57, "debito", "Atteso debito positivo");
            row.blank(91, 30);
            if (fiscal) {
                out.put("ente", row.raw(15, 2)).put("provincia", row.raw(17, 2))
                        .put("codiceTributo", row.raw(19, 4)).put("identificativo", row.raw(23, 14))
                        .put("riferimentoMeseAnno", row.raw(37, 6)).put("ufficio", row.raw(73, 3))
                        .put("atto", row.raw(76, 11)).put("rateazione", row.raw(87, 4))
                        .put("debitoCampo", row.raw(43, 15)).put("creditoCampo", row.raw(58, 15));
            }
        }
        return new Amount(debit, credit);
    }

    private void checkSubtotal(Row row, ObjectNode out, Section section, Long debit, Long credit) {
        out.put("record", row.index);
        int pos = section.summary;
        if (section == Section.ELIDE) {
            row.blank(pos, 30);
        } else {
            Long declaredDebit = row.number(pos, 15, "subtotaleDebito");
            Long declaredCredit = row.number(pos + 15, 15, "subtotaleCredito");
            row.equal(declaredDebit, debit, pos, 15, "subtotaleDebito");
            row.equal(declaredCredit, credit, pos + 15, 15, "subtotaleCredito");
            value(out, "debitoDichiaratoCentesimi", declaredDebit);
            value(out, "creditoDichiaratoCentesimi", declaredCredit);
        }
        Long expected = subtract(debit, credit);
        String sign = row.raw(pos + 30, 1);
        out.put("segnoDichiarato", sign.matches("[PN]") ? sign : null);
        row.require(pos + 30, 1, section == Section.ACCISE ? "P" : "[PN]", "segno");
        if (expected != null) row.same(pos + 30, 1, expected < 0 ? "N" : "P", "segno");
        Long declared = row.number(pos + 31, 15, "saldoSezione");
        row.equal(declared, expected == null ? null : Math.abs(expected), pos + 31, 15, "saldoSezione");
        value(out, "saldoDichiaratoCentesimi", "N".equals(sign) && declared != null ? -declared : declared);
        if (fiscal && section == Section.ACCISE) {
            out.put("debitoCampo", row.raw(13, 15)).put("creditoCampo", row.raw(28, 15))
                    .put("segnoCampo", sign).put("saldoCampo", row.raw(44, 15));
        }
        row.blank(pos + 46, WIDTH - pos - 45);
    }

    private void payment(Row row, ObjectNode group, Long balance, Long credit, Row head, Row taxpayer, Row address) {
        String abi = row.raw(13, 5);
        String cab = row.raw(18, 5);
        String account = row.raw(23, 12);
        String cin = row.raw(35, 1);
        row.same(13, 5, head.raw(9, 5), "abiRicevente");
        row.require(18, 5, "(?!00000)[0-9]{5}", "cab");
        row.required(23, 12, "conto");
        if (!cin.isBlank()) {
            try {
                Telematic.bban(abi, cab, account, cin);
            } catch (ConversionError invalid) {
                row.issue(35, 35, "cin", "Formato o controllo CIN non superato");
            }
        }
        Long declared = row.number(36, 15, "saldoDelega");
        value(group, "saldoPagamentoCentesimi", declared);
        row.equal(declared, balance, 36, 15, "saldoDelega");
        if (declared != null && declared == 0) row.issue(36, 50, "saldoDelega", "Atteso saldo positivo");
        row.require(51, 1, "[01]", "flagFirmatario");
        if (address != null) {
            row.same(51, 1, List.of("02", "03", "07").contains(address.raw(98, 2)) ? "1" : "0", "flagFirmatario");
            row.same(71, 8, address.raw(73, 8), "dataPagamento");
        }
        row.blank(52, 2);
        row.fiscalCode(54, "titolare");
        row.require(70, 1, "[123]", "tipoTitolare");
        if (row.raw(70, 1).equals("2")) row.same(54, 16, taxpayer.raw(11, 16), "titolareContribuente");
        row.date(71, "dataPagamento");
        row.equal(row.number(79, 15, "crediti"), credit, 79, 15, "crediti");
        row.blank(94, 2);
        row.require(96, 1, "3", "tipoCodiceIndividuale");
        String country = row.raw(97, 2);
        String check = row.raw(99, 2);
        if (!country.isBlank() || !check.isBlank()) {
            try {
                Telematic.iban(country + check + cin + abi + cab + account);
            } catch (ConversionError invalid) {
                row.issue(97, 100, "paeseCheckDigit", "Formato o controllo IBAN non superato");
            }
        }
        row.blank(101, 20);
    }

    private void receipt(Row row) {
        row.fiscalCode(13, "mittenteFisico");
        row.blank(29, 4);
        row.number(33, 5, "abiAttestazione");
        if (receiptAbi != null) row.same(33, 5, receiptAbi, "abiAttestazioneCostante");
        receiptAbi = row.raw(33, 5);
        row.number(38, 5, "cabAttestazione");
        row.require(63, 1, "[12]", "destinatario");
        if (row.raw(63, 1).equals("2")) row.required(64, 45, "denominazioneDestinatario");
        row.blank(109, 12);
    }

    private Row at(List<FixedRecord> records, int index) {
        return new Row(index + 1, records.get(index));
    }

    private Row available(List<FixedRecord> records, int index, int end) {
        return index < end ? at(records, index) : null;
    }

    private Row expect(List<FixedRecord> records, int index, int end, String type) {
        Row row = at(records, index);
        if (index < end && row.type.equals(type)) return row;
        sequence(row, 2, row.type.startsWith("50-") ? 12 : 3, "Atteso record " + type);
        return null;
    }

    private void sequence(Row row, int start, int end, String message) {
        structure = false;
        row.issue(start, end, "sequenza", message);
    }

    private static String code(int subtype) {
        return "40-" + (subtype < 10 ? "0" : "") + subtype;
    }

    private static boolean hasAct(String value) {
        return !value.isBlank() && !value.equals("00000000000");
    }

    private static LocalDate calendar(String text) {
        try {
            return LocalDate.parse(text, DateTimeFormatter.BASIC_ISO_DATE);
        } catch (DateTimeParseException error) {
            return null;
        }
    }

    private static Long add(Long a, Long b) {
        return a == null || b == null ? null : Math.addExact(a, b);
    }

    private static Long subtract(Long a, Long b) {
        return a == null || b == null ? null : Math.subtractExact(a, b);
    }

    private static void value(ObjectNode out, String key, Long number) {
        out.put(key, number);
    }

    private record Amount(Long debit, Long credit) {}

    private final class Row {
        final int index;
        final FixedRecord record;
        final String type;

        Row(int index, FixedRecord record) {
            this.index = index;
            this.record = record;
            String base = raw(2, 2);
            String sub = raw(11, 2);
            // L'output diagnostico non deve riportare contenuto arbitrario da un campo malformato.
            type = switch (base) {
                case "F4", "EF", "10", "20" -> base;
                case "40", "50" -> base + (sub.matches("[0-9]{2}") ? "-" + sub : "-??");
                default -> "sconosciuto";
            };
        }

        String raw(int pos, int size) {
            return record.raw(pos, size);
        }

        void issue(int start, int end, String field, String message) {
            if (++issueCount <= MAX_REPORTED_ISSUES) {
                issues.addObject().put("record", index).put("tipo", type).put("da", start).put("a", end)
                        .put("campo", field).put("motivo", message);
            }
        }

        void blank(int pos, int size) {
            same(pos, size, " ".repeat(size), "filler");
        }

        void required(int pos, int size, String field) {
            if (raw(pos, size).isBlank()) issue(pos, pos + size - 1, field, "Campo obbligatorio vuoto");
        }

        void require(int pos, int size, String regex, String field) {
            if (!raw(pos, size).matches(regex)) issue(pos, pos + size - 1, field, "Formato o valore fisso non conforme");
        }

        void same(int pos, int size, String value, String field) {
            if (!raw(pos, size).equals(value)) issue(pos, pos + size - 1, field, "Valore non coincidente");
        }

        Long number(int pos, int size, String field) {
            String text = raw(pos, size);
            if (text.matches("[0-9]+")) return Long.valueOf(text);
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) < '0' || text.charAt(i) > '9') {
                    issue(pos + i, pos + i, field, "Attesa cifra ASCII");
                }
            }
            return null;
        }

        void equal(Long actual, Long expected, int pos, int size, String field) {
            if (actual != null && expected != null && !actual.equals(expected)) {
                issue(pos, pos + size - 1, field, "Valore non coincidente");
            }
        }

        LocalDate date(int pos, String field) {
            LocalDate date = calendar(raw(pos, 8));
            if (date == null) issue(pos, pos + 7, field, "Data AAAAMMGG non valida");
            return date;
        }

        void fiscalCode(int pos, String field) {
            try {
                FiscalChecks.code(raw(pos, 16).stripTrailing(), field);
            } catch (ConversionError invalid) {
                issue(pos, pos + 15, field, "Controllo formale del codice fiscale non superato");
            }
        }
    }
}
