// Confronta il lettore web su fotogrammi sintetici. Playwright serve solo allo studio.
import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {mkdir, readFile, writeFile} from 'node:fs/promises';
import {createRequire} from 'node:module';
import {join, resolve, sep} from 'node:path';
import {fileURLToPath} from 'node:url';
import {decodeQR, parseJSON, toJSON} from '../../web/protocol.mjs';

const [mode, output, jarPath, beforePath, finalistsPath] = process.argv.slice(2);
if (!['tune', 'curve', 'formats', 'profile'].includes(mode) || !beforePath || (mode === 'formats' && !finalistsPath)) {
    throw Error('Uso: node acquisition.mjs tune|curve|formats|profile output jar qr-image-baseline.mjs [finalists.json]');
}
const require = createRequire(import.meta.url);
const {firefox} = require('../../web/node_modules/playwright');
const root = fileURLToPath(new URL('../../', import.meta.url));
const web = join(root, 'web');
const dir = resolve(output);
const jar = resolve(jarPath);
const vectors = 'src/test/resources/it/f24q/';
const corpus = {
    imu: ['examples/f24-semplificato.json', vectors + 'reference-v1.txt', 'imu-1'],
    normale: ['examples/f24-semplificato-10.json', 'examples/f24-semplificato-10-qr.txt', 'misto-10'],
    stress: [vectors + 'stress.json', vectors + 'reference-v1-stress.txt', 'stress-storico'],
};
const load = path => readFile(join(root, path), 'utf8');
const save = (name, value) => writeFile(join(dir, name), JSON.stringify(value, null, 2) + '\n');
const noLine = text => text.replace(/\r?\n$/, '');
const profiles = ['centro', 'subpixel', 'decentrato', 'sfocatura', 'luce-rumore', 'jpeg', 'prospettiva'];
const cases = {};
await mkdir(dir);
for (const [name, [source, legacy]] of Object.entries(corpus)) {
    const file = join(dir, name + '-v2.txt');
    execFileSync('java', ['-jar', jar, 'convert', 'json', join(root, source), 'qr-text', file]);
    const expected = toJSON(parseJSON(await load(source)));
    const texts = {v1: noLine(await load(legacy)), v2: noLine(await readFile(file, 'utf8'))};
    for (const text of Object.values(texts)) assert.equal(toJSON(await decodeQR(text)), expected);
    cases[name] = {expected, texts};
}

const plans = [];
const renders = [];
function list(group, name, wire, encoder, level, sizes, conditions, options = {}) {
    if (process.env.F24Q_OPTICAL_CONDITION) {
        conditions = conditions.filter(name => name === process.env.F24Q_OPTICAL_CONDITION);
        if (!conditions.length) return;
    }
    if (process.env.F24Q_OPTICAL_SIZE_MIN) {
        sizes = sizes.filter(size => size >= Number(process.env.F24Q_OPTICAL_SIZE_MIN));
        if (!sizes.length) return;
    }
    const {mask, fixedModules = false, zxing = false, text = cases[name].texts[wire]} = options;
    const id = [group, name, wire, encoder, level, mask ?? 'auto'].join('-');
    if (encoder === 'java') renders.push({text, level, mask, file: id + '.png'});
    plans.push({id, group, name, wire, encoder, level, mask, sizes, conditions, text, fixedModules, zxing});
}
if (mode === 'profile') {
    list(mode, 'stress', 'v2', 'browser', 'M', [], []);
} else if (mode !== 'formats') {
    for (const wire of ['v1', 'v2']) for (const encoder of ['browser', 'java']) {
        const tuning = mode === 'tune';
        list(mode, 'stress', wire, encoder, 'M',
            tuning ? [278, 302, 326, 400] : [250, 275, 290, 302, 310, 325, 350, 385, 430, 500, 650, 800],
            tuning ? ['centro', 'subpixel', 'decentrato', 'jpeg'] : profiles, {zxing: !tuning});
    }
} else {
    const finalists = JSON.parse(await readFile(finalistsPath, 'utf8'));
    for (const [name, [,, reference]] of Object.entries(corpus)) {
        // In questo pannello i simboli sono codificati in ZXing e condividono le stesse condizioni.
        for (const fixedModules of [false, true]) for (const level of ['L', 'M', 'Q', 'H']) {
            const text = cases[name].texts.v2;
            if (level === 'H' && text.length > 1852) continue;
            list(fixedModules ? 'modulo' : 'superficie', name, 'v2', 'java', level,
                name === 'imu' ? [165] : name === 'normale' ? [190] : [302, 430, 530],
                ['centro', 'decentrato', 'sfocatura', 'luce-rumore', 'jpeg', 'prospettiva'],
                {fixedModules, zxing: true});
        }
        for (const [wire, candidate] of [['zlib', 'cbor-numerico+zlib-9'], ['brotli', 'cbor-numerico+brotli-11']]) {
            // I candidati sperimentali usano lo stesso prefisso LAB00 e lo stesso documento sorgente.
            for (let mask = 0; mask < 8; mask++) {
                list('codec', name, wire, 'java', 'M', name === 'stress' ? [302, 350] : [150, 190],
                    ['centro', 'subpixel', 'sfocatura', 'jpeg', 'prospettiva'],
                    {mask, zxing: true, text: finalists[reference][candidate]});
            }
        }
    }
}
const bench = (command, file) => JSON.parse(execFileSync('java', [
    '-cp', jar, join(root, 'research/wire/Bench.java'), command, join(dir, file),
], {encoding: 'utf8', maxBuffer: 10_000_000}));
await save('render.json', renders);
const javaSymbols = Object.fromEntries(bench('render', 'render.json').map(row => [row.file, row]));

