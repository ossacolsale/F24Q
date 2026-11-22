package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Set;

import static it.f24q.Telematic.*;

final class OfficialReport {
    private static final Set<String> OUTCOMES = Set.of("passed", "failed", "not-run");

    static ObjectNode record(String format, byte[] source, String version, String outcome, byte[] evidence) {
        FormatSpec spec = Formats.byId(format).spec();
        if (!spec.state().equals("experimental-historical") || !version.matches("[0-9][0-9.]{0,31}")
                || !OUTCOMES.contains(outcome) || (outcome.equals("not-run") && evidence != null)) {
            throw error("INVALID_REPORT", "report", "Formato, versione o esito non validi");
        }
        var report = obj().put("formato", format).put("versioneValidatoreDichiarata", version)
                .put("esitoDichiarato", outcome).put("dataRegistrazione", LocalDate.now().toString())
                .put("sha256Fornitura", hash(source)).put("verificaEsterna", "declared");
        if (evidence != null) {
            report.put("sha256Evidenza", hash(evidence));
        }
        return report;
    }

    static ObjectNode verify(JsonNode report, byte[] source, byte[] evidence) {
        fields(report, "report", "formato", "versioneValidatoreDichiarata", "esitoDichiarato",
                "dataRegistrazione", "sha256Fornitura", "verificaEsterna", "sha256Evidenza");
        var result = record(required(report, "formato"), source, required(report, "versioneValidatoreDichiarata"),
                required(report, "esitoDichiarato"), evidence);
        equal(required(report, "verificaEsterna"), "declared", "report.verificaEsterna");
        equal(required(report, "sha256Fornitura"), result.path("sha256Fornitura").asText(),
                "report.sha256Fornitura");
        equal(text(report, "sha256Evidenza"), text(result, "sha256Evidenza"), "report.sha256Evidenza");
        return obj().put("hashCorrispondenti", true).put("verificaEsterna", "declared")
                .put("esitoDichiarato", result.path("esitoDichiarato").asText());
    }

    private static String hash(byte[] source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private OfficialReport() {}
}
