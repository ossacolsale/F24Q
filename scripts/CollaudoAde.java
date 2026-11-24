import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import it.f24q.F24Q;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

/** Ponte riutilizzato dal collaudo per esercitare le stesse conversioni della CLI. */
class CollaudoAde {
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        var plan = JSON.readTree(Path.of(args[0]).toFile());
        String format = plan.path("formato").asText();
        var roundTrips = new ArrayList<JsonNode>();
        for (JsonNode original : plan.path("deleghe")) {
            var in = new F24Q.Documenti(List.of(original), JSON.createObjectNode(), List.of());
            byte[] qr = F24Q.scrivi("qr-text", in);
            var decoded = F24Q.leggi("qr-text", qr, null);
            if (decoded.deleghe().size() != 1 || !F24Q.differenze(original, decoded.deleghe().get(0)).isEmpty()) {
                throw new IllegalStateException("Dati originali non conservati nel QR");
            }
            if (!Arrays.equals(qr, F24Q.scrivi("qr-text", decoded))) {
                throw new IllegalStateException("Testo QR non conservato");
            }
            roundTrips.add(decoded.deleghe().get(0));
        }
        var context = (ObjectNode) plan.path("contesto");
        var batch = new F24Q.Documenti(roundTrips, context, List.of());
        byte[] wire = F24Q.scrivi(format, batch);
        var restored = F24Q.leggi(format, wire, null);
        if (roundTrips.size() != plan.path("deleghe").size() || restored.deleghe().size() != roundTrips.size()) {
            throw new IllegalStateException("Numero di deleghe variato al ritorno");
        }
        for (int i = 0; i < roundTrips.size(); i++) {
            var differences = F24Q.differenze(roundTrips.get(i), restored.deleghe().get(i));
            if (!differences.isEmpty()) throw new IllegalStateException("Delega " + (i + 1) + " " + differences);
        }
        if (!Arrays.equals(wire, F24Q.scrivi(format, restored))) {
            throw new IllegalStateException("Contesto del tracciato non conservato al ritorno");
        }
        Files.write(Path.of(args[1]), wire);
    }
}
