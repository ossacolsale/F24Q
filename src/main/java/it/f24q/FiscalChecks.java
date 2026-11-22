package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;

final class FiscalChecks {
    private static final String ODD = "BAFHJNPRTVBAFHJNPRTVCESULDGIMOQKWZYX";
    private static final String MONTHS = "ABCDEHLMPRST";
    private static final String OMOCODIA = "LMNPQRSTUV";

    static void validate(JsonNode document) {
        Payload.validate(document);
        person(document.get("contribuente"), "contribuente");
        if (document.has("coobbligato")) {
            code(document.at("/coobbligato/codiceFiscale").asText(), "coobbligato.codiceFiscale");
        }
    }

    static void person(JsonNode person, String field) {
        String cf = person.path("codiceFiscale").asText();
        code(cf, field + ".codiceFiscale");
        if (person.has("partitaIva")) {
            code(person.path("partitaIva").asText(), field + ".partitaIva");
        }
        if (cf.length() == 16) {
            if (person.has("dataNascita")) {
                LocalDate date = LocalDate.parse(person.get("dataNascita").asText());
                if (date.getYear() % 100 != twoDigits(cf, 6)
                        || date.getMonthValue() != MONTHS.indexOf(cf.charAt(8)) + 1
                        || date.getDayOfMonth() != twoDigits(cf, 9) % 40) {
                    throw invalid(field + ".dataNascita");
                }
            }
            if (person.has("sesso") && !person.get("sesso").asText()
                    .equals(twoDigits(cf, 9) > 40 ? "F" : "M")) {
                throw invalid(field + ".sesso");
            }
        }
    }

    static void code(String cf, String field) {
        if (cf.matches("[0-9]{11}")) {
            int total = 0;
            for (int i = 0; i < 10; i++) {
                int digit = cf.charAt(i) - '0';
                total += i % 2 == 0 ? digit : (digit * 2) / 10 + (digit * 2) % 10;
            }
            if (cf.equals("00000000000") || (10 - total % 10) % 10 != cf.charAt(10) - '0') {
                throw invalid(field);
            }
            return;
        }
        if (!cf.matches("[A-Z]{6}[0-9LMNPQRSTUV]{2}[ABCDEHLMPRST]"
                + "[0-9LMNPQRSTUV]{2}[A-Z][0-9LMNPQRSTUV]{3}[A-Z]")) {
            throw invalid(field);
        }
        int encodedDay = twoDigits(cf, 9);
        int day = encodedDay > 40 ? encodedDay - 40 : encodedDay;
        int month = MONTHS.indexOf(cf.charAt(8)) + 1;
        int year = 2000 + twoDigits(cf, 6);
        if (day < 1 || day > java.time.YearMonth.of(year, month).lengthOfMonth()) {
            throw invalid(field);
        }
        int checksum = 0;
        for (int i = 0; i < 15; i++) {
            char character = cf.charAt(i);
            boolean number = character <= '9';
            int index = number ? character - '0' : character - 'A';
            checksum += i % 2 == 0 ? ODD.charAt(number ? index : index + 10) - 'A' : index;
        }
        if (checksum % 26 != cf.charAt(15) - 'A') {
            throw invalid(field);
        }
    }

    private static int twoDigits(String cf, int index) {
        return digit(cf.charAt(index)) * 10 + digit(cf.charAt(index + 1));
    }

    private static int digit(char character) {
        return character <= '9' ? character - '0' : OMOCODIA.indexOf(character);
    }

    private static ConversionError invalid(String field) {
        return new ConversionError("FISCAL_CHECK", field, "Controllo formale non superato");
    }

    private FiscalChecks() {}
}
