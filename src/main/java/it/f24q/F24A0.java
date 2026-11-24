package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static it.f24q.Telematic.*;

final class F24A0 implements FormatAdapter {
    private static final int WIDTH = 1898;
    private static final String END = "\r\n";
    private static final Set<String> LEGACY = Set.of("02", "03", "07");
    private static final Set<String> PAYER = Set.of("02", "03", "07", "50", "51", "60", "72");
    private static final List<String> PERSONAL = List.of("cognome", "nome", "sesso",
            "dataNascita", "comuneNascita", "provinciaNascita");
    private static final int[] A = {39, 63, 83, 84, 92, 132, 216};
    private static final int[] M = {438, 462, 490, 482, 491, 516, 518};
    private static final int[] SIGNER = {111, 135, 155, 156, 164, 204, 0};
    private final boolean intermediary;
    private final FormatSpec spec;

    F24A0(boolean intermediary) {
        this.intermediary = intermediary;
        spec = new FormatSpec(intermediary ? "f24a0-intermediario-2015" : "f24a0-contribuente-2015",
                "2015/33665 · allegato " + (intermediary ? "2" : "1"), "experimental-historical",
                "sample-passed", "import/export",
                "Modello A, ER/RG/EL. Convalida del profilo pendente", 8 * 1024 * 1024);
    }

    @Override public FormatSpec spec() {
        return spec;
    }

    @Override public boolean recognizes(byte[] input) {
        return input.length >= 440 && input[0] == 'A'
                && new String(input, 15, 5, StandardCharsets.US_ASCII).equals("F24A0")
                && (intermediary ? input[439] == 'E' || input[439] == 'Y' : input[439] == ' ');
    }

    @Override public Conversion read(byte[] bytes) {
        List<FixedRecord> records = FixedRecord.read(bytes, WIDTH, END);
        if (records.size() < 4) {
            throw error("INVALID_SEQUENCE", "fornitura", "Attesi record A, M, V e Z");
        }
        var header = records.get(0);
        start(header, "A");
        header.expect(16, "F24A0");
        String type = header.text(21, 2);
        ObjectNode provider = readPerson(header, 23, A, 40, 60);
        if (intermediary && type.equals("04")) {
            required(provider, "provinciaNascita");
        }
        equal(type, type(provider.path("codiceFiscale").asText()), "A.tipoFornitore");
        ObjectNode context = obj().put("formato", spec.id()).set("fornitore", provider);
        readProviderAddresses(header, context, type);
        String origin = header.text(440, 1);
        if (intermediary ? !Set.of("E", "Y").contains(origin) : !origin.isEmpty()) {
            throw error("INVALID_PROFILE", "A.flagOrigine", "Profilo contribuente/intermediario non corrispondente");
        }
        if (intermediary) {
            context.put("origine", origin);
            present(context, "telefonoFornitore", header.text(455, 12));
            present(context, "emailFornitore", header.text(467, 55));
            header.expect(628, origin.equals("Y") ? "1" : " ");
            if (origin.equals("Y")) {
                context.put("accettaAddebitoIntermediario", true);
            }
        }
        header.expect(522, "001");
        int declared = (int) header.number(525, 3);
        present(context, "campoUtente", header.text(528, 100));
        header.finish();

        var delegations = new ArrayList<JsonNode>();
        var groups = context.putArray("gruppi");
        int index = 1;
        while (index < records.size() - 1) {
            var m = records.get(index++);
            ObjectNode data = obj().put("schemaVersion", 1);
            ObjectNode group = groups.addObject();
            String payer = readM(m, data, group, groups.size());
            checkProvider(provider, data, group, payer);
            int count = 0;
            long sum = 0;
            while (index < records.size() - 1 && records.get(index).peek(1) == 'V') {
                var v = records.get(index++);
                ObjectNode delegation = data.deepCopy();
                readV(v, delegation, group.withArray("riferimentiV").addObject(), groups.size());
                FiscalChecks.validate(delegation);
                sum = Math.addExact(sum, delegation.path("saldoFinaleCentesimi").asLong());
                delegations.add(delegation);
                count++;
            }
            if (count == 0 || count > 999) {
                throw error("INVALID_SEQUENCE", "fornitura", "Ogni M richiede da 1 a 999 record V");
            }
            group.put("numeroDeleghe", count);
            checkAccount(group, origin, payer, provider.path("codiceFiscale").asText(), sum);
            String declaredBalance = m.text(1873, 15);
            if (!declaredBalance.equals(balance(sum)) && !declaredBalance.equals(ungrouped(sum))) {
                throw error("INCONSISTENT", "M.saldoTotale", "Somma dei saldi V incoerente");
            }
            m.finish();
        }
        if (groups.size() != declared || groups.isEmpty() || (!intermediary && groups.size() != 1)) {
            throw error("INVALID_SEQUENCE", "A.numeroInvii", "Numero record M incoerente");
        }
        var last = records.get(records.size() - 1);
        start(last, "Z");
        last.expect(16, FixedRecord.padded(9, delegations.size(), "Z.numeroV"));
        last.expect(25, FixedRecord.padded(9, groups.size(), "Z.numeroM"));
        last.finish();
        return new Conversion(delegations, context, warnings());
    }

