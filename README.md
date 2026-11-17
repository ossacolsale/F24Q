# F24Q

PoC Python **offline e sperimentale** per studiare QR autonomi associati al modello
F24 semplificato. Non è uno standard AdE, ABI o CBI e non esegue pagamenti.

## Stato e perimetro

Implementate le **fasi 0 e 1** richieste dal primo gate del piano:

- ricognizione delle fonti e classificazione delle lacune;
- 108 campioni sintetici con 1/2/5/10 righe, ER/RG/EL, crediti, saldi zero,
  identificativi opzionali, zeri iniziali, Unicode e importi grandi;
- confronto empirico tra JSON nominativo e JSON posizionale, Base45 e CRC-32C,
  QR Model 2 L/M/Q/H, quiet zone e misure a 0,30/0,35/0,40 mm;
- analisi raster della prima pagina dei due esemplari PDF, entrambe le copie,
  heatmap, candidati e report collisioni;
- prove software di lettura a 300/600 dpi nominali con degradazioni riproducibili.

**Decisione iniziale: annex** per il futuro generatore PDF. La CLI misura e decide;
non compila il modello, non produce un allegato di pagamento e non abilita overlay.
Il prefisso di misura `F24QP0:` è distinto da `F24Q1:`: il protocollo v1 non è ancora
definito. Il JSON posizionale è un candidato preliminare, non il protocollo binario
compatto previsto dalla fase 2.

Su richiesta successiva è stata prodotta una
[demo PDF con QR integrati](output/pdf/f24-semplificato-demo-qr-integrati.pdf):
una riga sintetica, due QR da 14,7 mm nel bianco fra logo e delega, senza collisioni.
Utilizza un profilo binario dimostrativo `P0B`, distinto dagli array del benchmark.
Lettura verificata sui raster PDF a 300/600 dpi; non ancora su carta o telefoni.
Questo risultato corregge il limite del campionamento iniziale e non dimostra
che dieci righe entrino nello stesso spazio. [Dettagli](docs/placement-report.md).

Lo [studio successivo sui tre QR](docs/three-qr-study.md) include una
[demo con dieci righe piene e identificativo operazione](output/pdf/three-qr/f24-10-righe-3-qr-demo.pdf).
Tre QR da 12,3 mm entrano senza collisioni su entrambe le copie e vengono letti
nei raster a 300/600 dpi, usando però moduli sperimentali da 0,189 mm: il criterio
iniziale di 0,30 mm non è soddisfatto e manca la prova fisica di stampa/scansione.
La prova fisica successivamente riferita dall'utente ha rilevato una lettura non
affidabile dei QR da 12,3 mm; quella demo non è una soluzione raccomandata.
Il candidato binario C0 e i frammenti M0 preservano i dati e sono separati dal
futuro protocollo v1. Riproduzione: `.venv/bin/python scripts/study_three_qr.py`.

## Nuovo collaudo fisico: uno/due QR e compressione

Eseguire `.venv/bin/python scripts/print_trial.py`: ricerca l'intera prima copia,
con margini 5/7/10 mm e campi compilabili protetti, confronta C0 e zlib Z0,
uno/due QR M/Q e moduli 0,30/0,35/0,40 mm; valuta anche rMQR, Data Matrix rettangolare
e PDF417. C0/M0 rimangono compatibili; D0 gestisce esattamente due frammenti.

I cinque PDF sono in `out/print-trial/`. **Provare prima `05-comparison-sheet.pdf`,
QR singolo a destra (modulo 0,40 mm)**: un solo codice e moduli più grandi rendono
il primo confronto più semplice. Stampare al 100% e misurare il segmento da 100 mm.
Le istruzioni, il CSV per gli esiti reali e la verifica locale delle stringhe sono
in [docs/print-trial.md](docs/print-trial.md).

Il caso a dieci righe diversificate e quello esteso **non entrano nel modello**
rispettando questi vincoli, anche con compressione e due QR. I PDF 01–04 adottano
quindi allegati espliciti, senza fingere un overlay riuscito. La seconda copia
del modello resta inalterata. Risultati e limiti in
[docs/qr-layout-optimization.md](docs/qr-layout-optimization.md).
La nuova leggibilità fisica resta da provare dall'utente; i controlli software
non la certificano. Nessun lettore mobile o nuovo modello di pagamento implementato.

## Installazione

Richiede Python 3.12+ e Poppler (`pdftoppm`, `pdftotext`, `pdfinfo`). Su Debian/Ubuntu:

```bash
sudo apt-get install poppler-utils
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements-dev.lock
.venv/bin/python -m pip install --no-deps -e .
```

In alternativa, per risolvere le versioni compatibili indicate nel progetto:

```bash
.venv/bin/python -m pip install -e '.[dev]'
```

L'installazione può richiedere rete; tutti i comandi applicativi seguenti lavorano
su file locali senza richieste HTTP.

## Riproduzione

```bash
.venv/bin/f24q fixtures --output fixtures/synthetic/cases.json
.venv/bin/f24q benchmark --fixtures fixtures/synthetic/cases.json \
  --output out/benchmark.csv --scan-output out/scans.csv
.venv/bin/f24q analyze-pdf \
  fixtures/templates/f24-semplificato-identificativo-esemplare.pdf \
  --output out/identificativo
.venv/bin/python scripts/reproduce.py --output out/reproduced
.venv/bin/pytest -q
.venv/bin/ruff check .
```

Il comando `reproduce.py` ricrea corpus, benchmark, scansioni, fixture geometrica
non ufficiale e report dei PDF locali. Non riscarica fonti né modifica gli input.
I risultati della sessione iniziale sono in [`reports/`](reports/); i nuovi output
sono ignorati da Git sotto `out/`.

## Documentazione

- [Fonti e versioni](docs/sources.md)
- [Lacune e gate successivi](docs/regulatory-gaps.md)
- [Geometria e decisione di posizionamento](docs/placement-report.md)
- [Benchmark, serializzazioni e limiti delle prove](docs/benchmark.md)
- [Sicurezza e interoperabilità](docs/interoperability.md)
- [Licenze delle dipendenze](docs/dependencies.md)
- [Verifiche eseguite e non eseguite](docs/validation.md)

Il piano originale è conservato come specifica delle fasi successive, ancora da
realizzare. Non sono disponibili i comandi `validate`, `encode`, `decode`, `render`
o `export` della CLI finale ipotizzata nel piano. Non sono implementati XSD/XML,
validazione fiscale, adapter AdE/CBI, lettore mobile/web o trasmissione.
