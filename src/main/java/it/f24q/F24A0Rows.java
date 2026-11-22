package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import static it.f24q.Telematic.*;

final class F24A0Rows {
    private enum Section {
        ER(105, 58, 6, 453), RG(813, 44, 4, 989), EL(1053, 68, 4, 1325);

        final int first;
        final int step;
        final int slots;
        final int total;

        Section(int first, int step, int slots, int total) {
            this.first = first;
            this.step = step;
            this.slots = slots;
            this.total = total;
        }

        int code(int pos) {
            return switch (this) {
                case ER -> pos;
                case RG -> pos + 2;
                case EL -> pos + 26;
            };
        }

        int rate(int pos) {
            return code(pos) + (this == ER ? 20 : 4);
        }

        void read(FixedRecord record, ObjectNode document) {
            var rows = document.withArray("righe");
            Totals totals = Totals.ZERO;
            boolean empty = true;
            boolean gap = false;
            int deductions = 0;
            for (int slot = 0; slot < slots; slot++) {
                int pos = first + slot * step;
                int rate = rate(pos);
                String tax = record.text(code(pos), 4);
                String installment = record.text(rate, 4);
                String year = record.digits(rate + 4, 4);
                long debit = record.number(rate + 8, 15);
                long credit = record.number(rate + 23, 15);
                ObjectNode row = obj().put("sezione", name());
                if (this == RG) {
                    String region = record.digits(pos, 2);
                    if (!region.equals("00")) {
                        row.put("codiceEnte", region);
                    }
                } else if (this == EL) {
                    present(row, "codiceEnte", record.text(pos, 4));
                    for (int index = 0; index < FLAGS.size(); index++) {
                        String flag = record.digits(pos + 4 + index, 1);
                        if (!flag.equals("0") && !flag.equals("1")) {
                            throw error("INVALID_RECORD", FLAGS.get(index), "Atteso 0 o 1");
                        }
                        if (flag.equals("1")) {
                            row.put(FLAGS.get(index), true);
                        }
                    }
                    long count = record.number(pos + 8, 3);
                    long deduction = record.number(pos + 11, 15);
                    if (count != 0) {
                        row.put("numeroImmobili", count);
                    }
                    if (deduction != 0) {
                        row.put("detrazioneCentesimi", deduction);
                        deductions++;
                    }
                }
                if (tax.isEmpty()) {
                    if (row.size() > 1 || !installment.isEmpty() || !year.equals("0000")
                            || debit != 0 || credit != 0) {
                        throw error("INVALID_RECORD", name(), "Rigo senza codice tributo valorizzato");
                    }
                    gap = true;
                    continue;
                }
                if (gap || (this == RG && !row.has("codiceEnte"))) {
                    throw error("INVALID_RECORD", name(), "Posizione del rigo o codice regione non valido");
                }
                row.put("codiceTributo", tax);
                present(row, "rateazioneMeseRif", installment);
                if (!year.equals("0000")) {
                    row.put("annoRiferimento", year);
                }
                amount(row, debit, credit);
                rows.add(row);
                totals = totals.add(row);
                empty = false;
            }
            if (deductions > 1) {
                throw error("INVALID_RECORD", "detrazioneCentesimi", "Detrazione su più di un rigo EL");
            }
            summary(record, total, totals, empty, true);
        }