const rawVendor = await readFile(join(web, 'vendor/jsQR.js'), 'utf8');
const tracedVendor = Object.entries({
    'var locations = locator_1.locate(matrix);': 'globalThis.opticalTrace?.push({grid: locations?.map(p => p.dimension)});',
    'var version = readVersion(matrix);': 'globalThis.opticalTrace?.push({version: version?.versionNumber});',
    'var formatInfo = readFormatInformation(matrix);': 'globalThis.opticalTrace?.push({format: !!formatInfo});',
    'if (!correctedBytes) {': 'globalThis.opticalTrace?.push({rs: !!correctedBytes});',
}).reduce((value, [line, trace]) => {
    assert.ok(value.includes(line));
    return line.startsWith('if') ? value.replace(line, trace + line) : value.replace(line, line + trace);
}, rawVendor);
const browser = await firefox.launch({executablePath: process.env.F24Q_FIREFOX});
try {
    const page = await browser.newPage();
    const origin = 'http://f24q.test';
    const before = await readFile(beforePath, 'utf8');
    await page.route(origin + '/**', async route => {
        const name = new URL(route.request().url()).pathname;
        if (name === '/') return route.fulfill({contentType: 'text/html',
            body: '<!doctype html><script src="/vendor/jsQR.js"></script>'});
        if (name === '/before.mjs') return route.fulfill({contentType: 'text/javascript', body: before});
        if (name === '/trace.js') return route.fulfill({contentType: 'text/javascript', body: tracedVendor});
        if (name.startsWith('/symbol/')) return route.fulfill(
            {contentType: 'image/png', path: join(dir, name.slice('/symbol/'.length))});
        const file = resolve(web, '.' + name);
        if (!file.startsWith(web + sep)) throw Error('Risorsa fuori dal benchmark');
        await route.fulfill({contentType: 'text/javascript', path: file});
    });
    await page.goto(origin);
    await page.exposeFunction('saveScene', async (name, data) =>
        writeFile(join(dir, name), Buffer.from(data.slice(data.indexOf(',') + 1), 'base64')));
    if (mode === 'profile') await page.exposeFunction('browserRssKiB', () => {
        if (process.platform !== 'linux') return null;
        const rows = execFileSync('ps', ['-e', '-o', 'pid=,ppid=,rss='], {encoding: 'utf8'})
            .trim().split('\n').map(line => line.trim().split(/\s+/).map(Number));
        const family = new Set([process.pid]);
        let size;
        do {
            size = family.size;
            for (const [pid, parent] of rows) if (family.has(parent)) family.add(pid);
        } while (family.size !== size);
        return rows.filter(([pid]) => pid !== process.pid && family.has(pid))
            .reduce((total, [,, rss]) => total + rss, 0);
    });
    const rows = [];
    const zxingScenes = [];
    let diagnostics, longRun;
    for (const plan of plans) {
        const result = await page.evaluate(run, {plan, mode, expected: cases[plan.name].expected,
            java: javaSymbols[plan.id + '.png']});
        rows.push(...result.rows);
        zxingScenes.push(...result.zxingScenes);
        diagnostics ??= result.diagnostics;
        longRun ??= result.longRun;
        console.log(plan.id, result.rows.length);
    }
    if (zxingScenes.length) {
        await save('zxing-scenes.json', zxingScenes);
        await save('zxing.json', bench('read-png', 'zxing-scenes.json'));
    }
    await save(mode + '.json', {browser: browser.version(), node: process.version,
        frame: mode === 'formats' ? [1000, 760] : [1920, 1080],
        nativeBarcodeDetector: await page.evaluate(() => typeof globalThis.BarcodeDetector),
        diagnostics, longRun, rows});
} finally {
    await browser.close();
}

