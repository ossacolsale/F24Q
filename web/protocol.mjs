import {decodeCBOR, encodeCBOR} from './cbor.mjs';

const MAX_JSON = 32768;
const MAX_XML = 128 * 1024;
export const MAX_QR = 3391;
export const NS = 'urn:f24q:documento:1';
const LONG_MAX = 9223372036854775807n;
const ALPHABET = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:';
const utf8 = new TextEncoder();
const decoder = new TextDecoder('utf-8', {fatal: true, ignoreBOM: true});

const fields = (names, type) => Object.fromEntries(names.split(' ').map(key => [key, type]));
const cf = /(?:[A-Z0-9]{16}|[0-9]{11})/;
const digits = n => new RegExp(`[0-9]{${n}}`);
const address = fields('via civico dettaglio frazione comune provincia cap paese', 'text');
export const rowShape = {
    sezione: /ER|RG|EL/, codiceTributo: /[A-Z0-9]{4}/, codiceEnte: /[A-Z0-9]{1,4}/,
    annoRiferimento: digits(4), rateazioneMeseRif: digits(4),
    ...fields('ravv immobVariati acconto saldo', 'bool'),
    numeroImmobili: 'count', ...fields('detrazioneCentesimi debitoCentesimi creditoCentesimi', 'money')
};
export const shape = {
    schemaVersion: 'version',
    contribuente: {codiceFiscale: cf, partitaIva: digits(11),
        ...fields('cognome nome denominazione comuneNascita provinciaNascita', 'text'),
        dataNascita: 'date', sesso: /M|F/},
    coobbligato: {codiceFiscale: cf, codiceIdentificativo: digits(2)},
    codiceUfficio: /[A-Z0-9]{1,3}/, codiceAtto: /[0-9]{1,11}/, identificativoOperazione: /[A-Z0-9]{1,20}/,
    dataVersamento: 'date', righe: [rowShape], saldoFinaleCentesimi: 'money',
    indirizzi: {sedeLegale: address, domicilioFiscale: address, residenza: address},
    contatti: fields('email pec telefono', 'text'),
    provenienza: fields('tipo attendibilita nota', 'text')
};

function requireThat(valid, message) {
    if (!valid) throw new Error(message);
}

function matches(pattern, value) {
    const m = pattern.exec(value);
    return m?.index === 0 && m[0].length === value.length;
}

export function scalarIsInteger(rule) {
    return ['money', 'version', 'count'].includes(rule);
}

function dateIsValid(value) {
    if (!matches(/[0-9]{4}-[0-9]{2}-[0-9]{2}/, value)) return false;
    const [year, month, day] = value.split('-').map(Number);
    const leap = year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0);
    const days = [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
    return year > 0 && day > 0 && day <= days[month - 1];
}

function validateValue(value, rule, path) {
    if (Array.isArray(rule)) {
        requireThat(Array.isArray(value) && value.length >= 1 && value.length <= 10, 'Servono da 1 a 10 righe');
        value.forEach((row, i) => validateValue(row, rule[0], `riga ${i + 1}`));
    } else if (rule instanceof RegExp) {
        requireThat(typeof value === 'string' && matches(rule, value), `Formato non valido · ${path}`);
    } else if (typeof rule === 'object') {
        requireThat(value !== null && typeof value === 'object' && !Array.isArray(value), `Oggetto atteso · ${path}`);
        for (const key of Object.keys(value)) {
            requireThat(Object.hasOwn(rule, key), `Campo sconosciuto · ${path}`);
            validateValue(value[key], rule[key], path + '.' + key);
        }
    } else {
        const valid = {
            version: value === 1n,
            count: typeof value === 'bigint' && value >= 0n && value <= 999n,
            money: typeof value === 'bigint' && value >= 0n && value <= LONG_MAX,
            bool: typeof value === 'boolean',
            date: typeof value === 'string' && dateIsValid(value),
            text: typeof value === 'string' && value.length <= 1024
                && !/[\u0000-\u001F\u007F-\u009F\uD800-\uDFFF]/u.test(value)
                && !matches(/[ \u1680\u2000-\u2006\u2008-\u200A\u2028\u2029\u205F\u3000]*/, value)
        };
        requireThat(valid[rule], `Valore non valido · ${path}`);
    }
}