        void write(FixedRecord record, JsonNode rows) {
            Totals totals = Totals.ZERO;
            int used = 0;
            int deductions = 0;
            for (JsonNode row : rows) {
                if (!row.path("sezione").asText().equals(name())) {
                    continue;
                }
                if (used == slots) {
                    throw error("UNREPRESENTABLE", name(), "Superati i righi disponibili nel record V");
                }
                int pos = first + used++ * step;
                if (this == RG) {
                    String region = required(row, "codiceEnte");
                    if (!region.matches("[0-9]{2}") || region.equals("00")) {
                        throw error("UNREPRESENTABLE", "codiceEnte", "Atteso codice regione non nullo di due cifre");
                    }
                    record.put(pos, region);
                } else if (this == EL) {
                    record.put(pos, 4, text(row, "codiceEnte"));
                    for (int index = 0; index < FLAGS.size(); index++) {
                        record.num(pos + 4 + index, 1, row.path(FLAGS.get(index)).asBoolean() ? 1 : 0);
                    }
                    record.num(pos + 8, 3, row.path("numeroImmobili").asLong());
                    long deduction = row.path("detrazioneCentesimi").asLong();
                    record.num(pos + 11, 15, deduction);
                    if (deduction > 0) {
                        deductions++;
                    }
                }
                int rate = rate(pos);
                if (row.path("debitoCentesimi").asLong() == 0 && row.path("creditoCentesimi").asLong() == 0) {
                    throw error("UNREPRESENTABLE", "righe.importo", "Rigo con importo zero");
                }
                record.put(code(pos), 4, required(row, "codiceTributo"));
                record.put(rate, 4, text(row, "rateazioneMeseRif"));
                if (row.has("annoRiferimento")) {
                    record.put(rate + 4, required(row, "annoRiferimento"));
                }
                record.num(rate + 8, 15, row.path("debitoCentesimi").asLong());
                record.num(rate + 23, 15, row.path("creditoCentesimi").asLong());
                totals = totals.add(row);
            }
            if (deductions > 1) {
                throw error("UNREPRESENTABLE", "detrazioneCentesimi", "Una sola detrazione per sezione EL");
            }
            summary(record, total, totals, used == 0, false);
        }
    }

    static void apply(FixedRecord record, ObjectNode data, boolean reading) {
        for (Section section : Section.values()) {
            if (reading) {
                section.read(record, data);
            } else {
                for (int slot = 0; slot < section.slots; slot++) {
                    int pos = section.first + slot * section.step;
                    if (section == Section.RG) {
                        record.num(pos, 2, 0);
                    } else if (section == Section.EL) {
                        record.num(pos + 4, 22, 0);
                    }
                    record.num(section.rate(pos) + 4, 34, 0);
                }
                section.write(record, data.get("righe"));
            }
        }
        // INPS, INAIL, altri enti: solo l'inizializzazione documentata è rappresentabile.
        for (int pos = 499; pos < 767; pos += 67) {
            zero(record, pos, 4, reading);
            zero(record, pos + 25, 42, reading);
        }
        for (int pos = 1371; pos < 1527; pos += 52) {
            zero(record, pos, 21, reading);
            zero(record, pos + 22, 30, reading);
        }
        zero(record, 1573, 4, reading);
        for (int pos = 1577; pos < 1697; pos += 60) {
            zero(record, pos + 9, 51, reading);
        }
        for (int pos : new int[]{767, 1527, 1697}) {
            summary(record, pos, Totals.ZERO, true, reading);
        }
    }

    private static void summary(FixedRecord record, int pos, Totals totals, boolean empty, boolean read) {
        if (read) {
            record.expect(pos, FixedRecord.padded(15, totals.debit(), "totale debito"));
            record.expect(pos + 15, FixedRecord.padded(15, totals.credit(), "totale credito"));
            record.expect(pos + 30, empty ? " " : totals.sign());
            record.expect(pos + 31, FixedRecord.padded(15, Math.abs(totals.balance()), "saldo sezione"));
        } else {
            record.num(pos, 15, totals.debit());
            record.num(pos + 15, 15, totals.credit());
            if (!empty) {
                record.put(pos + 30, totals.sign());
            }
            record.num(pos + 31, 15, Math.abs(totals.balance()));
        }
    }

    private static void zero(FixedRecord record, int pos, int width, boolean read) {
        if (read) {
            record.expect(pos, "0".repeat(width));
        } else {
            record.num(pos, width, 0);
        }
    }

    private F24A0Rows() {}
}
