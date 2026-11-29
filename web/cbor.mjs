// Identificativi normativi F24Q2. Conservare l'ordine.
const KEYS = [
    'acconto', 'annoRiferimento', 'attendibilita', 'cap', 'civico', 'codiceAtto',
    'codiceEnte', 'codiceFiscale', 'codiceIdentificativo', 'codiceTributo', 'codiceUfficio',
    'cognome', 'comune', 'comuneNascita', 'contatti', 'contribuente', 'coobbligato',
    'creditoCentesimi', 'dataNascita', 'dataVersamento', 'debitoCentesimi', 'denominazione',
    'detrazioneCentesimi', 'dettaglio', 'domicilioFiscale', 'email', 'frazione',
    'identificativoOperazione', 'immobVariati', 'indirizzi', 'nome', 'nota', 'numeroImmobili',
    'paese', 'partitaIva', 'pec', 'provenienza', 'provincia', 'provinciaNascita',
    'rateazioneMeseRif', 'ravv', 'residenza', 'righe', 'saldo', 'saldoFinaleCentesimi',
    'schemaVersion', 'sedeLegale', 'sesso', 'sezione', 'telefono', 'tipo', 'via',
];
const SECTIONS = ['ER', 'RG', 'EL'];
const MIN_ARGUMENT = [24n, 256n, 65536n, 4294967296n];
const utf8 = new TextEncoder();
const decoder = new TextDecoder('utf-8', {fatal: true, ignoreBOM: true});

export function encodeCBOR(validated) {
    const out = [];

    function head(type, value) {
        const prefix = type << 5;
        if (value < 24n) {
            out.push(prefix | Number(value));
            return;
        }
        let code = 0;
        while (code < MIN_ARGUMENT.length - 1 && value >= MIN_ARGUMENT[code + 1]) code++;
        out.push(prefix | (24 + code));
        for (let shift = ((1 << code) - 1) * 8; shift >= 0; shift -= 8) {
            out.push(Number((value >> BigInt(shift)) & 255n));
        }
    }

    function write(item) {
        if (Array.isArray(item)) {
            head(4, BigInt(item.length));
            item.forEach(write);
        } else if (typeof item === 'object') {
            const fields = Object.keys(item).map(key => KEYS.indexOf(key)).sort((a, b) => a - b);
            head(5, BigInt(fields.length));
            for (const id of fields) {
                head(0, BigInt(id));
                const key = KEYS[id];
                if (key === 'sezione') head(0, BigInt(SECTIONS.indexOf(item[key])));
                else write(item[key]);
            }
        } else if (typeof item === 'string') {
            const bytes = utf8.encode(item);
            head(3, BigInt(bytes.length));
            out.push(...bytes);
        } else if (typeof item === 'boolean') {
            out.push(item ? 0xf5 : 0xf4);
        } else {
            head(0, item);
        }
    }

    write(validated);
    return Uint8Array.from(out);
}

export function decodeCBOR(bytes) {
    let at = 0;
    const invalid = reason => { throw new Error('CBOR F24Q non valido: ' + reason); };
    function next() {
        if (at >= bytes.length) invalid('payload troncato');
        return bytes[at++];
    }

    function argument(first) {
        const info = first & 31;
        if (info < 24) return BigInt(info);
        if (info > 27) invalid('lunghezza indefinita o codifica riservata');
        const code = info - 24;
        let value = 0n;
        for (let i = 0; i < (1 << code); i++) value = (value << 8n) | BigInt(next());
        if (value < MIN_ARGUMENT[code] || value > 9223372036854775807n) invalid('intero fuori intervallo o codifica non minima');
        return value;
    }

    function unsigned() {
        const first = next();
        if (first >>> 5 !== 0) invalid('atteso intero senza segno');
        return argument(first);
    }

    function read(depth) {
        if (depth > 8) invalid('annidamento');
        const first = next();
        if (first === 0xf4 || first === 0xf5) return first === 0xf5;
        const type = first >>> 5;
        if (![0, 3, 4, 5].includes(type)) invalid('tipo non ammesso');
        const arg = argument(first);
        if (type === 0) return arg;
        if (arg > BigInt(bytes.length - at)) invalid('lunghezza oltre il payload');
        const length = Number(arg);
        if (type === 3) {
            const text = decoder.decode(bytes.subarray(at, at + length));
            at += length;
            return text;
        }
        if (type === 4) {
            if (length > 10) invalid('array oltre dieci elementi');
            return Array.from({length}, () => read(depth + 1));
        }
        if (length > KEYS.length) invalid('troppi campi');
        const doc = {};
        let previous = -1n;
        for (let i = 0; i < length; i++) {
            const id = unsigned();
            if (id <= previous || id >= BigInt(KEYS.length)) invalid('chiave sconosciuta, duplicata o fuori ordine');
            previous = id;
            const key = KEYS[Number(id)];
            if (key === 'sezione') {
                const section = unsigned();
                if (section >= BigInt(SECTIONS.length)) invalid('sezione sconosciuta');
                doc[key] = SECTIONS[Number(section)];
            } else {
                doc[key] = read(depth + 1);
            }
        }
        return doc;
    }

    const result = read(1);
    if (at !== bytes.length) invalid('byte residui');
    return result;
}
