import qrcode from './vendor/qrcode.mjs';

const IMAGE_LIMIT = 12 * 1024 * 1024;
const PIXEL_LIMIT = 16_000_000;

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

export function sample(source, width, height, maxSide = 1500) {
    const canvas = document.createElement('canvas');
    const factor = Math.min(1, maxSide / Math.max(width, height));
    canvas.width = Math.max(1, Math.round(width * factor));
    canvas.height = Math.max(1, Math.round(height * factor));
    const ctx = canvas.getContext('2d', {willReadFrequently: true});
    ctx.fillStyle = 'white';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.drawImage(source, 0, 0, canvas.width, canvas.height);
    return fromPixels(canvas);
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
        const data = sample(bitmap, bitmap.width, bitmap.height);
        if (!data) throw new Error('Nessun QR leggibile nell’immagine');
        return data;
    } finally {
        bitmap.close();
    }
}