    @Override public byte[] write(Conversion batch) {
        validate(batch);
        if (batch.delegations().isEmpty()) {
            throw error("INVALID_SEQUENCE", "fornitura", "Serve almeno una delega");
        }
        JsonNode ctx = batch.context();
        fields(ctx, "contesto", "formato", "fornitore", "indirizziFornitore",
                "campoUtente", "origine", "accettaAddebitoIntermediario",
                "telefonoFornitore", "emailFornitore", "gruppi");
        if (ctx.has("formato")) {
            equal(text(ctx, "formato"), spec.id(), "contesto.formato");
        }
        String origin = text(ctx, "origine");
        if (intermediary ? !Set.of("E", "Y").contains(origin) : !origin.isEmpty()) {
            throw error("INVALID_PROFILE", "contesto.origine", "Per intermediario indicare E o Y");
        }
        if (origin.equals("Y") != ctx.path("accettaAddebitoIntermediario").booleanValue()
                || (ctx.has("accettaAddebitoIntermediario") && !ctx.get("accettaAddebitoIntermediario").isBoolean())) {
            throw error("INVALID_CONTEXT", "contesto.accettaAddebitoIntermediario",
                    "Accettazione esplicita richiesta per origine Y");
        }
        JsonNode provider = ctx.path("fornitore");
        JsonNode groups = ctx.path("gruppi");
        if (groups.isMissingNode()) {
            var defaults = Payload.JSON.createArrayNode();
            if (intermediary) {
                batch.delegations().forEach(ignored -> defaults.addObject().put("numeroDeleghe", 1));
            } else {
                defaults.addObject().put("numeroDeleghe", batch.delegations().size());
            }
            groups = defaults;
        }
        if (!groups.isArray() || groups.isEmpty() || groups.size() > 999 || (!intermediary && groups.size() != 1)) {
            throw error("INVALID_CONTEXT", "contesto.gruppi", "Numero di gruppi non rappresentabile");
        }
        if ((batch.delegations().size() + (long) groups.size() + 2) * (WIDTH + END.length()) > spec.maxBytes()) {
            throw error("OUTPUT_LIMIT", "fornitura", "La fornitura supera il limite F24A0");
        }
        if (provider.isMissingNode() && !intermediary) {
            var first = batch.delegations().get(0);
            provider = groups.get(0).path("versante");
            String payer = payer(first);
            if (payer.equals(first.at("/contribuente/codiceFiscale").asText())) {
                provider = first.get("contribuente");
            } else if (!payer.equals(provider.path("codiceFiscale").asText())) {
                throw error("MISSING_FIELD", "contesto.fornitore", "Indicare l'anagrafica del soggetto che versa");
            }
        }
        if (!provider.isObject()) {
            throw error("MISSING_FIELD", "contesto.fornitore", "Anagrafica del fornitore obbligatoria");
        }
        if (ctx.has("fornitore") && provider.has("partitaIva")) {
            throw error("UNREPRESENTABLE", "contesto.fornitore.partitaIva", "Campo assente nel record A");
        }

        var records = new ArrayList<FixedRecord>();
        var header = make("A");
        header.put(16, "F24A0");
        String providerCf = required(provider, "codiceFiscale");
        header.put(21, type(providerCf));
        writePerson(header, provider, 23, A, 40, 60);
        writeProviderAddresses(header, ctx, type(providerCf));
        if (intermediary) {
            header.put(440, origin);
            header.put(455, 12, text(ctx, "telefonoFornitore"));
            header.put(467, 55, text(ctx, "emailFornitore"));
            if (origin.equals("Y")) {
                header.put(628, "1");
            }
        } else if (ctx.has("telefonoFornitore") || ctx.has("emailFornitore")) {
            throw error("UNREPRESENTABLE", "contesto.fornitore", "Recapiti fornitore riservati al profilo intermediario");
        }
        header.put(522, "001");
        header.num(525, 3, groups.size());
        header.put(528, 100, text(ctx, "campoUtente"));
        records.add(header);
        int cursor = 0;
        for (int index = 0; index < groups.size(); index++) {
            JsonNode group = groups.get(index);
            fields(group, "contesto.gruppi", "numeroDeleghe", "versante", "indirizzoVersante",
                    "iban", "bban", "codiceFiscaleTitolare", "esercizioACavallo", "emailVersante",
                    "spazioUtente", "identificazione", "riferimentiV");
            var countNode = group.path("numeroDeleghe");
            if (!countNode.isIntegralNumber() || !countNode.canConvertToInt()
                    || countNode.intValue() < 1 || countNode.intValue() > 999
                    || countNode.intValue() > batch.delegations().size() - cursor) {
                throw error("INVALID_CONTEXT", "contesto.gruppi.numeroDeleghe", "Conteggio delle deleghe non valido");
            }
            int count = countNode.intValue();
            List<JsonNode> part = batch.delegations().subList(cursor, cursor + count);
            verifyGroup(part);
            JsonNode first = part.get(0);
            String payer = payer(first);
            checkProvider(provider, first, group, payer);
            long sum = 0;
            for (JsonNode delegation : part) {
                sum = Math.addExact(sum, delegation.path("saldoFinaleCentesimi").asLong());
            }
            checkAccount(group, origin, payer, providerCf, sum);
            records.add(writeM(first, group, index + 1, sum));
            JsonNode refs = group.path("riferimentiV");
            if (!refs.isMissingNode() && (!refs.isArray() || refs.size() != count)) {
                throw error("INVALID_CONTEXT", "contesto.gruppi.riferimentiV", "Serve un elemento per record V");
            }
            for (int i = 0; i < count; i++) {
                records.add(writeV(part.get(i), refs.isArray() ? refs.get(i) : obj(), index + 1));
            }
            cursor += count;
        }
        if (cursor != batch.delegations().size()) {
            throw error("INVALID_CONTEXT", "contesto.gruppi", "Non tutte le deleghe risultano assegnate");
        }
        var last = make("Z");
        last.num(16, 9, batch.delegations().size());
        last.num(25, 9, groups.size());
        records.add(last);
        byte[] encoded = FixedRecord.write(records, END);
        lossless(batch.delegations(), read(encoded).delegations());
        return encoded;
    }

