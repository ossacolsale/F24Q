// Esegue la pagina pubblicata e verificata in jsdom, senza caricare risorse esterne.
const { createHash } = require('node:crypto');
const { readFileSync, writeFileSync } = require('node:fs');
const { join, resolve } = require('node:path');

async function main() {
    if (process.argv.length !== 3) throw new Error('Uso: node scripts/reproduce-tal.cjs <corpus-locale>');
    const directory = resolve(process.argv[2]);
    const { JSDOM } = require(require.resolve('jsdom', { paths: [directory] }));
    const source = require('../docs/external-corpus.json').fonti.find(entry => entry.file === 'tal-source.html');
    const html = readFileSync(join(directory, source.file));
    if (createHash('sha256').update(html).digest('hex') !== source.sha256) {
        throw new Error('Il sorgente Tax Automation Lab differisce dalla revisione verificata');
    }
    process.env.TZ = 'Europe/Rome';
    const dom = new JSDOM(html.toString('utf8'), {
        url: 'https://f24.invalid/',
        runScripts: 'dangerously',
        pretendToBeVisual: true,
        beforeParse(window) {
            window.scrollTo = () => {};
            window.TextEncoder = TextEncoder;
            window.TextDecoder = TextDecoder;
        }
    });
    const window = dom.window;
    try {
        if (window.document.readyState !== 'complete') {
            await new Promise(done => window.addEventListener('load', done, { once: true }));
        }
        const artifacts = window.eval(`
            Date = class extends Date {
                constructor(...args) { super(...(args.length ? args : ['2026-11-24T10:00:00+01:00'])); }
                static now() { return +new Date(); }
            };
            loadDemoData();
            function samplePdf(group) {
                const pdf = pdfDocForGroup(group);
                pdf.setFileId('00000000000000000000000000000000');
                return new Uint8Array(pdf.output('arraybuffer'));
            }
            const samples = groupF24().map((g, i) => ['tal-demo-' + i + '.pdf', samplePdf(g)]);
            samples.push(['tal-demo.json', JSON.stringify({
                saldi: groupF24().map(g => g.balanceCents),
                impedimenti: validateTelematic('direct')
            }, null, 2) + '\\n']);

            // Il demo originario non contiene IBAN. Il prefisso di banca e sportello è tutto a zero.
            state.clients.forEach(c => { c.iban = 'IT83A0000000000000000000000'; });
            generateTelematicFiles('direct').forEach((f, i) => samples.push(['tal-direct-' + i + '.txt', f.content]));
            state.telematic = {...teleProviderFromClient(state.clients[0]), debitMode: 'E', conventionConfirmed: true};
            samples.push(['tal-inter.txt', generateTelematicFiles('intermediary')[0].content]);

            state.clients.forEach(c => { c.iban = ''; });
            const client = state.clients[1];
            state.rows = state.rows.filter(r => r.clientId === client.id);
            state.rows.forEach(r => { r.flow = 'Misto'; r.flowDesc = 'Misto'; });
            state.rows.push(upgradeRow({...state.rows[0], section: 'Regioni', taxCode: '3802',
                officeCode: '01', period: '0101', debit: 37.42}));
            Object.assign(state.rows.find(r => r.taxCode === '3918'), {
                ravvedimento: true, immobiliVariati: true, saldo: true, operationId: '000000000000000032'
            });
            Object.assign(client, {name: 'SINTETICO', cf: 'SNTSMP80A42H501J', surname: 'SINTETICO',
                firstName: 'ESEMPIO', birthDate: '1980-01-02', birthCity: 'ROMA', birthProvince: 'RM', sex: 'F'});
            touchState();
            samples.push(['tal-mixed.pdf', samplePdf(groupF24()[0])]);
            samples;
        `);
        for (const [name, data] of artifacts) {
            writeFileSync(join(directory, name), data);
            console.log(createHash('sha256').update(data).digest('hex') + '  ' + name);
        }
    } finally {
        window.close();
    }
}

main().catch(error => { console.error(error.message); process.exitCode = 1; });