export function validate(document) {
    validateValue(document, shape, 'documento');
    requireThat(document.schemaVersion === 1n && document.contribuente?.codiceFiscale
        && document.righe && Object.hasOwn(document, 'saldoFinaleCentesimi'), 'Mancano versione, contribuente, righe o saldo');
    if (document.coobbligato) {
        requireThat(document.coobbligato.codiceFiscale && document.coobbligato.codiceIdentificativo,
            'Mancano dati del coobbligato');
    }
    let total = 0n;
    for (const [i, row] of document.righe.entries()) {
        const debit = Object.hasOwn(row, 'debitoCentesimi');
        requireThat(row.sezione && row.codiceTributo && debit !== Object.hasOwn(row, 'creditoCentesimi'),
            `Sezione, tributo e un importo richiesti · riga ${i + 1}`);
        total += debit ? row.debitoCentesimi : -row.creditoCentesimi;
    }
    requireThat(total === document.saldoFinaleCentesimi, 'Il saldo non coincide con debiti meno crediti');
    return document;
}

export function parseJSON(text) {
    requireThat(utf8.encode(text).length <= MAX_JSON, 'JSON oltre 32768 byte');
    let at = 0;
    const tokens = /[ \n\r\t]*(?:"(?:[^"\\\u0000-\u001F]|\\(?:["\\/bfnrt]|u[0-9A-Fa-f]{4}))*"|(?:-?(?:0|[1-9][0-9]*))|true|false|null|[{}\[\],:])/y;
    let token;
    function next() {
        tokens.lastIndex = at;
        const match = tokens.exec(text);
        token = match?.[0].trimStart();
        if (match) at = tokens.lastIndex;
    }
    function consume(wanted) {
        requireThat(token === wanted, 'Sintassi JSON non valida');
        next();
    }
    function value(depth) {
        requireThat(depth <= 8 && token !== undefined, 'JSON incompleto o troppo annidato');
        if (token === '{') {
            next();
            const result = Object.create(null);
            if (token !== '}') {
                for (;;) {
                    requireThat(token?.startsWith('"'), 'Chiave JSON non valida');
                    const key = JSON.parse(token); // Solo una stringa già isolata dal tokenizer.
                    requireThat(!Object.hasOwn(result, key), 'Chiave JSON duplicata');
                    next();
                    consume(':');
                    result[key] = value(depth + 1);
                    if (token !== ',') break;
                    next();
                }
            }
            consume('}');
            return result;
        }
        if (token === '[') {
            next();
            const result = [];
            if (token !== ']') {
                for (;;) {
                    result.push(value(depth + 1));
                    if (token !== ',') break;
                    next();
                }
            }
            consume(']');
            return result;
        }
        const literal = token;
        next();
        if (literal[0] === '"') return JSON.parse(literal);
        if (literal === 'true' || literal === 'false') return literal === 'true';
        requireThat(literal.length <= 20 && matches(/-?[0-9]+/, literal), 'Atteso un intero JSON, un booleano o una stringa');
        return BigInt(literal);
    }
    next();
    const document = value(1);
    requireThat(!token && /^[ \r\n\t]*$/.test(text.slice(at)), 'Contenuto residuo nel JSON');
    return validate(document);
}

function serialize(value, indent, depth) {
    if (typeof value === 'bigint') return value.toString();
    if (typeof value !== 'object') return JSON.stringify(value);
    const array = Array.isArray(value);
    const items = array ? value.map(item => serialize(item, indent, depth + 1))
        : Object.keys(value).sort().map(key => JSON.stringify(key) + (indent ? ': ' : ':')
            + serialize(value[key], indent, depth + 1));
    const body = indent && items.length ? '\n' + indent.repeat(depth + 1)
        + items.join(',\n' + indent.repeat(depth + 1)) + '\n' + indent.repeat(depth) : items.join(',');
    return array ? '[' + body + ']' : '{' + body + '}';
}

export function toJSON(document, pretty = false) {
    const text = serialize(validate(document), pretty ? '  ' : '', 0);
    requireThat(utf8.encode(text).length <= MAX_JSON, 'JSON oltre 32768 byte');
    return text;
}

export function crc32c(bytes) {
    let crc = 0xffffffff;
    for (const byte of bytes) {
        crc ^= byte;
        for (let bit = 0; bit < 8; bit++) crc = (crc >>> 1) ^ ((crc & 1) ? 0x82f63b78 : 0);
    }
    return (~crc) >>> 0;
}

export function base45(bytes) {
    let text = '';
    for (let i = 0; i < bytes.length; i += 2) {
        const pair = i + 1 < bytes.length;
        const value = pair ? bytes[i] * 256 + bytes[i + 1] : bytes[i];
        text += ALPHABET[value % 45] + ALPHABET[Math.floor(value / 45) % 45]
            + (pair ? ALPHABET[Math.floor(value / 2025)] : '');
    }
    return text;
}

function unbase45(text) {
    requireThat(text.length % 3 !== 1, 'Lunghezza Base45 non valida');
    const output = new Uint8Array(Math.floor(text.length * 2 / 3));
    for (let i = 0, out = 0; i < text.length; i += 3) {
        const pair = i + 2 < text.length;
        const a = ALPHABET.indexOf(text[i]);
        const b = ALPHABET.indexOf(text[i + 1]);
        const c = pair ? ALPHABET.indexOf(text[i + 2]) : 0;
        const value = a + 45 * b + 2025 * c;
        requireThat(Math.min(a, b, c) >= 0 && value <= (pair ? 65535 : 255), 'Gruppo Base45 non valido');
        if (pair) output[out++] = value >> 8;
        output[out++] = value & 255;
    }
    return output;
}

async function transform(bytes, stream, limit) {
    const reader = new Blob([bytes]).stream().pipeThrough(stream).getReader();
    const output = new Uint8Array(limit);
    let offset = 0;
    try {
        for (;;) {
            const {value, done} = await reader.read();
            if (done) return output.slice(0, offset);
            if (offset + value.length > limit) {
                await reader.cancel();
                throw new Error('Limite di compressione o espansione superato');
            }
            output.set(value, offset);
            offset += value.length;
        }
    } finally {
        reader.releaseLock();
    }
}

export async function encodeQR(document) {
    toJSON(document); // Validazione e limite del modello logico.
    const body = encodeCBOR(document);
    requireThat(body.length <= MAX_JSON, 'CBOR oltre 32768 byte');
    const frame = new Uint8Array(body.length + 4);
    frame.set(body);
    new DataView(frame.buffer).setUint32(body.length, crc32c(body));
    const compressed = await transform(frame, new CompressionStream('deflate'), Math.floor((MAX_QR - 6) * 2 / 3));
    return 'F24Q2:' + base45(compressed);
}

export function isF24QText(text) { return text.startsWith('F24Q2:') || text.startsWith('F24Q1:'); }

export async function decodeQR(input, fileDelimiter = true) {
    const text = fileDelimiter ? input.replace(/\r?\n$/, '') : input;
    requireThat(isF24QText(text) && text.length <= MAX_QR, 'Prefisso o capienza QR F24Q non validi');
    const compressed = unbase45(text.slice(6));
    requireThat(compressed.length >= 6 && (compressed[0] & 15) === 8 && (compressed[1] & 32) === 0,
        'Atteso un singolo stream zlib senza dizionario');
    let frame;
    try {
        frame = await transform(compressed, new DecompressionStream('deflate'), MAX_JSON + 4);
    } catch {
        throw new Error('Stream zlib non valido, con residui o oltre limite');
    }
    requireThat(frame.length > 4, 'Payload QR incompleto');
    const body = frame.subarray(0, -4);
    requireThat(crc32c(body) === new DataView(frame.buffer).getUint32(body.length), 'CRC-32C non valido');
    if (text.startsWith('F24Q1:')) return parseJSON(decoder.decode(body));
    const document = decodeCBOR(body);
    toJSON(document);
    return document;
}

function xmlChildren(element, rule, depth) {
    requireThat(depth <= 8, 'XML troppo annidato');
    const result = Array.isArray(rule) ? [] : Object.create(null);
    for (const node of element.childNodes) {
        if (node.nodeType === 8 || ((node.nodeType === 3 || node.nodeType === 4) && /^[ \r\n\t]*$/.test(node.data))) continue;
        requireThat(node.nodeType === 1 && node.namespaceURI === NS, 'Nodo o namespace XML sconosciuto');
        const key = node.localName;
        if (Array.isArray(rule)) {
            requireThat(key === 'riga' && result.length < 10, 'Riga XML non valida');
            result.push(xmlValue(node, rule[0], depth + 1));
        } else {
            requireThat(Object.hasOwn(rule, key) && !Object.hasOwn(result, key), 'Elemento XML sconosciuto o duplicato');
            result[key] = xmlValue(node, rule[key], depth + 1);
        }
    }
    return result;
}

function xmlValue(element, rule, depth) {
    let encoded = false;
    for (const attr of element.attributes) {
        if (attr.namespaceURI === 'http://www.w3.org/2000/xmlns/') continue;
        requireThat(rule === 'text' && attr.name === 'encoding' && attr.value === 'base64', 'Attributo XML sconosciuto');
        encoded = true;
    }
    if (typeof rule === 'object' && !(rule instanceof RegExp)) return xmlChildren(element, rule, depth);
    requireThat(Array.from(element.childNodes).every(n => [3, 4, 8].includes(n.nodeType)), 'Contenuto XML inatteso');
    const value = element.textContent;
    if (scalarIsInteger(rule)) {
        const number = value.replace(/^[ \t\r\n]+|[ \t\r\n]+$/g, '').replace(/^([+-]?)0+(?=[0-9])/, '$1');
        requireThat(number.length <= 20 && matches(/[+-]?[0-9]+/, number), 'Intero XML non valido');
        return BigInt(number);
    }
    if (rule === 'bool') {
        const flag = value.replace(/^[ \t\r\n]+|[ \t\r\n]+$/g, '');
        requireThat(['0', '1', 'true', 'false'].includes(flag), 'Booleano XML non valido');
        return flag === '1' || flag === 'true';
    }
    if (!encoded) return value;
    requireThat(value.length <= 5500 && matches(/[A-Za-z0-9+/]+={0,2}/, value),
        'Codifica Base64 XML non valida');
    return decoder.decode(Uint8Array.from(atob(value), char => char.charCodeAt(0)));
}

export function parseXML(text) {
    requireThat(utf8.encode(text).length <= MAX_XML && !/<!DOCTYPE|<!ENTITY/i.test(text), 'XML oltre limite o DTD vietato');
    const xml = new DOMParser().parseFromString(text, 'application/xml');
    const root = xml.documentElement;
    requireThat(!xml.doctype && root?.localName === 'f24q' && root.namespaceURI === NS
        && Array.from(xml.childNodes).every(n => [1, 8].includes(n.nodeType)), 'XML F24Q v1 non valido');
    return validate(xmlValue(root, shape, 1));
}

export function toXML(document) {
    function escape(value) {
        return value.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');
    }
    function render(key, value) {
        if (Array.isArray(value)) return `<${key}>${value.map(row => render('riga', row)).join('')}</${key}>`;
        if (typeof value === 'object') return `<${key}>${children(value)}</${key}>`;
        const text = String(value);
        if (/[\ufffe\uffff]/.test(text)) {
            return `<${key} encoding="base64">${btoa(String.fromCharCode(...utf8.encode(text)))}</${key}>`;
        }
        return `<${key}>${escape(text)}</${key}>`;
    }
    const children = value => Object.keys(value).sort().map(key => render(key, value[key])).join('');
    const xml = `<?xml version="1.0" encoding="UTF-8"?><f24q xmlns="${NS}">${children(validate(document))}</f24q>`;
    requireThat(utf8.encode(xml).length <= MAX_XML, 'XML oltre limite');
    return xml;
}