    @Override public void validate(Conversion batch) {
        batch.delegations().forEach(FiscalChecks::validate);
    }

    private String readM(FixedRecord m, ObjectNode data, ObjectNode group, int progress) {
        start(m, "M");
        m.expect(18, FixedRecord.padded(8, progress, "M.progressivo"));
        m.expect(91, "E");
        ObjectNode person = readPerson(m, 2, M, 25, 55);
        data.set("contribuente", person);
        readAddress(m, 288, 328, 335, 330, "domicilioFiscale", data);
        present(group, "spazioUtente", m.text(26, 3));
        present(group, "identificazione", m.text(54, 20));
        if (flag(m, 92)) {
            if (type(person.path("codiceFiscale").asText()).equals("04")) {
                throw error("INVALID_RECORD", "M.esercizioACavallo", "Ammesso solo per persona non fisica");
            }
            group.put("esercizioACavallo", true);
        }
        String phone = m.text(370, 12);
        if (!phone.isEmpty()) {
            data.putObject("contatti").put("telefono", phone);
        }

        String role = m.digits(110, 1);
        String identifier = m.text(573, 2);
        String otherCf = m.text(575, 16);
        if (flag(m, 93)) {
            if (!Set.of("1", "2", "3", "7").contains(role)) {
                throw error("INVALID_RECORD", "M.tipoVersante", "Tipo versante non supportato");
            }
            ObjectNode signer = readPerson(m, 94, SIGNER, 40, 0);
            group.set("versante", signer);
            readAddress(m, 206, 246, 253, 248, "indirizzoVersante", group);
            if (!role.equals("1")) {
                if (!identifier.isEmpty() || !otherCf.isEmpty()) {
                    throw error("UNREPRESENTABLE", "M.coobbligato", "Doppia coobbligazione non rappresentabile");
                }
                identifier = "0" + role;
                otherCf = signer.path("codiceFiscale").asText();
            }
        } else {
            equal(role, "0", "M.tipoVersante");
            m.expect(156, "00000000");
            m.expect(248, "00000");
        }
        if (identifier.isEmpty() != otherCf.isEmpty()) {
            throw error("INVALID_RECORD", "M.coobbligato", "Servono entrambi i campi");
        }
        if (!identifier.isEmpty()) {
            if (LEGACY.contains(identifier) && !role.equals(identifier.substring(1))) {
                throw error("INVALID_RECORD", "M.coobbligato", "Codice riservato al versante");
            }
            data.putObject("coobbligato").put("codiceFiscale", otherCf).put("codiceIdentificativo", identifier);
        }
        checkSigner(data, group);
        present(group, "iban", m.text(1741, 27));
        if (intermediary) {
            String owner = m.text(1770, 16);
            equal(m.text(1768, 2), owner.isEmpty() ? "" : type(owner), "M.tipoTitolare");
            present(group, "codiceFiscaleTitolare", owner);
            var bban = obj();
            present(bban, "abi", m.text(1786, 5));
            present(bban, "cab", m.text(1791, 5));
            present(bban, "conto", m.text(1796, 12));
            present(bban, "cin", m.text(1808, 1));
            if (!bban.isEmpty()) {
                group.set("bban", bban);
            }
        } else {
            present(group, "emailVersante", m.text(1809, 60));
        }
        m.expect(1869, "EURO");
        data.put("dataVersamento", date(m.raw(1888, 10), DAY, "M.dataVersamento"));
        return payer(data);
    }

