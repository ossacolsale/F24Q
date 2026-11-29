import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createServer} from 'node:http';
import {createRequire} from 'node:module';
import {execFileSync} from 'node:child_process';
import {deflateSync} from 'node:zlib';
import {mkdtemp, readFile, rm, writeFile} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {extname, join, resolve, sep} from 'node:path';
import {fileURLToPath} from 'node:url';
import {base45, crc32c, decodeQR, encodeQR, parseJSON, toJSON} from '../protocol.mjs';

const require = createRequire(import.meta.url);
const root = fileURLToPath(new URL('../..', import.meta.url));
const jar = resolve(root, process.env.F24Q_JAR ?? 'target/f24q-1.0.0.jar');
const sample = join(root, 'src/test/resources/it/f24q/stress.json');
const web = join(root, 'web');
const cli = (...args) => execFileSync('java', ['-jar', jar, ...args], {encoding: 'utf8', timeout: 25000});

test('Vettori v1, CRC, numeri esatti e rifiuto di stream malevoli', async () => {
    const vectors = join(root, 'src/test/resources/it/f24q');
    const valid = await readFile(join(vectors, 'reference-v1.txt'), 'utf8');
    const expected = parseJSON(await readFile(join(root, 'examples/f24-semplificato.json'), 'utf8'));
    assert.equal(toJSON(await decodeQR(valid)), toJSON(expected));
    assert.equal(crc32c(Buffer.from('123456789')), 0xe3069283);
    await assert.rejects(decodeQR(await readFile(join(vectors, 'invalid-v1.txt'), 'utf8')));
    await assert.rejects(decodeQR(valid.trimEnd() + ' '));
    const validJson = Buffer.from(toJSON(expected), 'utf8');
    const frame = Buffer.alloc(validJson.length + 4);
    validJson.copy(frame);
    frame.writeUInt32BE(crc32c(validJson), validJson.length);
    await assert.rejects(decodeQR('F24Q1:' + base45(Buffer.concat([deflateSync(frame), Buffer.from([0])]))));
    await assert.rejects(decodeQR('F24Q1:' + base45(deflateSync(Buffer.alloc(32773)))), /limite/);
    frame[0] ^= 1;
    await assert.rejects(decodeQR('F24Q1:' + base45(deflateSync(frame))), /CRC/);
    assert.throws(() => parseJSON('{"schemaVersion":1,"schemaVersion":1}'), /duplicata/);
    assert.throws(() => parseJSON('{"schemaVersion":1,"\u005fsconosciuto":0}'), /sconosciuto/);
    assert.throws(() => parseJSON(String.raw`{"schemaVersion":1,"\u0073chemaVersion":1}`), /duplicata/);
});

test('Vettori indipendenti v2 e rifiuto del CBOR non canonico', async () => {
    const vectors = join(root, 'src/test/resources/it/f24q');
    for (const [suffix, file] of [['', join(root, 'examples/f24-semplificato.json')],
        ['-stress', sample], ['-exact', join(vectors, 'exact-v2.json')]]) {
        const expected = parseJSON(await readFile(file, 'utf8'));
        const reference = await readFile(join(vectors, 'reference-v2' + suffix + '.txt'), 'utf8');
        assert.equal(toJSON(await decodeQR(reference)), toJSON(expected));
        const encoded = await encodeQR(expected);
        assert.ok(encoded.startsWith('F24Q2:'));
        assert.equal(toJSON(await decodeQR(encoded)), toJSON(expected));
    }
    for (const hex of ['a200f400f5', 'a2010100f4', 'a1001801', 'bf00f4ff', 'c001',
        '1b8000000000000000', 'a000', 'a118346161', 'a10061ff', '9b7fffffffffffffff']) {
        const body = Buffer.from(hex, 'hex');
        const frame = Buffer.alloc(body.length + 4);
        body.copy(frame);
        frame.writeUInt32BE(crc32c(body), body.length);
        await assert.rejects(decodeQR('F24Q2:' + base45(deflateSync(frame))), undefined, hex);
    }
    for (const caseName of ['crc', 'duplicato', 'limite']) {
        const text = await readFile(join(vectors, 'invalid-v2-' + caseName + '.txt'), 'utf8');
        await assert.rejects(decodeQR(text), undefined, caseName);
    }
});

