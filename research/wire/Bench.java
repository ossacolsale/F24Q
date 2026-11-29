import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.EncodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.qrcode.QRCodeMultiReader;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.Encoder;
import it.f24q.F24Q;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

class Bench {
    public static void main(String[] args) throws Exception {
        var json = new ObjectMapper();
        var work = Path.of(args[1]);
        var results = json.createArrayNode();
        if (args[0].equals("render")) {
            for (var entry : json.readTree(work.toFile())) {
                var hints = entry.has("mask") ? Map.of(EncodeHintType.QR_MASK_PATTERN, entry.path("mask").asInt())
                        : Map.<EncodeHintType, Integer>of();
                var code = Encoder.encode(entry.path("text").asText(),
                        ErrorCorrectionLevel.valueOf(entry.path("level").asText()), hints);
                var matrix = code.getMatrix();
                int modules = matrix.getWidth();
                int side = (modules + 8) * 6;
                var image = new BufferedImage(side, side, BufferedImage.TYPE_BYTE_BINARY);
                for (int y = 0; y < side; y++) {
                    for (int x = 0; x < side; x++) {
                        int row = y / 6 - 4;
                        int col = x / 6 - 4;
                        boolean dark = row >= 0 && row < modules && col >= 0 && col < modules
                                && matrix.get(col, row) == 1;
                        image.setRGB(x, y, dark ? 0xff000000 : 0xffffffff);
                    }
                }
                ImageIO.write(image, "png", work.resolveSibling(entry.path("file").asText()).toFile());
                results.addObject().put("file", entry.path("file").asText())
                        .put("version", code.getVersion().getVersionNumber()).put("mask", code.getMaskPattern());
            }
            System.out.println(json.writeValueAsString(results));
        } else if (args[0].equals("read-png")) {
            for (var entry : json.readTree(work.toFile())) {
                var file = work.resolveSibling(entry.path("file").asText());
                var image = ImageIO.read(file.toFile());
                int width = image.getWidth(), height = image.getHeight();
                var pixels = image.getRGB(0, 0, width, height, null, 0, width);
                var bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(width, height, pixels)));
                long start = System.nanoTime();
                boolean matched = false;
                try {
                    var codes = new QRCodeMultiReader().decodeMultiple(
                            bitmap, Map.of(com.google.zxing.DecodeHintType.TRY_HARDER, true));
                    matched = codes.length == 1 && codes[0].getText().equals(entry.path("text").asText());
                } catch (com.google.zxing.NotFoundException ignored) { /* Scena non leggibile. */ }
                results.addObject().put("file", entry.path("file").asText()).put("matched", matched)
                        .put("decode_ms", (System.nanoTime() - start) / 1_000_000.0);
            }
            System.out.println(json.writeValueAsString(results));
        } else if (args[0].equals("baseline")) {
            try (var paths = Files.list(work.resolve("cases"))) {
                for (var file : paths.sorted().toList()) {
                    var bytes = Files.readAllBytes(file);
                    var document = F24Q.leggi("json", bytes, null);
                    var row = results.addObject().put("case", file.getFileName().toString().replace(".json", ""));
                    byte[] qr;
                    try {
                        qr = F24Q.scrivi("qr-text", document);
                    } catch (java.io.IOException full) {
                        if (!full.getMessage().contains("Capienza")) throw full;
                        row.put("oversize", true);
                        continue;
                    }
                    long[] encode = new long[7];
                    long[] decode = new long[7];
                    for (int i = 0; i < encode.length; i++) {
                        long start = System.nanoTime();
                        F24Q.scrivi("qr-text", document);
                        encode[i] = System.nanoTime() - start;
                        start = System.nanoTime();
                        var read = F24Q.leggi("qr-text", qr, null);
                        decode[i] = System.nanoTime() - start;
                        if (!F24Q.differenze(document.deleghe().get(0), read.deleghe().get(0)).isEmpty()) {
                            throw new IllegalStateException("Dati Java incoerenti");
                        }
                    }
                    var text = new String(qr, 0, qr.length - 1, StandardCharsets.US_ASCII);
                    row.put("text", text).put("qr_M", Encoder.encode(text, ErrorCorrectionLevel.M).getVersion().getVersionNumber());
                    times(row, "encode", encode);
                    times(row, "decode", decode);
                }
            }
            json.writerWithDefaultPrettyPrinter().writeValue(work.resolve("baseline-java.json").toFile(), results);
            var capacities = json.createObjectNode();
            var cases = json.readTree(work.resolve("finalists.json").toFile());
            for (var entry : cases.properties()) {
                var candidates = capacities.putObject(entry.getKey());
                for (var wire : entry.getValue().properties()) {
                    var versions = candidates.putObject(wire.getKey());
                    for (var level : ErrorCorrectionLevel.values()) {
                        int qr = 0;
                        try { qr = Encoder.encode(wire.getValue().asText(), level).getVersion().getVersionNumber(); }
                        catch (com.google.zxing.WriterException full) { /* Oltre la versione 40. */ }
                        versions.put(level.name(), qr);
                    }
                }
            }
            json.writerWithDefaultPrettyPrinter().writeValue(work.resolve("zxing-capacity.json").toFile(), capacities);
        } else {
            for (var scene : json.readTree(work.resolve("scenes.json").toFile())) {
                byte[] grayscale = Files.readAllBytes(work.resolve(scene.path("file").asText()));
                int[] rgb = new int[grayscale.length];
                for (int i = 0; i < grayscale.length; i++) rgb[i] = Byte.toUnsignedInt(grayscale[i]) * 0x010101;
                int side = scene.path("side").asInt();
                var bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(side, side, rgb)));
                long start = System.nanoTime();
                boolean matched = false;
                try {
                    var qr = new QRCodeMultiReader().decodeMultiple(bitmap, java.util.Map.of(com.google.zxing.DecodeHintType.TRY_HARDER, true));
                    matched = qr.length == 1 && qr[0].getText().equals(scene.path("text").asText());
                } catch (com.google.zxing.NotFoundException ignored) { /* Scena non leggibile. */ }
                results.addObject().put("file", scene.path("file").asText())
                        .put("matched", matched).put("decode_ms", (System.nanoTime() - start) / 1_000_000.0);
            }
            json.writerWithDefaultPrettyPrinter().writeValue(work.resolve("optical-zxing.json").toFile(), results);
        }
    }

    static void times(com.fasterxml.jackson.databind.node.ObjectNode row, String name, long[] values) {
        Arrays.sort(values);
        row.put(name + "_p50_ms", values[3] / 1_000_000.0);
        row.put(name + "_p95_ms", values[6] / 1_000_000.0);
        row.put(name + "_worst_ms", values[6] / 1_000_000.0);
    }
}