    private FixedRecord writeM(JsonNode data, JsonNode group, int progress, long sum) {
        var m = make("M");
        m.num(18, 8, progress);
        m.put(91, "E");
        writePerson(m, data.get("contribuente"), 2, M, 25, 55);
        writeAddress(m, 288, 328, 335, 330, data.path("indirizzi").path("domicilioFiscale"));
        m.put(370, 12, text(data.path("contatti"), "telefono"));
        m.put(26, 3, text(group, "spazioUtente"));
        m.put(54, 20, text(group, "identificazione"));
        if (group.has("esercizioACavallo") && !group.path("esercizioACavallo").isBoolean()) {
            throw error("INVALID_CONTEXT", "esercizioACavallo", "Atteso un booleano");
        }
        m.num(92, 1, group.path("esercizioACavallo").asBoolean() ? 1 : 0);

        JsonNode signer = group.path("versante");
        checkSigner(data, group);
        String id = text(data.path("coobbligato"), "codiceIdentificativo");
        if (!signer.isMissingNode()) {
            m.put(93, "1");
            m.put(110, LEGACY.contains(id) ? id.substring(1) : "1");
            writePerson(m, signer, 94, SIGNER, 40, 0);
            writeAddress(m, 206, 246, 253, 248, group.path("indirizzoVersante"));
        } else {
            if (group.has("indirizzoVersante")) {
                throw error("INVALID_CONTEXT", "indirizzoVersante", "Serve l'anagrafica del versante");
            }
            m.put(93, "0");
            m.put(110, "0");
            m.num(156, 8, 0);
            m.num(248, 5, 0);
        }
        if (!id.isEmpty() && !LEGACY.contains(id)) {
            m.put(573, id);
            m.put(575, 16, required(data.path("coobbligato"), "codiceFiscale"));
        }
        m.put(1741, 27, text(group, "iban"));
        if (intermediary) {
            if (group.has("emailVersante")) {
                throw error("UNREPRESENTABLE", "emailVersante", "Recapito riservato al profilo contribuente");
            }
            String owner = text(group, "codiceFiscaleTitolare");
            if (!owner.isEmpty()) {
                m.put(1768, type(owner));
                m.put(1770, 16, owner);
            }
            JsonNode bban = group.path("bban");
            m.put(1786, 5, text(bban, "abi"));
            m.put(1791, 5, text(bban, "cab"));
            m.put(1796, 12, text(bban, "conto"));
            m.put(1808, 1, text(bban, "cin"));
        } else {
            m.put(1809, 60, text(group, "emailVersante"));
        }
        m.put(1869, "EURO");
        m.put(1873, 15, balance(sum));
        m.put(1888, formattedDate(data, "dataVersamento", DAY));
        return m;
    }

