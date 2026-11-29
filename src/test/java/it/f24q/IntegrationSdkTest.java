package it.f24q;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class IntegrationSdkTest {
    @Test
    void generatesQrOnlyBatchesAndSupportsConcurrentInMemoryOperations(
            @org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        var documents = F24Q.leggi("json", Files.readAllBytes(Path.of("examples/f24-semplificato.json")));
        var sample = documents.deleghe().get(0);
        var executor = Executors.newFixedThreadPool(4);
        try {
            var jobs = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 16; i++) jobs.add(executor.submit(() -> {
                String qr = F24Q.encode(sample);
                return qr.startsWith("F24Q2:") && F24Q.differenze(sample, F24Q.decode(qr + "\r\n")).isEmpty()
                        && F24Q.differenze(sample, F24Q.decodePng(F24Q.encodePng(sample))).isEmpty();
            }));
            for (var job : jobs) assertTrue(job.get(15, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
        var batch = new F24Q.Documenti(List.of(sample, sample), documents.contesto(), List.of());
        var output = dir.resolve("batch");
        var manifest = F24Q.esportaDocumenti(batch, output, false, true);
        assertEquals(2, manifest.path("riuscite").intValue());
        try (var files = Files.list(output)) {
            assertEquals(List.of("delega-0001.png", "delega-0002.png", "manifest.json"),
                    files.map(Path::getFileName).map(Path::toString).sorted().toList());
        }
        assertTrue(F24Q.catalogo().stream().anyMatch(spec -> spec.id().equals("cbi-f24")));
        var error = assertThrows(ConversionError.class, () -> F24Q.scrivi("cbi-f24", documents));
        assertEquals("FORMAT_BLOCKED", error.code());
    }
}
