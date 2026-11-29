import {decodeF24Q, encodeF24Q, parseJSON, toJSON} from '../../web/f24q.mjs';

const output = document.querySelector('#risultato');
try {
    const response = await fetch('../../examples/f24-semplificato.json');
    if (!response.ok) throw new Error('Esempio JSON indisponibile');
    const original = parseJSON(await response.text());
    const text = await encodeF24Q(original);
    const restored = await decodeF24Q(text);
    if (toJSON(original) !== toJSON(restored)) throw new Error('Dati del QR differenti');
    output.textContent = text.slice(0, 6) + ' · saldo in centesimi ' + restored.saldoFinaleCentesimi;
    output.dataset.ok = 'true';
} catch (error) {
    output.textContent = error.message;
    output.dataset.ok = 'false';
}
