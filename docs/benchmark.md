# Benchmark preliminare P0

Misure del 17 novembre 2026. Dati grezzi: [`benchmark.csv`](../reports/benchmark.csv)
e [`scans.csv`](../reports/scans.csv). Ambiente: [`environment.json`](../reports/environment.json).

## Metodo riproducibile

108 casi: 3 profili × 4 cardinalità (1/2/5/10 righe) × 9 varianti. Il profilo
`massimo` è uno **stress sintetico**, non il limite massimo di un futuro schema:
include tutti gli identificativi globali, coobbligato, Unicode, denominazione e
provenienza estese, importi grandi e dati IMU nei righi EL. I CF sono segnaposto
deliberatamente non validi; combinazioni fiscali e limiti degli importi non sono
convalidati. Non sono modelli da presentare.

Due serializzazioni senza compressione:

1. `json`: JSON UTF-8 con nomi dei campi, chiavi ordinate e separatori compatti.
2. `array`: stessi dati in array di posizioni fisse. L'ordine è definito una sola
   volta in `FIELDS` in `src/f24q/preliminary.py`; `null` indica assenza, mentre
   `0`, `false` e stringhe restano valori presenti. Campi sconosciuti e `null`
   nell'input sono rifiutati. I test ricostruiscono tutti i dati del corpus.

Involucro sperimentale: ASCII `P0` + `J` oppure `A` + serializzazione + CRC-32C
big-endian a 4 byte, calcolato sui byte precedenti. Trasporto: `F24QP0:` + Base45.
CRC Castagnoli riflesso, polinomio `0x82F63B78`, init/xorout `0xFFFFFFFF`; controllo
noto `123456789` → `0xE3069283`. **Non è la RFC binaria F24Q v1**, né una variante
compatibile del prefisso `F24Q1:`. Non viene distribuito un decoder applicativo P0.

Per ogni campione e serializzazione si genera realmente un QR Model 2 in modo
alfanumerico, per L/M/Q/H, senza aumento automatico della correzione. Mask 0 fisso
per ridurre il costo della misura; il mask non cambia la capacità della versione.
Si misura la versione scelta da Segno, non una tabella byte-mode applicata alla
lunghezza Base45. Lato stampato = `(moduli + 8) × mm/modulo`, quiet zone inclusa.
Ogni QR è misurato a 0,30/0,35/0,40 mm: **2.592 righe CSV**, corrispondenti a
864 tentativi QR distinti.

## Risultati del candidato posizionale, livello Q

Intervalli sulle nove varianti; lato a 0,35 mm per modulo:

| Profilo | Righe | Byte inclusi involucro e CRC | Versione QR | Lato mm |
|---|---:|---:|---:|---:|
| minimo | 1 | 194–202 | 13 | 26,95 |
| minimo | 2 | 262–274 | 15 | 29,75 |
| minimo | 5 | 468–492 | 21–22 | 38,15–39,55 |
| minimo | 10 | 812–857 | 28–29 | 47,95–49,35 |
| tipico | 1 | 233–241 | 14 | 28,35 |
| tipico | 2 | 303–315 | 16–17 | 31,15–32,55 |
| tipico | 5 | 514–538 | 22 | 39,55 |
| tipico | 10 | 866–911 | 29–30 | 49,35–50,75 |
| massimo | 1 | 681–703 | 25–26 | 43,75–45,15 |
| massimo | 2 | 751–784 | 27–28 | 46,55–47,95 |
| massimo | 5 | 964–1030 | 31–32 | 52,15–53,55 |
| massimo | 10 | 1320–1442 | 37–38 | 60,55–61,95 |

I risultati superano le stime preliminari del piano perché qui si misura JSON,
anche posizionale, e si preservano tutti i dati presenti, inclusi quelli estesi.
Non dimostrano un limite inferiore della futura codifica binaria. Mostrano che
non si può promettere un QR piccolo usando serializzazioni verbose.

**78 tentativi oltre la capacità QR** (234 righe CSV, tre misure fisiche per tentativo):
JSON nominativo M: 9, Q: 27, H: 33; posizionale H: 9. Nessun overflow viene
troncato o convertito in successo. Posizionale Q: tutti i 108 casi codificabili.

## Letture raster simulate

12 rappresentanti `-00` (uno per profilo/cardinalità), serializzazione posizionale,
livello Q, modulo nominale 0,35 mm; 300 e 600 dpi nominali, 7 trasformazioni:

| Trasformazione | Stringa completa recuperata |
|---|---:|
| Originale | 24/24 |
| Sfocatura gaussiana raggio 0,6 px | 24/24 |
| Rotazione 90° | 24/24 |
| Rotazione 7° su canvas espanso | 24/24 |
| Riduzione al 65%, Lanczos | 23/24 |
| Prospettiva su canvas costante | 8/24 |
| Fotocopia simulata: blur, contrasto, soglia | 24/24 |
| **Totale** | **151/168** |

Pillow usa una mappa prospettica inversa con coefficienti
`(1, .04, -.02*s, .02, 1, -.01*s, .03/s, .02/s)`, `s` lato raster. La geometria
relativa è uguale alle due risoluzioni; mantenere il canvas può tagliare il bordo
e la quiet zone. Questi esiti misurano **prospettiva più possibile ritaglio**, non
la sola inclinazione della fotocamera. Le 16 mancate letture sono registrate, non
ritentate con parametri ottimizzati. L'altro insuccesso è `tipico-01-00`, ridotto,
300 dpi. Nessun dato parzialmente riconosciuto conta come successo.

Le immagini vengono campionate con lato arrotondato al pixel superiore; i dpi
sono nominali e non misure di una stampante. Il risultato software non è un KPI
di lettura su carta o su telefono. Mancano stampa reale a 300/600 dpi, fotocopie,
diversi dispositivi, illuminazioni e un lettore mobile. La riduzione del modulo
non può essere raccomandata senza queste prove.

## Ripetizione

```bash
.venv/bin/python scripts/reproduce.py --output out/reproduced
```

Per rigenerare solo le letture senza ripetere le misure di capacità:

```bash
.venv/bin/python - <<'PY'
import json
from pathlib import Path
from f24q.benchmark import scan
scan(json.loads(Path('fixtures/synthetic/cases.json').read_text()), Path('out/scans.csv'))
PY
```
