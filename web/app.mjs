import {decodeQR, encodeQR, isF24QText, parseJSON, parseXML, rowShape, scalarIsInteger, shape, toJSON, toXML, validate} from './protocol.mjs';
import {drawQR, sampler, scanFrame, scanImage} from './qr-image.mjs';

const $ = id => document.getElementById(id);
const names = {
    contribuente: 'Contribuente', coobbligato: 'Coobbligato', codiceFiscale: 'Codice fiscale',
    partitaIva: 'Partita IVA', codiceAtto: 'Codice atto', identificativoOperazione: 'Identificativo operazione',
    schemaVersion: 'Versione F24Q', codiceUfficio: 'Codice ufficio', detrazioneCentesimi: 'Detrazione (€)',
    debitoCentesimi: 'Debito (€)', creditoCentesimi: 'Credito (€)', saldoFinaleCentesimi: 'Saldo (€)',
    immobVariati: 'Immobili variati', ravv: 'Ravvedimento', rateazioneMeseRif: 'Rateazione / mese',
    annoRiferimento: 'Anno di riferimento', numeroImmobili: 'Numero immobili', indirizzi: 'Indirizzi',
    sedeLegale: 'Sede legale', pec: 'PEC', comuneNascita: 'Comune di nascita', provinciaNascita: 'Provincia di nascita',
    dataVersamento: 'Data versamento', sesso: 'Sesso'
};
const title = key => names[key] ?? key[0].toUpperCase() + key.slice(1).replace(/[A-Z]/g, c => ' ' + c.toLowerCase());
let recovered, encoded, camera, timer, cameraVersion = 0, request = 0;
let cameraSettings = {};
let cameraAdjustments = Promise.resolve();
const videoPreferences = {facingMode: {ideal: 'environment'}, width: {ideal: 1920}, height: {ideal: 1080}};

function element(tag, text, className) {
    const node = document.createElement(tag);
    if (text !== undefined) node.textContent = text;
    if (className) node.className = className;
    return node;
}

function status(text = '', error = false) {
    const target = $('status');
    target.hidden = !text;
    target.textContent = text;
    target.toggleAttribute('data-error', error);
}

function show(tab, focus = true) {
    if (tab !== 'acquisizione') stopCamera();
    for (const button of document.querySelectorAll('[data-tab]')) {
        const active = button.dataset.tab === tab;
        $(button.dataset.tab).hidden = !active;
        if (active) button.setAttribute('aria-current', 'true');
        else button.removeAttribute('aria-current');
    }
    status();
    if (focus) {
        const heading = $(tab).querySelector('h2');
        heading.tabIndex = -1;
        heading.focus();
    }
}

function exportsEnabled() {
    for (const button of document.querySelectorAll('[data-export]')) button.disabled = !$('reviewed').checked;
    $('qr-result').hidden = !encoded || !$('reviewed').checked;
}

function resetReview() {
    $('reviewed').checked = false;
    encoded = undefined;
    $('qr-image').width = $('qr-image').height = 1;
    exportsEnabled();
}

function inspect(data, where) {
    recovered = validate(data);
    resetReview();
    $('checks').textContent = where === 'QR' ? 'CRC-32C e saldo verificati.' : 'Struttura e saldo verificati.';
    const summary = $('summary');
    summary.replaceChildren();
    const general = Object.fromEntries(Object.entries(data).filter(([k, v]) => k !== 'righe' && typeof v !== 'object'));
    summary.append(recap('Delega', general));
    for (const [key, value] of Object.entries(data)) {
        if (key === 'righe') {
            value.forEach((row, index) => summary.append(recap(`Riga ${index + 1}`, row)));
        } else if (typeof value === 'object') {
            summary.append(recap(title(key), value));
        }
    }
    document.querySelector('[data-tab=documento]').disabled = false;
    show('documento');
}

function recap(heading, data) {
    const section = element('section');
    section.append(element('h3', heading));
    const list = element('dl');
    for (const [key, value] of Object.entries(data)) {
        if (typeof value === 'object') {
            section.append(recap(title(key), value));
        } else {
            list.append(element('dt', title(key)),
                element('dd', key.endsWith('Centesimi') ? euro(value) + ' €' : typeof value === 'boolean' ? value ? 'Sì' : 'No' : String(value)));
        }
    }
    if (!Object.keys(data).length) section.append(element('p', 'Oggetto presente senza campi'));
    if (list.childElementCount) section.append(list);
    return section;
}

