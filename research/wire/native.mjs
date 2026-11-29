import {readFile, readdir, writeFile} from 'node:fs/promises';
import {join, resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
import {createRequire} from 'node:module';

const [mode, dir, baseline] = process.argv.slice(2);
const require = createRequire(import.meta.url);
const read = file => readFile(join(dir, file), 'utf8');
const save = (file, value) => writeFile(join(dir, file), JSON.stringify(value, null, 2) + '\n');
if (mode === 'baseline') {
    const corpus = Object.fromEntries(await Promise.all((await readdir(join(dir, 'cases'))).sort()
        .map(async file => [file.replace(/\.json$/, ''), await read(join('cases', file))])));

    async function measure({corpus, url}) {
        const codec = await import(url);
        const times = values => {
            values.sort((a, b) => a - b);
            return [values[3], values[6], values[6]];
        };
        const cases = [];
        for (const [name, input] of Object.entries(corpus)) {
            const doc = codec.parseJSON(input);
            let text;
            try {
                text = await codec.encodeQR(doc);
            } catch (error) {
                if (!/limite|capienza/i.test(error.message)) throw error;
                cases.push({case: name, oversize: true});
                continue;
            }
            const enc = [], dec = [];
            for (let i = 0; i < 7; i++) {
                let start = performance.now();
                await codec.encodeQR(doc);
                enc.push(performance.now() - start);
                start = performance.now();
                const decoded = await codec.decodeQR(text);
                dec.push(performance.now() - start);
                if (codec.toJSON(doc) !== codec.toJSON(decoded)) throw new Error('Round-trip ' + name);
            }
            cases.push({case: name, text, encode_ms: times(enc), decode_ms: times(dec)});
        }
        return cases;
    }

    if (!baseline) throw new Error('Indicare il file protocol.mjs della baseline');
    const sourcePath = resolve(baseline);
    await save('baseline-node.json', {runtime: process.version,
        cases: await measure({corpus, url: pathToFileURL(sourcePath).href})});
    const {firefox} = require('../../web/node_modules/playwright');
    const browser = await firefox.launch({executablePath: process.env.F24Q_FIREFOX});
    try {
        const page = await browser.newPage();
        const source = await readFile(sourcePath, 'utf8');
        await page.route('http://f24q.test/**', route => route.request().url().endsWith('/protocol.mjs')
            ? route.fulfill({contentType: 'text/javascript', body: source})
            : route.fulfill({contentType: 'text/html', body: '<!doctype html><title>F24Q benchmark</title>'}));
        await page.goto('http://f24q.test/');
        const cases = await page.evaluate(measure, {corpus, url: '/protocol.mjs'});
        await save('baseline-firefox.json', {runtime: browser.version(), cases});
    } finally {
        await browser.close();
    }
} else if (mode === 'optical') {
    const jsQR = require('../../web/vendor/jsQR.js');
    const results = [];
    for (const scene of JSON.parse(await read('scenes.json'))) {
        const grayscale = await readFile(join(dir, scene.file));
        const rgba = new Uint8ClampedArray(grayscale.length * 4);
        for (let i = 0; i < grayscale.length; i++) {
            const at = i * 4;
            rgba[at] = rgba[at + 1] = rgba[at + 2] = grayscale[i];
            rgba[at + 3] = 255;
        }
        const start = performance.now();
        const text = jsQR(rgba, scene.side, scene.side, {inversionAttempts: 'dontInvert'})?.data;
        results.push({file: scene.file, matched: text === scene.text, decode_ms: performance.now() - start});
    }
    await save('optical-jsqr.json', results);
} else throw new Error('Atteso baseline oppure optical');
