package it.f24q;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.WriterException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.qrcode.QRCodeMultiReader;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.decoder.Mode;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

final class Qr {
    static final int QUIET = 4;
    private static final long MAX_PIXELS = 20_000_000;
    private static final int PNG_MODULE = 6;

    static ByteMatrix matrix(String text) throws IOException {
        try {
            var code = Encoder.encode(text, ErrorCorrectionLevel.M);
            if (code.getMode() != Mode.ALPHANUMERIC) {
                throw new IOException("Il testo F24Q deve usare la modalità QR alfanumerica");
            }
            return code.getMatrix();
        } catch (WriterException error) {
            throw new IOException("Il documento supera la capienza di un singolo QR", error);
        }
    }

    static byte[] png(String text) throws IOException {
        ByteMatrix qr = matrix(text);
        int side = (qr.getWidth() + 2 * QUIET) * PNG_MODULE;
        var image = new BufferedImage(side, side, BufferedImage.TYPE_BYTE_BINARY);
        var painter = image.createGraphics();
        try {
            painter.setColor(java.awt.Color.WHITE);
            painter.fillRect(0, 0, side, side);
            painter.setColor(java.awt.Color.BLACK);
            for (int y = 0; y < qr.getHeight(); y++) {
                for (int x = 0; x < qr.getWidth(); x++) {
                    if (qr.get(x, y) == 1) {
                        painter.fillRect((x + QUIET) * PNG_MODULE, (y + QUIET) * PNG_MODULE,
                                PNG_MODULE, PNG_MODULE);
                    }
                }
            }
        } finally {
            painter.dispose();
        }
        var output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "PNG", output)) {
            throw new IOException("Encoder PNG non disponibile");
        }
        return output.toByteArray();
    }

    static String readPng(byte[] bytes) throws IOException {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Immagine PNG non riconosciuta");
            }
            var reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase("png")) {
                    throw new IOException("Attesa un'immagine PNG");
                }
                reader.setInput(input, true, true);
                checkDimensions(reader.getWidth(0), reader.getHeight(0));
                return readImage(reader.read(0));
            } finally {
                reader.dispose();
            }
        }
    }

    static String readImage(BufferedImage image) throws IOException {
        int width = image.getWidth();
        int height = image.getHeight();
        checkDimensions(width, height);
        var source = new RGBLuminanceSource(width, height,
                image.getRGB(0, 0, width, height, null, 0, width));
        var bitmap = new BinaryBitmap(new HybridBinarizer(source));
        try {
            var decoded = new QRCodeMultiReader().decodeMultiple(
                    bitmap, Map.of(DecodeHintType.TRY_HARDER, true));
            if (decoded.length != 1) {
                throw new IOException("Inquadrare un solo QR leggibile");
            }
            return decoded[0].getText();
        } catch (NotFoundException error) {
            throw new IOException("Nessun QR leggibile nell'immagine", error);
        }
    }

    private static void checkDimensions(int width, int height) throws IOException {
        if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
            throw new IOException("Dimensioni immagine oltre limite");
        }
    }

    private Qr() {}
}
