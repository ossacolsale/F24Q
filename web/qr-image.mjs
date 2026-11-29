import qrcode from './vendor/qrcode.mjs';

const IMAGE_LIMIT = 12 * 1024 * 1024;
const PIXEL_LIMIT = 16_000_000;
const WIDE_CENTER = 0.78;
const SMALL_CENTER = 0.50;
const SMALL_SAMPLE = 480;

export function drawQR(canvas, text) {
    const model = qrcode(0, 'M');
    model.addData(text, 'Alphanumeric');
    model.make();
    const modules = model.getModuleCount();
    const scale = 6;
    canvas.width = canvas.height = (modules + 8) * scale;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = '#000';
    for (let y = 0; y < modules; y++) {
        for (let x = 0; x < modules; x++) {
            if (model.isDark(y, x)) ctx.fillRect((x + 4) * scale, (y + 4) * scale, scale, scale);
        }
    }
}

export function fromPixels(canvas) {
    const {data, width, height} = canvas.getContext('2d').getImageData(0, 0, canvas.width, canvas.height);
    return globalThis.jsQR(data, width, height)?.data ?? null;
}

function imageSize(bytes) {
    const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
    if (bytes.length >= 24 && view.getUint32(0) === 0x89504e47 && view.getUint32(4) === 0x0d0a1a0a
        && view.getUint32(8) === 13 && view.getUint32(12) === 0x49484452) {
        return [view.getUint32(16), view.getUint32(20), 'image/png'];
    }
    if (bytes.length < 4 || view.getUint16(0) !== 0xffd8) throw new Error('Attesa un’immagine PNG o JPEG');
    for (let at = 2; at + 7 < bytes.length;) {
        if (bytes[at++] !== 0xff) break;
        while (at < bytes.length && bytes[at] === 0xff) at++;
        const marker = bytes[at++];
        if (at + 7 > bytes.length || marker === 0xda || marker === 0xd9) break;
        const length = view.getUint16(at);
        if (length < 2) break;
        if ([0xc0, 0xc1, 0xc2, 0xc3, 0xc5, 0xc6, 0xc7, 0xc9, 0xca, 0xcb, 0xcd, 0xce, 0xcf].includes(marker)) {
            if (length < 8) break;
            return [view.getUint16(at + 5), view.getUint16(at + 3), 'image/jpeg'];
        }
        at += length;
    }
    throw new Error('Dimensioni JPEG non verificabili');
}

export function sampler() {
    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d', {willReadFrequently: true});
    return (source, width, height, maxSide, center = 0) => {
        const side = Math.max(1, Math.floor(Math.min(width, height) * center));
        const sw = center ? side : width;
        const sh = center ? side : height;
        const factor = Math.min(1, maxSide / Math.max(sw, sh));
        const tw = Math.max(1, Math.round(sw * factor));
        const th = Math.max(1, Math.round(sh * factor));
        if (canvas.width !== tw) canvas.width = tw;
        if (canvas.height !== th) canvas.height = th;
        ctx.fillStyle = '#fff';
        ctx.fillRect(0, 0, tw, th);
        ctx.drawImage(source, (width - sw) / 2, (height - sh) / 2, sw, sh, 0, 0, tw, th);
        return fromPixels(canvas);
    };
}

export function scanFrame(read, source, width, height, attempt) {
    switch (attempt % 4) {
        case 1: return read(source, width, height, 1150, WIDE_CENTER);
        // Un secondo rapporto di campionamento può correggere la stima della griglia dei QR densi.
        case 2: return read(source, width, height, SMALL_SAMPLE, SMALL_CENTER);
        case 3: return read(source, width, height, 1800);
        default: return read(source, width, height, 1050);
    }
}

export function scanStill(source, width, height) {
    const read = sampler();
    return read(source, width, height, 1500)
        ?? read(source, width, height, 1500, WIDE_CENTER)
        // Un simbolo grande al bordo può essere più leggibile a scala ridotta.
        ?? (Math.max(width, height) > 1050 ? read(source, width, height, 1050) : null)
        ?? (Math.max(width, height) > 1500 ? read(source, width, height, 2100) : null)
        ?? read(source, width, height, SMALL_SAMPLE, SMALL_CENTER);
}

export async function scanImage(file) {
    if (!file.size || file.size > IMAGE_LIMIT) throw new Error('Immagine oltre 12 MiB o vuota');
    const header = new Uint8Array(await file.slice(0, 512 * 1024).arrayBuffer());
    const [width, height, type] = imageSize(header);
    if (!width || !height || width * height > PIXEL_LIMIT) throw new Error('Immagine oltre 16 megapixel o non valida');
    // Si sceglie il decoder dall’intestazione verificata, anche con estensione errata.
    const bitmap = await createImageBitmap(file.slice(0, file.size, type));
    try {
        if (!bitmap.width || !bitmap.height || bitmap.width * bitmap.height > PIXEL_LIMIT) {
            throw new Error('Dimensioni dell’immagine non valide');
        }
        const data = scanStill(bitmap, bitmap.width, bitmap.height);
        if (!data) throw new Error('Nessun QR leggibile nell’immagine');
        return data;
    } finally {
        bitmap.close();
    }
}