async function acquire(action, format) {
    const id = ++request;
    resetReview();
    try {
        const data = await action();
        if (id === request) inspect(data, format);
    } catch (error) {
        if (id === request) status(error.message || 'Acquisizione fallita', true);
    }
}

function stopCamera() {
    cameraVersion++;
    clearTimeout(timer);
    camera?.getTracks().forEach(track => track.stop());
    camera = undefined;
    cameraSettings = {};
    $('video').srcObject = null;
    $('camera-preview').hidden = true;
    $('torch').hidden = true;
    $('torch').setAttribute('aria-pressed', 'false');
    $('zoom-control').hidden = true;
    $('camera').textContent = 'Attiva fotocamera';
}

function adjustCamera(change, version = cameraVersion) {
    cameraAdjustments = cameraAdjustments.then(async () => {
        if (version !== cameraVersion || !camera) return;
        const track = camera.getVideoTracks()[0];
        const settings = {...cameraSettings, ...change};
        try {
            await track.applyConstraints({...videoPreferences, advanced: [settings]});
            if (version !== cameraVersion) return;
            const active = track.getSettings();
            cameraSettings = settings;
            $('torch').setAttribute('aria-pressed', String(active.torch ?? false));
            if (Number.isFinite(active.zoom)) $('zoom').value = active.zoom;
        } catch {
            if (version === cameraVersion) status('Regolazione della fotocamera non disponibile.', true);
        }
    });
}

function showCameraControls(track, version) {
    if (!track.applyConstraints) return;
    const caps = track.getCapabilities?.() ?? {};
    $('torch').hidden = caps.torch !== true && !(Array.isArray(caps.torch) && caps.torch.includes(true));
    const zoom = caps.zoom;
    if (zoom && Number.isFinite(zoom.min) && Number.isFinite(zoom.max) && zoom.max > zoom.min) {
        const input = $('zoom');
        input.min = zoom.min;
        input.max = zoom.max;
        input.step = zoom.step > 0 ? zoom.step : 'any';
        input.value = track.getSettings().zoom ?? zoom.min;
        $('zoom-control').hidden = false;
    }
    if (caps.focusMode?.includes('continuous')) adjustCamera({focusMode: 'continuous'}, version);
}

async function toggleCamera() {
    if (camera) return stopCamera();
    const version = ++cameraVersion;
    request++;
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
        return status('La fotocamera richiede un’origine sicura. Puoi scegliere una foto o incollare il testo.', true);
    }
    $('camera').disabled = true;
    try {
        const stream = await navigator.mediaDevices.getUserMedia({video: videoPreferences, audio: false});
        if (version !== cameraVersion) return stream.getTracks().forEach(track => track.stop());
        camera = stream;
        const video = $('video');
        video.srcObject = stream;
        $('camera-preview').hidden = false;
        await video.play();
        if (version !== cameraVersion) return;
        status('Fotocamera attiva. Inquadra un QR F24Q con il suo bordo bianco.');
        video.scrollIntoView({block: 'nearest'});
        $('camera').textContent = 'Ferma fotocamera';
        const track = stream.getVideoTracks()[0];
        showCameraControls(track, version);
        track.addEventListener('ended', () => { if (version === cameraVersion) stopCamera(); });
        const read = sampler();
        let attempt = 0;
        let invalidText;
        const frame = async () => {
            if (version !== cameraVersion) return;
            try {
                const data = video.videoWidth && video.videoHeight
                    && scanFrame(read, video, video.videoWidth, video.videoHeight, attempt++);
                if (data && isF24QText(data) && data !== invalidText) {
                    let document;
                    try {
                        document = await decodeQR(data, false);
                    } catch {
                        invalidText = data;
                        if (version === cameraVersion) status('QR F24Q non valido. La scansione continua.', true);
                    }
                    if (version !== cameraVersion) return;
                    if (document) {
                        inspect(document, 'QR');
                        return;
                    }
                }
                if (attempt === 16 && !invalidText) {
                    status('Avvicinati finché il QR riempie gran parte dell’inquadratura con tutto il bordo bianco. Se la lettura tarda, scatta una foto.');
                }
                timer = setTimeout(frame, attempt % 4 === 0 ? 360 : 210);
            } catch {
                stopCamera();
                status('Fotocamera non leggibile. Prova con una foto.', true);
            }
        };
        frame();
    } catch {
        if (version === cameraVersion) {
            stopCamera();
            status('Fotocamera non disponibile o accesso negato. Puoi scegliere una foto.', true);
        }
    } finally {
        $('camera').disabled = false;
    }
}