    private static void readV(FixedRecord v, ObjectNode document, ObjectNode ref, int progress) {
        start(v, "V");
        equal(v.text(2, 16), document.at("/contribuente/codiceFiscale").asText(), "V.codiceFiscale");
        v.expect(18, FixedRecord.padded(8, progress, "V.progressivo"));
        present(ref, "spazioUtente", v.text(26, 3));
        present(ref, "identificazione", v.text(54, 20));
        if (v.peek(90) != 'A') {
            throw error("UNREPRESENTABLE", "V.tipoModello", "Supportato soltanto il modello A con IMU");
        }
        v.expect(90, "A");
        present(document, "codiceUfficio", v.text(91, 3));
        String act = v.digits(94, 11);
        if (!act.equals("00000000000")) {
            document.put("codiceAtto", act);
        }
        present(document, "identificativoOperazione", v.text(1035, 18));
        F24A0Rows.apply(v, document, true);
        document.put("saldoFinaleCentesimi", v.number(1793, 15));
        v.expect(1808, formattedDate(document, "dataVersamento", DMY));
        v.finish();
        checkSectionFields(document);
    }

    private static FixedRecord writeV(JsonNode document, JsonNode ref, int progress) {
        fields(ref, "riferimentiV", "spazioUtente", "identificazione");
        checkSectionFields(document);
        var v = make("V");
        v.put(2, 16, required(document.get("contribuente"), "codiceFiscale"));
        v.num(18, 8, progress);
        v.put(26, 3, text(ref, "spazioUtente"));
        v.put(54, 20, text(ref, "identificazione"));
        v.put(90, "A");
        v.put(91, 3, text(document, "codiceUfficio"));
        String act = text(document, "codiceAtto");
        if (!act.isEmpty() && act.length() != 11) {
            throw error("UNREPRESENTABLE", "codiceAtto", "Il tracciato richiede 11 cifre");
        }
        v.put(94, act.isEmpty() ? "00000000000" : act);
        v.put(1035, 18, text(document, "identificativoOperazione"));
        F24A0Rows.apply(v, (ObjectNode) document, false);
        v.num(1793, 15, document.path("saldoFinaleCentesimi").asLong());
        v.put(1808, formattedDate(document, "dataVersamento", DMY));
        return v;
    }

