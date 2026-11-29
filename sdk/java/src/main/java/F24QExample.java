import it.f24q.F24Q;
import java.nio.file.Files;
import java.nio.file.Path;

/** Adatta un file supportato a un modello applicativo dopo aver verificato il passaggio QR. */
class F24QExample {
    record RigaInterna(String codiceTributo, long debitoCentesimi, long creditoCentesimi) {}

    public static void main(String[] args) throws Exception {
        var input = F24Q.leggi("auto", Files.readAllBytes(Path.of(args[0])));
        for (var original : input.deleghe()) {
            String text = F24Q.encode(original);
            var letto = F24Q.decode(text);
            if (!F24Q.differenze(original, letto).isEmpty()) throw new IllegalStateException("Round-trip F24Q");
            var lines = letto.path("righe").valueStream().map(row -> new RigaInterna(
                    row.path("codiceTributo").textValue(), row.path("debitoCentesimi").longValue(),
                    row.path("creditoCentesimi").longValue())).toList();
            System.out.printf("%s %d righi, saldo %d centesimi%n", text.substring(0, 6), lines.size(),
                    letto.path("saldoFinaleCentesimi").longValue());
        }
    }
}