function euro(cents) {
    return (cents / 100n).toString() + ',' + (cents % 100n).toString().padStart(2, '0');
}

function centesimi(value, key) {
    const match = /^([0-9]{1,17})(?:,([0-9]{1,2}))?$/.exec(value);
    if (!match) throw new Error(`Importo non valido · ${title(key)}. Usa il formato 123,45 senza separatori delle migliaia.`);
    return BigInt(match[1]) * 100n + BigInt((match[2] ?? '').padEnd(2, '0'));
}

function inputFor(key, rule, value) {
    const label = element('label', title(key));
    let control;
    if (rule === 'bool' || ['sezione', 'sesso'].includes(key)) {
        control = element('select');
        const choices = rule === 'bool' ? [['', 'Assente'], ['true', 'Sì'], ['false', 'No']]
            : [['', 'Seleziona'], ...((key === 'sezione' ? ['ER', 'RG', 'EL'] : ['M', 'F']).map(v => [v, v]))];
        for (const [id, display] of choices) {
            const option = element('option', display);
            option.value = id;
            control.append(option);
        }
    } else {
        control = element('input');
        control.type = rule === 'date' ? 'date' : 'text';
        if (rule !== 'money') control.maxLength = scalarIsInteger(rule) ? 19 : rule === 'text' ? 1024 : 20;
        if (scalarIsInteger(rule)) control.inputMode = rule === 'money' ? 'decimal' : 'numeric';
        control.spellcheck = false;
    }
    control.dataset.field = key;
    control.value = value === undefined ? '' : rule === 'money' ? euro(value) : String(value);
    label.append(control);
    return label;
}

function editorGroup(rule, values, group) {
    const wrapper = element('div');
    if (group) wrapper.dataset.group = group;
    wrapper.toggleAttribute('data-presente', values !== undefined);
    const grid = element('div', undefined, 'grid');
    wrapper.append(grid);
    for (const [key, field] of Object.entries(rule)) {
        if (typeof field === 'object' && !(field instanceof RegExp)) {
            const details = element('details');
            details.append(element('summary', title(key)), editorGroup(field, values?.[key], key));
            wrapper.append(details);
        } else {
            grid.append(inputFor(key, field, values?.[key]));
        }
    }
    return wrapper;
}

const baseFields = Object.fromEntries(Object.entries(shape).filter(([key]) =>
    !['schemaVersion', 'righe', 'saldoFinaleCentesimi'].includes(key)));

function makeEditor(data) {
    const box = $('identity');
    // I campi del contribuente sono subito visibili per la compilazione manuale.
    const payer = element('fieldset');
    payer.append(element('legend', 'Contribuente'), editorGroup(shape.contribuente, data?.contribuente, 'contribuente'));
    const rest = {...baseFields};
    delete rest.contribuente;
    const extra = element('details');
    extra.append(element('summary', 'Coobbligato, riferimenti e altri campi'), editorGroup(rest, data));
    box.replaceChildren(payer, extra);
    $('rows').replaceChildren();
    for (const row of data?.righe ?? [undefined]) addRow(row);
}

function renumber() {
    const rows = Array.from($('rows').children);
    rows.forEach((row, i) => {
        row.querySelector('legend').textContent = `Riga ${i + 1}`;
        row.querySelector('button').disabled = rows.length === 1;
    });
    $('add').disabled = rows.length >= 10;
}

function addRow(value) {
    if ($('rows').childElementCount >= 10) return;
    const row = element('fieldset');
    const remove = element('button', 'Elimina riga', 'row-remove');
    remove.type = 'button';
    remove.addEventListener('click', () => { row.remove(); renumber(); $('add').focus(); });
    row.append(element('legend'), editorGroup(rowShape, value), remove);
    $('rows').append(row);
    renumber();
}