    private static void checkSectionFields(JsonNode data) {
        boolean er = false;
        boolean el = false;
        for (JsonNode row : data.path("righe")) {
            er |= row.path("sezione").asText().equals("ER");
            el |= row.path("sezione").asText().equals("EL");
        }
        if ((!er && (data.has("codiceUfficio") || data.has("codiceAtto")))
                || (!el && data.has("identificativoOperazione"))) {
            throw error("UNREPRESENTABLE", "V", "Codici globali privi della sezione ER o EL corrispondente");
        }
    }

    private static void verifyGroup(List<JsonNode> part) {
        for (String key : List.of("contribuente", "coobbligato", "indirizzi", "contatti", "dataVersamento")) {
            for (var delegation : part) {
                if (!differences(part.get(0).path(key), delegation.path(key)).isEmpty()) {
                    throw error("INVALID_CONTEXT", key, "Anagrafica, recapiti e data devono coincidere nello stesso gruppo M");
                }
            }
        }
    }

    private static String payer(JsonNode data) {
        return PAYER.contains(data.at("/coobbligato/codiceIdentificativo").asText())
                ? data.at("/coobbligato/codiceFiscale").asText()
                : data.at("/contribuente/codiceFiscale").asText();
    }

    private void checkProvider(JsonNode provider, JsonNode document, JsonNode group, String payer) {
        if (!intermediary) {
            equal(required(provider, "codiceFiscale"), payer, "A.codiceFiscaleFornitore");
            JsonNode person = payer.equals(document.at("/contribuente/codiceFiscale").asText())
                    ? document.path("contribuente") : group.path("versante");
            if (person.isObject()) {
                for (String key : List.of("cognome", "nome", "sesso", "dataNascita", "comuneNascita",
                        "provinciaNascita", "denominazione")) {
                    if (!key.equals("provinciaNascita") || provider.has(key)) {
                        equal(text(provider, key), text(person, key), "A/M." + key);
                    }
                }
            }
        }
    }

    private static void checkSigner(JsonNode data, JsonNode group) {
        String id = text(data.path("coobbligato"), "codiceIdentificativo");
        JsonNode signer = group.path("versante");
        boolean physical = type(data.at("/contribuente/codiceFiscale").asText()).equals("04");
        if (LEGACY.contains(id)) {
            equal(required(signer, "codiceFiscale"), payer(data), "M.codiceFiscaleVersante");
            if (!physical && !id.equals("03")) {
                throw error("INVALID_RECORD", "M.tipoVersante", "Tipo riservato a contribuenti persone fisiche");
            }
        } else if (!signer.isMissingNode() && physical) {
            throw error("INVALID_RECORD", "M.tipoVersante", "Rappresentante legale previsto per persona non fisica");
        }
    }