async function run({plan, mode, expected, java}) {
    const before = await import('/before.mjs');
    const after = await import('/qr-image.mjs');
    const codec = await import('/protocol.mjs');
    const [width, height] = mode === 'formats' ? [1000, 760] : [1920, 1080];
    const canvas = (w, h) => Object.assign(document.createElement('canvas'), {width: w, height: h});
    let source = canvas(1, 1);
    if (plan.encoder === 'java') {
        source = new Image();
        source.src = '/symbol/' + java.file;
        await source.decode();
    } else {
        after.drawQR(source, plan.text);
    }
    const version = (source.width / 6 - 25) / 4;
    const paint = canvas(width, height);
    const ctx = paint.getContext('2d', {willReadFrequently: true});
    const oldCamera = before.sampler();
    const newCamera = after.sampler();
    const tuned = canvas(1, 1);
    const tc = tuned.getContext('2d', {willReadFrequently: true});
    const actualJsQR = globalThis.jsQR;
    const zxingScenes = [];
    const rows = [];
    let diagnostics, longRun;
    let frames;
    const timedQR = (...args) => {
        const start = performance.now();
        const result = actualJsQR(...args);
        frames.push({width: args[1], height: args[2], ms: performance.now() - start});
        return result;
    };
    function raster(size, condition) {
        ctx.fillStyle = '#fff';
        ctx.fillRect(0, 0, width, height);
        ctx.save();
        const shifted = condition === 'decentrato';
        ctx.translate(width / 2 + (shifted ? (mode === 'formats' ? 265 : 520) : 0) + (condition === 'subpixel' ? .43 : 0),
            height / 2 + (shifted ? (mode === 'formats' ? 70 : 100) : 0) - (condition === 'subpixel' ? .31 : 0));
        if (condition === 'sfocatura') ctx.filter = 'blur(0.85px)';
        if (condition === 'prospettiva') {
            const warped = canvas(size, size);
            const projection = warped.getContext('2d');
            projection.fillStyle = '#fff';
            projection.fillRect(0, 0, size, size);
            for (let y = 0; y < size; y++) {
                const t = y / size;
                const next = (y + 1) / size;
                const from = source.height * t / (.88 + .12 * t);
                const to = source.height * next / (.88 + .12 * next);
                projection.drawImage(source, 0, from, source.width, to - from,
                    size * .07 * (1 - t), y, size * (.88 + .12 * t), 1);
            }
            ctx.rotate(8 * Math.PI / 180);
            ctx.drawImage(warped, -size / 2, -size / 2);
        } else {
            ctx.drawImage(source, -size / 2, -size / 2, size, size);
        }
        ctx.restore();
        if (condition === 'luce-rumore') {
            const x = Math.floor((width - size) / 2) - 2;
            const y = Math.floor((height - size) / 2) - 2;
            const region = ctx.getImageData(x, y, size + 4, size + 4);
            let seed = 240129;
            for (let i = 0; i < region.data.length; i += 4) {
                seed ^= seed << 13;
                seed ^= seed >>> 17;
                seed ^= seed << 5;
                const luma = Math.floor(103 + region.data[i] * .32 + (seed & 31) - 16);
                region.data[i] = region.data[i + 1] = region.data[i + 2] = luma;
            }
            ctx.putImageData(region, x, y);
        }
    }
    function center(frame, fraction, target, method, upscale = false) {
        const side = Math.floor(height * fraction);
        const size = upscale ? target : Math.min(side, target);
        tuned.width = tuned.height = size;
        tc.imageSmoothingEnabled = method !== 'nearest';
        if (method === 'contrast') tc.filter = 'contrast(175%)';
        tc.drawImage(frame, (width - side) / 2, (height - side) / 2, side, side, 0, 0, size, size);
        if (method === 'adaptive' || method === 'sharpen') {
            const pixels = tc.getImageData(0, 0, size, size);
            const blurred = canvas(size, size);
            const bc = blurred.getContext('2d', {willReadFrequently: true});
            bc.filter = 'blur(3px)';
            bc.drawImage(tuned, 0, 0);
            const smoothing = bc.getImageData(0, 0, size, size).data;
            for (let i = 0; i < pixels.data.length; i += 4) {
                const gray = pixels.data[i];
                const local = smoothing[i];
                const value = method === 'adaptive' ? (gray < local - 9 ? 0 : 255) : gray + .65 * (gray - local);
                pixels.data[i] = pixels.data[i + 1] = pixels.data[i + 2] = value;
            }
            tc.putImageData(pixels, 0, 0);
        }
        return after.fromPixels(tuned);
    }
    async function measure(label, runScan) {
        frames = [];
        const start = performance.now();
        const text = runScan();
        const ms = performance.now() - start;
        const matched = text === plan.text;
        const decoded = matched && plan.wire.startsWith('v') && codec.toJSON(await codec.decodeQR(text, false)) === expected;
        if (matched && plan.wire.startsWith('v') && !decoded) throw Error('Delega differente');
        return [label, {matched, decoded, ms, frames}];
    }
    try {
        globalThis.jsQR = timedQR;
        const original = render => [0, 1, 3].map(attempt => () => before.scanFrame(oldCamera, render, width, height, attempt));
        const current = render => [0, 1, 2, 3].map(attempt => () => after.scanFrame(newCamera, render, width, height, attempt));
        const sequential = steps => {
            for (const step of steps) {
                const text = step();
                if (text) return text;
            }
            return null;
        };
        for (const initialSize of plan.sizes) for (const condition of plan.conditions) {
            const baselineModules = {imu: 65, normale: 69, stress: 145}[plan.name];
            const size = plan.fixedModules ? Math.round(initialSize * (source.width / 6) / baselineModules) : initialSize;
            raster(size, condition);
            let frame = paint;
            if (condition === 'jpeg') {
                const jpeg = await new Promise(resolve => paint.toBlob(resolve, 'image/jpeg', .20));
                frame = await createImageBitmap(jpeg);
            }
            const checks = [];
            try {
                if (mode === 'tune') {
                    checks.push(['prima', () => sequential(original(frame))]);
                    for (const [fraction, target, method, upscale] of [
                        [.5, 480, 'linear'], [.5, 480, 'nearest'], [.5, 480, 'contrast'],
                        [.5, 480, 'adaptive'], [.5, 480, 'sharpen'], [.66, 540, 'linear'],
                        [.78, 1200, 'linear', true], [.78, 1200, 'nearest', true], [.5, 540, 'linear'],
                        [.63, 480, 'linear'], [.5, 960, 'nearest', true],
                    ]) checks.push([[fraction, target, method].join('/'), () => center(frame, fraction, target, method, upscale)]);
                    checks.push(['nativo', () => oldCamera(frame, width, height, 1920)]);
                } else if (mode === 'curve') {
                    checks.push(['prima', () => sequential(original(frame))], ['dopo', () => sequential(current(frame))]);
                    if ([302, 385, 650].includes(size) && ['centro', 'decentrato', 'jpeg'].includes(condition)) {
                        checks.push(['foto-prima', () => before.scanStill(frame, width, height)],
                            ['foto-dopo', () => after.scanStill(frame, width, height)]);
                    }
                } else {
                    checks.push(['jsqr', () => newCamera(frame, width, height, 1050)]);
                }
                const methods = {};
                for (const [label, scan] of checks) {
                    const [, measured] = await measure(label, scan);
                    methods[label] = measured;
                }
                let zxingFile;
                const compareZxing = mode === 'formats'
                    ? (plan.group !== 'codec' || (initialSize === plan.sizes[0] && ['jpeg', 'prospettiva'].includes(condition)))
                    : ([302, 350, 650].includes(size) && condition !== 'centro');
                if (plan.zxing && compareZxing) {
                    zxingFile = [plan.id, size, condition].join('-') + '.png';
                    const captured = canvas(width, height);
                    captured.getContext('2d').drawImage(frame, 0, 0);
                    await globalThis.saveScene(zxingFile, captured.toDataURL());
                    zxingScenes.push({file: zxingFile, text: plan.text});
                }
                rows.push({group: plan.group, name: plan.name, wire: plan.wire, encoder: plan.encoder, version,
                    mask: java?.mask, level: plan.level, size, condition, methods, zxingFile});
            } finally {
                if (frame !== paint) frame.close();
            }
        }
        if (plan.name === 'stress' && plan.wire === 'v2' && plan.encoder === 'browser') {
            if (mode === 'tune') {
                const script = document.createElement('script');
                script.src = '/trace.js';
                await new Promise((resolve, reject) => {
                    script.onload = resolve;
                    script.onerror = reject;
                    document.head.append(script);
                });
                raster(302, 'centro');
                diagnostics = {};
                for (const [label, scan] of [
                    ['intero1050', () => oldCamera(paint, width, height, 1050)],
                    ['intero1500', () => oldCamera(paint, width, height, 1500)],
                    ['intero1800', () => oldCamera(paint, width, height, 1800)],
                    ['nativo', () => oldCamera(paint, width, height, 1920)],
                    ['centro78', () => oldCamera(paint, width, height, 1150, true)],
                    ['centro50', () => center(paint, .5, 480, 'linear')],
                ]) {
                    globalThis.opticalTrace = [];
                    const matched = scan() === plan.text;
                    diagnostics[label] = {matched, trace: globalThis.opticalTrace};
                }
                globalThis.opticalTrace = null;
            } else if (mode === 'profile') {
                raster(250, 'decentrato');
                longRun = {};
                const input = [paint, width, height];
                for (const [label, module, read] of [['prima', before, oldCamera], ['dopo', after, newCamera]]) {
                    const attempts = [], rssKiB = [], eventGapsMs = [];
                    let tick = performance.now();
                    const pulse = setInterval(() => {
                        const now = performance.now();
                        eventGapsMs.push(now - tick);
                        tick = now;
                    }, 50);
                    const start = performance.now();
                    try {
                        for (let attempt = 0; attempt < 48; attempt++) {
                            if (attempt % 12 === 0) rssKiB.push(await globalThis.browserRssKiB());
                            const [, measured] = await measure(label, () => module.scanFrame(read, ...input, attempt));
                            attempts.push(measured);
                            const delay = (attempt + 1) % 4 === 0 ? 360 : 210;
                            await new Promise(resolve => setTimeout(resolve, delay));
                        }
                        rssKiB.push(await globalThis.browserRssKiB());
                    } finally {
                        clearInterval(pulse);
                    }
                    longRun[label] = {attempts, rssKiB, eventGapsMs, elapsedMs: performance.now() - start};
                }
            }
        }
    } finally {
        globalThis.jsQR = actualJsQR;
    }
    return {rows, zxingScenes, diagnostics, longRun};
}