test('Browser mobile, entrambi i wire da foto e video, scambio Java e revisione', async () => {
    const {firefox} = require('playwright');
    const temp = await mkdtemp(join(tmpdir(), 'f24q-web-'));
    const server = createServer(async (req, res) => {
        const url = new URL(req.url, 'http://127.0.0.1');
        const path = resolve(web, '.' + (url.pathname === '/' ? '/index.html' : url.pathname));
        try {
            if (!path.startsWith(web + sep)) throw new Error('invalid path');
            const ext = extname(path);
            const known = {'.html': 'text/html', '.css': 'text/css', '.svg': 'image/svg+xml', '.js': 'text/javascript', '.mjs': 'text/javascript'};
            if (!Object.hasOwn(known, ext)) throw new Error('invalid type');
            res.writeHead(200, {'Content-Type': known[ext] + '; charset=utf-8'});
            res.end(await readFile(path));
        } catch {
            if (!res.headersSent) res.writeHead(404);
            res.end();
        }
    });
    let browser;
    try {
        await new Promise((ok, fail) => server.listen(0, '127.0.0.1', ok).on('error', fail));
        const origin = 'http://127.0.0.1:' + server.address().port;
        browser = await firefox.launch({executablePath: process.env.F24Q_FIREFOX});
        const page = await browser.newPage({viewport: {width: 390, height: 844}, acceptDownloads: true});
        const remote = [];
        const errors = [];
        page.on('request', request => {
            if (!request.url().startsWith(origin + '/') && !request.url().startsWith('blob:')) remote.push(request.url());
        });
        page.on('pageerror', error => errors.push(error.message));
        await page.goto(origin);
        assert.ok(await page.locator('.brand').evaluate(img => img.complete && img.naturalWidth > 0));
        if (process.env.F24Q_WEB_SCREENSHOT) await page.screenshot({path: process.env.F24Q_WEB_SCREENSHOT, fullPage: true});

        const inputs = {};
        for (const [name, source] of Object.entries({normale: join(root, 'examples/f24-semplificato-10.json'), stress: sample})) {
            const path = join(temp, name + '.txt');
            cli('convert', 'json', source, 'qr-text', path);
            inputs[name] = (await readFile(path, 'utf8')).replace(/\r?\n$/, '');
        }
        const legacy = {
            normale: (await readFile(join(root, 'examples/f24-semplificato-10-qr.txt'), 'utf8')).replace(/\r?\n$/, ''),
            stress: (await readFile(join(root, 'src/test/resources/it/f24q/reference-v1-stress.txt'), 'utf8')).replace(/\r?\n$/, ''),
        };
        const scanResults = await page.evaluate(async versions => {
            const {drawQR, sampler, scanFrame, scanStill} = await import('/qr-image.mjs');
            const read = sampler();
            const cases = [
                ['normale', 'integro', 650, 0, 0, 0, 0],
                ['stress', 'integro', 620, 0, 0, 0, 0],
                ['stress', 'ridotto', 302, 0, 0, 0, 0],
                ['normale', 'inclinato', 470, 8, 0, 0, 0],
                ['stress', 'sfocato', 530, 0, 0.8, 0, 0],
                ['stress', 'luce ridotta', 530, 0, 0, 0.36, 0],
                ['stress', 'decentrato', 350, 0, 0, 0, 520],
                ['stress', 'grande al bordo destro', 1064, 0, 0, 0, 424],
                ['normale', 'grande al bordo sinistro', 1040, 0, 0, 0, -438],
            ];
            return Object.entries(versions).flatMap(([version, texts]) => cases.map(([name, condition, size, angle, blur, dim, offset]) => {
                const source = document.createElement('canvas');
                drawQR(source, texts[name]);
                const scene = document.createElement('canvas');
                scene.width = 1920;
                scene.height = 1080;
                const ctx = scene.getContext('2d');
                ctx.fillStyle = '#fff';
                ctx.fillRect(0, 0, scene.width, scene.height);
                ctx.save();
                ctx.translate(scene.width / 2 + offset, scene.height / 2);
                ctx.rotate(angle * Math.PI / 180);
                if (blur) ctx.filter = 'blur(' + blur + 'px)';
                ctx.drawImage(source, -size / 2, -size / 2, size, size);
                ctx.restore();
                if (dim) {
                    ctx.fillStyle = 'rgba(30, 25, 20, ' + dim + ')';
                    ctx.fillRect(0, 0, scene.width, scene.height);
                }
                const dimensions = [scene, scene.width, scene.height];
                // Stessi pixel e stessa decodifica jsQR, con i limiti di campionamento della rc.4.
                const oldCamera = read(...dimensions, 1050) === texts[name];
                const oldPhoto = read(...dimensions, 1500) === texts[name];
                const camera = [0, 1, 2, 3].some(attempt => scanFrame(read, ...dimensions, attempt) === texts[name]);
                const photo = scanStill(...dimensions) === texts[name];
                return {version, name, condition, oldCamera, camera, oldPhoto, photo};
            }));
        }, {v1: legacy, v2: inputs});
        console.log(JSON.stringify(scanResults));
        const legacyScans = scanResults.filter(row => row.version === 'v1');
        assert.deepEqual(scanResults.filter(row => !row.camera || !row.photo), []);
        assert.ok(legacyScans.some(row => !row.oldCamera && row.camera));
        assert.ok(legacyScans.some(row => !row.oldPhoto && row.photo));
        await page.evaluate(async () => {
            const {drawQR} = await import('/qr-image.mjs');
            const canvas = document.createElement('canvas');
            canvas.width = canvas.height = 1080;
            const context = canvas.getContext('2d');
            const buffer = document.createElement('canvas');
            const paint = () => {
                context.fillStyle = 'white';
                context.fillRect(0, 0, canvas.width, canvas.height);
                const size = Math.max(buffer.width, 288);
                const at = (canvas.width - size) / 2;
                context.drawImage(buffer, at, at, size, size);
            };
            window.showTestCode = text => { drawQR(buffer, text); paint(); };
            navigator.mediaDevices.getUserMedia = async () => {
                const stream = canvas.captureStream(8);
                window.testTrack = stream.getVideoTracks()[0];
                paint();
                return stream;
            };
        });
        const synthImage = async (text, reduced) => {
            const base64 = await page.evaluate(async ({text, reduced}) => {
                const {drawQR} = await import('/qr-image.mjs');
                const symbol = document.createElement('canvas');
                drawQR(symbol, text);
                if (!reduced) return symbol.toDataURL().split(',')[1];
                const frame = Object.assign(document.createElement('canvas'), {width: 1920, height: 1080});
                const ctx = frame.getContext('2d');
                ctx.fillStyle = '#fff';
                ctx.fillRect(0, 0, frame.width, frame.height);
                ctx.drawImage(symbol, 809, 389, 302, 302);
                return frame.toDataURL().split(',')[1];
            }, {text, reduced});
            return {name: 'stress.png', mimeType: 'image/png', buffer: Buffer.from(base64, 'base64')};
        };
        const openAcquisition = () => page.getByRole('button', {name: 'Acquisisci', exact: true}).click();
        const expectedJson = toJSON(parseJSON(await readFile(sample, 'utf8')));
        const save = async (kind, name) => {
            const [download] = await Promise.all([
                page.waitForEvent('download'), page.locator('#save-' + kind).click(),
            ]);
            const path = join(temp, name + '.' + kind);
            await download.saveAs(path);
            return path;
        };
        const review = async () => {
            await page.getByText('CRC-32C e saldo verificati.').waitFor();
            assert.equal(await page.locator('#make-qr').isDisabled(), true);
            assert.equal(await page.locator('#save-json').isDisabled(), true);
            assert.equal(await page.locator('#summary h3').filter({hasText: /^Riga /}).count(), 10);
            await page.locator('#reviewed').check();
        };
        const compareJson = async name => {
            const path = await save('json', name);
            assert.equal(toJSON(parseJSON(await readFile(path, 'utf8'))), expectedJson);
        };

        await page.evaluate(() => window.showTestCode('ESTRANEO'));
        await page.locator('#camera').click();
        await page.getByText('Ferma fotocamera').waitFor();
        await page.waitForFunction(() => document.querySelector('video').currentTime > 0);
        // Attende che il lettore elabori realmente il primo simbolo.
        await page.evaluate(() => {
            const jsQR = window.jsQR;
            window.jsQR = (...args) => {
                const result = jsQR(...args);
                if (result?.data === 'ESTRANEO') window.foreignSeen = true;
                return result;
            };
        });
        await page.waitForFunction(() => window.foreignSeen);
        assert.equal(await page.locator('video').evaluate(video => getComputedStyle(video).objectFit), 'contain');
        const invalid = await readFile(join(root, 'src/test/resources/it/f24q/invalid-v2-crc.txt'), 'utf8');
        await page.evaluate(text => window.showTestCode(text), invalid.replace(/\r?\n$/, ''));
        await page.getByText('QR F24Q non valido. La scansione continua.').waitFor();
        for (const [i, text] of [legacy.stress, inputs.stress].entries()) {
            await page.evaluate(value => window.showTestCode(value), text);
            if (i) await page.locator('#camera').click();
            await review();
            assert.equal(await page.evaluate(() => window.testTrack.readyState), 'ended');
            await compareJson('video-' + i);
            await openAcquisition();
        }

        const oversized = Buffer.from('89504e470d0a1a0a0000000d494844520000100000001000', 'hex');
        await page.locator('#photo').setInputFiles({name: 'large.png', mimeType: 'image/png', buffer: oversized});
        await page.getByText('Immagine oltre 16 megapixel o non valida').waitFor();
        for (const [i, text] of [legacy.stress, inputs.stress].entries()) {
            await page.locator('#photo').setInputFiles(await synthImage(text, i === 1));
            await review();
            await compareJson('immagine-' + i);
            if (i) {
                const xml = await save('xml', 'da-qr');
                cli('compare', 'json', sample, 'xml', xml);
            }
            await openAcquisition();
        }

        const image = join(temp, 'java.png');
        const javaXml = join(temp, 'java.xml');
        cli('convert', 'json', sample, 'qr-png', image);
        cli('convert', 'json', sample, 'xml', javaXml);
        await page.locator('#photo').setInputFiles(image);
        await review();
        await compareJson('immagine-java');
        await page.locator('#make-qr').click();
        const png = await Promise.all([page.waitForEvent('download'), page.locator('#save-qr').click()]).then(x => x[0]);
        await png.saveAs(join(temp, 'js.png'));
        cli('compare', 'json', sample, 'qr-png', join(temp, 'js.png'));
        const wire = await Promise.all([page.waitForEvent('download'), page.locator('#save-text').click()]).then(x => x[0]);
        await wire.saveAs(join(temp, 'js.txt'));
        cli('compare', 'json', sample, 'qr-text', join(temp, 'js.txt'));

        await page.getByRole('button', {name: 'Acquisisci', exact: true}).click();
        assert.equal(await page.locator('#capture').getAttribute('capture'), 'environment');
        await page.locator('#capture').setInputFiles(image);
        await page.getByText('CRC-32C e saldo verificati.').waitFor();

        await page.getByRole('button', {name: 'Acquisisci', exact: true}).click();
        await page.locator('#data-file').setInputFiles(javaXml);
        await page.getByText('Struttura e saldo verificati.').waitFor();
        assert.equal(await page.locator('#save-xml').isDisabled(), true);
        await page.locator('#reviewed').check();
        for (const kind of ['xml', 'json']) {
            const download = await Promise.all([page.waitForEvent('download'), page.locator('#save-' + kind).click()]).then(x => x[0]);
            const path = join(temp, 'js.' + kind);
            await download.saveAs(path);
            cli('compare', 'json', sample, kind, path);
            if (kind === 'json') assert.equal(toJSON(parseJSON(await readFile(path, 'utf8'))),
                toJSON(parseJSON(await readFile(sample, 'utf8'))));
        }

        const exact = await page.evaluate(async xml => {
            const f = await import('/protocol.mjs');
            const doc = f.parseXML(xml);
            doc.righe = [{sezione: 'ER', codiceTributo: '0001', annoRiferimento: '0000', ravv: false,
                detrazioneCentesimi: 0n, debitoCentesimi: 9223372036854775807n}];
            doc.saldoFinaleCentesimi = 9223372036854775807n;
            doc.provenienza.nota = 'Spazi  accènti 😀 \uffff';
            const result = await f.decodeQR(await f.encodeQR(f.parseXML(f.toXML(doc))));
            let hostile = false;
            let unknown = false;
            try { f.parseXML(xml.replace('<f24q', '<!DOCTYPE f24q SYSTEM "https://invalid.test/test"><f24q')); }
            catch { hostile = true; }
            try { f.parseXML(xml.replace('</f24q>', '<iban>0</iban></f24q>')); }
            catch { unknown = true; }
            return {json: f.toJSON(result), hostile, unknown};
        }, await readFile(javaXml, 'utf8'));
        assert.equal(exact.hostile && exact.unknown, true);
        const document = parseJSON(exact.json);
        assert.equal(document.saldoFinaleCentesimi, 9223372036854775807n);
        assert.equal(document.righe[0].annoRiferimento, '0000');
        assert.equal(document.righe[0].ravv, false);
        assert.equal(document.provenienza.nota, 'Spazi  accènti 😀 \uffff');
        const input = join(temp, 'exact.json');
        await writeFile(input, exact.json);
        cli('validate', 'json', input);

        await page.getByRole('button', {name: 'Compila', exact: true}).click();
        await page.locator('[data-field="codiceFiscale"]').first().fill('99999990585');
        await page.locator('[data-field="sezione"]').first().selectOption('ER');
        await page.locator('[data-field="codiceTributo"]').first().fill('4001');
        await page.locator('[data-field="debitoCentesimi"]').first().fill('90071992547409,93');
        await page.getByRole('button', {name: 'Rivedi documento'}).click();
        await page.getByText('90071992547409,93 €', {exact: true}).first().waitFor();
        assert.equal(await page.locator('#save-json').isDisabled(), true);
        await page.locator('#edit').click();
        const amount = page.locator('[data-field="debitoCentesimi"]').first();
        assert.equal(await amount.inputValue(), '90071992547409,93');
        for (const invalid of ['1,001', '1.000', '1e3', '92233720368547758,08']) {
            await amount.fill(invalid);
            await page.getByRole('button', {name: 'Rivedi documento'}).click();
            assert.ok(await page.locator('#status[data-error]').isVisible());
        }
        await amount.fill('0,1');
        await page.getByRole('button', {name: 'Rivedi documento'}).click();
        await page.getByText('0,10 €', {exact: true}).first().waitFor();
        assert.deepEqual(remote, []);
        assert.deepEqual(errors, []);
        assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
    } finally {
        await browser?.close();
        server.close();
        await rm(temp, {recursive: true, force: true});
    }
});