    private void checkAccount(JsonNode group, String origin, String payer, String provider, long sum) {
        String iban = text(group, "iban");
        String owner = text(group, "codiceFiscaleTitolare");
        boolean hasBban = group.has("bban");
        if ((!intermediary && (hasBban || !owner.isEmpty())) || (hasBban && !iban.isEmpty()) ||
                (sum == 0 && (hasBban || !iban.isEmpty() || !owner.isEmpty()))) {
            throw error("BANK_FORMAT", "contesto.addebito", "Coordinate non previste per questo profilo o saldo");
        }
        if (!iban.isEmpty()) {
            iban(iban);
        }
        if (hasBban) {
            JsonNode data = group.path("bban");
            fields(data, "contesto.bban", "abi", "cab", "conto", "cin");
            bban(required(data, "abi"), required(data, "cab"), required(data, "conto"), required(data, "cin"));
        }
        if (origin.equals("Y")) {
            if (hasBban || (!iban.isEmpty() && !owner.equals(provider)) || (iban.isEmpty() && !owner.isEmpty())) {
                throw error("BANK_FORMAT", "contesto.addebito", "Per Y usare IBAN e titolare fornitore, oppure rinviare il BBAN");
            }
        } else if (origin.equals("E") && sum > 0) {
            if (!owner.equals(payer) || (!hasBban && iban.isEmpty())) {
                throw error("BANK_FORMAT", "contesto.addebito", "Per E con saldo positivo servono conto e titolare coerente");
            }
        }
    }

    private static ObjectNode readPerson(FixedRecord record, int cf, int[] pos, int townWidth, int businessWidth) {
        var person = obj().put("codiceFiscale", record.text(cf, 16));
        boolean physical = type(person.path("codiceFiscale").asText()).equals("04");
        if (physical) {
            int[] widths = {24, 20, 1, 8, townWidth, 2};
            for (int i = 0; i < widths.length; i++) {
                String key = PERSONAL.get(i);
                String value = i == 3 ? date(record.digits(pos[i], 8), DMY, key)
                        : record.text(pos[i], widths[i]);
                present(person, key, value);
                if (i != 5 || !java.util.Arrays.equals(pos, A)) {
                    required(person, key);
                }
            }
            if (!person.path("sesso").asText().matches("[MF]") ||
                    (person.has("provinciaNascita") && !person.path("provinciaNascita").asText().matches("[A-Z]{2}"))) {
                throw error("INVALID_FIELD", "anagrafica", "Sesso o provincia di nascita non validi");
            }
        } else if (businessWidth != 0) {
            record.expect(pos[3], "00000000");
            present(person, "denominazione", record.text(pos[6], businessWidth));
            required(person, "denominazione");
        } else {
            throw error("UNREPRESENTABLE", "codiceFiscaleVersante", "Attesa persona fisica");
        }
        FiscalChecks.person(person, "anagrafica");
        return person;
    }

    private static void writePerson(FixedRecord record, JsonNode person, int cf, int[] pos,
                                    int townWidth, int businessWidth) {
        fields(person, "anagrafica", "codiceFiscale", "cognome", "nome", "sesso", "dataNascita",
                "comuneNascita", "provinciaNascita", "denominazione", "partitaIva");
        String code = required(person, "codiceFiscale");
        FiscalChecks.person(person, "anagrafica");
        record.put(cf, 16, code);
        if (type(code).equals("04")) {
            if (person.has("denominazione")) {
                throw error("UNREPRESENTABLE", "denominazione", "Anagrafica mista non rappresentabile");
            }
            record.put(pos[0], 24, required(person, "cognome"));
            record.put(pos[1], 20, required(person, "nome"));
            record.put(pos[2], 1, required(person, "sesso"));
            record.put(pos[3], formattedDate(person, "dataNascita", DMY));
            record.put(pos[4], townWidth, required(person, "comuneNascita"));
            record.put(pos[5], 2, pos == A ? text(person, "provinciaNascita")
                    : required(person, "provinciaNascita"));
        } else if (businessWidth != 0) {
            if (PERSONAL.stream().anyMatch(person::has)) {
                throw error("UNREPRESENTABLE", "anagrafica", "Dati personali separati richiesti per il versante");
            }
            record.num(pos[3], 8, 0);
            record.put(pos[6], businessWidth, required(person, "denominazione"));
        } else {
            throw error("UNREPRESENTABLE", "codiceFiscaleVersante", "Attesa persona fisica");
        }
    }

