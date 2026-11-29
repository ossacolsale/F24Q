import {readFile} from 'node:fs/promises';
import {decodeF24Q, encodeF24Q, parseJSON, toJSON} from 'f24q';

const original = parseJSON(await readFile(process.argv[2], 'utf8'));
const text = await encodeF24Q(original);
const restored = await decodeF24Q(text);
if (toJSON(original) !== toJSON(restored)) throw new Error('Dati del QR differenti');
console.log(text.slice(0, 6), restored.righe.length, restored.saldoFinaleCentesimi.toString());