function harvest(wrapper, rule) {
    const result = Object.create(null);
    for (const control of wrapper.firstElementChild.querySelectorAll('[data-field]')) {
        const key = control.dataset.field;
        const value = control.value;
        if (value === '') continue;
        if (rule[key] === 'money') {
            result[key] = centesimi(value, key);
        } else if (scalarIsInteger(rule[key])) {
            if (!/^[0-9]{1,19}$/.test(value)) throw new Error(`Atteso un intero · ${title(key)}`);
            result[key] = BigInt(value);
        } else {
            result[key] = rule[key] === 'bool' ? value === 'true' : value;
        }
    }
    for (const details of Array.from(wrapper.children).slice(1)) {
        const group = details.lastElementChild;
        const key = group.dataset.group;
        const child = harvest(group, rule[key]);
        if (Object.keys(child).length || group.hasAttribute('data-presente')) result[key] = child;
    }
    return result;
}

function download(file, blob) {
    const url = URL.createObjectURL(blob);
    const link = element('a');
    link.href = url;
    link.download = file;
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
}

document.querySelectorAll('[data-tab]').forEach(button => button.addEventListener('click', () => {
    request++;
    show(button.dataset.tab);
}));
$('paste').addEventListener('submit', event => {
    event.preventDefault();
    stopCamera();
    acquire(() => decodeQR($('qr-text').value), 'QR');
});
$('camera').addEventListener('click', toggleCamera);
$('torch').addEventListener('click', () => adjustCamera({torch: $('torch').getAttribute('aria-pressed') !== 'true'}));
$('zoom').addEventListener('change', () => adjustCamera({zoom: $('zoom').valueAsNumber}));
window.addEventListener('pagehide', stopCamera);
document.addEventListener('visibilitychange', () => { if (document.hidden) stopCamera(); });
function acquireImage(event) {
    const file = event.target.files[0];
    event.target.value = '';
    if (!file) return;
    stopCamera();
    acquire(async () => decodeQR(await scanImage(file), false), 'QR');
}
$('photo').addEventListener('change', acquireImage);
$('capture').addEventListener('change', acquireImage);
$('data-file').addEventListener('change', event => {
    const file = event.target.files[0];
    event.target.value = '';
    if (!file) return;
    stopCamera();
    acquire(async () => {
        if (file.size > 128 * 1024) throw new Error('File oltre 128 KiB');
        const content = new TextDecoder('utf-8', {fatal: true, ignoreBOM: true}).decode(await file.arrayBuffer());
        return /^\s*</.test(content) ? parseXML(content) : parseJSON(content);
    }, 'file');
});
$('add').addEventListener('click', () => {
    addRow();
    $('rows').lastElementChild.querySelector('[data-field]').focus();
});
$('edit').addEventListener('click', () => { makeEditor(recovered); show('compilazione'); });
$('editor').addEventListener('submit', event => {
    event.preventDefault();
    try {
        const data = harvest($('identity').lastElementChild.lastElementChild, baseFields);
        data.contribuente = harvest($('identity').firstElementChild.lastElementChild, shape.contribuente);
        data.schemaVersion = 1n;
        data.righe = Array.from($('rows').children, row => harvest(row.children[1], rowShape));
        data.saldoFinaleCentesimi = data.righe.reduce((sum, row) =>
            sum + (row.debitoCentesimi ?? 0n) - (row.creditoCentesimi ?? 0n), 0n);
        inspect(data, 'modulo');
    } catch (error) {
        status(error.message, true);
    }
});
$('reviewed').addEventListener('change', exportsEnabled);
$('make-qr').addEventListener('click', async () => {
    if (!$('reviewed').checked) return;
    const data = recovered;
    try {
        const text = await encodeQR(data);
        if (data !== recovered || !$('reviewed').checked) return;
        drawQR($('qr-image'), text);
        encoded = text;
        exportsEnabled();
        status('QR F24Q generato.');
    } catch (error) {
        status(error.message || 'QR non generato', true);
    }
});
for (const [button, file, mime, produce] of [
    ['save-json', 'delega.json', 'application/json', () => toJSON(recovered)],
    ['save-xml', 'delega.xml', 'application/xml', () => toXML(recovered)],
    ['save-text', 'qr-f24q.txt', 'text/plain', () => encoded]
]) {
    $(button).addEventListener('click', () => {
        if (!$('reviewed').checked) return;
        try { download(file, new Blob([produce()], {type: mime})); }
        catch (error) { status(error.message, true); }
    });
}
$('save-qr').addEventListener('click', () => {
    if (!$('reviewed').checked || !encoded) return;
    const data = recovered;
    $('qr-image').toBlob(blob => {
        if (blob && recovered === data && $('reviewed').checked) download('qr-f24q.png', blob);
    }, 'image/png');
});

makeEditor();
show('acquisizione', false);