    private static void readProviderAddresses(FixedRecord record, ObjectNode ctx, String type) {
        var addresses = obj();
        if (type.equals("04")) {
            readAddress(record, 134, 174, 176, 211, "domicilioFiscale", addresses);
            record.expect(353, "00000");
            record.expect(435, "00000");
        } else {
            record.expect(211, "00000");
            readAddress(record, 276, 316, 318, 353, "sedeLegale", addresses);
            readAddress(record, 358, 398, 400, 435, "domicilioFiscale", addresses);
        }
        if (!addresses.isEmpty()) {
            ctx.set("indirizziFornitore", addresses);
        }
    }

    private static void writeProviderAddresses(FixedRecord record, JsonNode ctx, String type) {
        var addresses = ctx.path("indirizziFornitore");
        if (!addresses.isMissingNode()) {
            fields(addresses, "indirizziFornitore", "sedeLegale", "domicilioFiscale");
        }
        if (type.equals("04")) {
            if (addresses.has("sedeLegale")) {
                throw error("UNREPRESENTABLE", "indirizziFornitore.sedeLegale", "Fornitore persona fisica");
            }
            writeAddress(record, 134, 174, 176, 211, addresses.path("domicilioFiscale"));
            record.num(353, 5, 0);
            record.num(435, 5, 0);
        } else {
            record.num(211, 5, 0);
            writeAddress(record, 276, 316, 318, 353, addresses.path("sedeLegale"));
            writeAddress(record, 358, 398, 400, 435, addresses.path("domicilioFiscale"));
        }
    }

    private static void readAddress(FixedRecord record, int city, int province, int street, int zip,
                                    String name, ObjectNode target) {
        var address = obj();
        present(address, "comune", record.text(city, 40));
        present(address, "provincia", record.text(province, 2));
        present(address, "via", record.text(street, 35));
        String cap = record.digits(zip, 5);
        if (!cap.equals("00000")) {
            address.put("cap", cap);
        }
        if (!address.isEmpty()) {
            if (city == 288) {
                target.withObject("/indirizzi").set(name, address);
            } else {
                target.set(name, address);
            }
        }
    }

    private static void writeAddress(FixedRecord record, int city, int province, int street,
                                     int zip, JsonNode address) {
        if (!address.isMissingNode()) {
            fields(address, "indirizzo", "comune", "provincia", "via", "cap");
        }
        record.put(city, 40, text(address, "comune"));
        record.put(province, 2, text(address, "provincia"));
        record.put(street, 35, text(address, "via"));
        String cap = text(address, "cap");
        if (!cap.isEmpty() && (!cap.matches("[0-9]{5}") || cap.equals("00000"))) {
            throw error("UNREPRESENTABLE", "cap", "Attese cinque cifre, diverse da 00000");
        }
        record.put(zip, cap.isEmpty() ? "00000" : cap);
    }

    private static boolean flag(FixedRecord record, int pos) {
        String value = record.digits(pos, 1);
        if (!value.equals("0") && !value.equals("1")) {
            throw error("INVALID_FIELD", "record M byte " + pos, "Flag deve valere 0 o 1");
        }
        return value.equals("1");
    }

    private static String type(String cf) {
        FiscalChecks.code(cf, "codiceFiscale");
        return cf.length() == 16 ? "04" : "14";
    }

    private static void start(FixedRecord record, String kind) {
        record.expect(1, kind);
        record.expect(1898, "A");
    }

    private static FixedRecord make(String kind) {
        var record = new FixedRecord(WIDTH, "record " + kind);
        record.put(1, kind);
        record.put(1898, "A");
        return record;
    }

    private static String balance(long cents) {
        String grouped = String.format(Locale.ITALY, "%,d,%02d", cents / 100, cents % 100);
        return grouped.length() <= 15 ? grouped : ungrouped(cents);
    }

    private static String ungrouped(long cents) {
        return String.format(Locale.ROOT, "%d,%02d", cents / 100, cents % 100);
    }

    private static List<String> warnings() {
        return List.of("Tracciato storico 2015; controllo ufficiale non eseguito");
    }
}
