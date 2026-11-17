# Dieci righe complete e identificativo operazione in tre QR

## Esito

**La demo entra geometricamente e viene letta dal software, ma richiede moduli
più piccoli dell'ipotesi di stampa iniziale.** Non è ancora una prova di affidabilità
su carta o telefoni. Non si afferma che tre QR risolvano tutti i profili F24.

- Tre riquadri da **12,3 mm** per copia, quiet zone inclusa; distanza aggiuntiva
  fra riquadri 0,2 mm, larghezza complessiva **37,3 mm**.
- Una tripletta su ciascuna copia, tra logo e delega. Zero pixel del modello nei
  riquadri con guardia aggiuntiva di 1 pt, controllo a 288 dpi.
- Il caso stampato contiene dieci righe EL con tutte le colonne applicabili,
  CF, cognome, nome, identificativo operazione e saldo: **359 byte**, senza
  compressione e senza perdita di campi.
- Ogni frammento richiede un QR **versione 10, livello Q**. A 0,30 mm per modulo
  occorrerebbero **19,5 mm per QR**: la tripletta non entra nello spazio trovato.
- La demo mantiene i riquadri da 12,3 mm riducendo il modulo a **0,18923 mm**.
  Questa scelta è dichiarata sperimentale, non un nuovo minimo raccomandato.

Il precedente QR singolo misurava 14,7 mm: tre di quella misura occuperebbero
44,5 mm con le distanze scelte. La ricerca nella regione bianca comune alle copie
non ha trovato un posizionamento equivalente senza collisioni. La misura positiva
da 12,3 mm è verificata sullo specifico esemplare e sul suo hash, non su ogni F24.

PDF, anteprima, report e dati sono in
[`output/pdf/three-qr/`](../output/pdf/three-qr/). In particolare:

- [Demo PDF](../output/pdf/three-qr/f24-10-righe-3-qr-demo.pdf)
- [Anteprima](../output/pdf/three-qr/preview.png)
- [Report geometria e lettura](../output/pdf/three-qr/report.json)
- [Benchmark completo](../output/pdf/three-qr/benchmark.csv)
- [Casi di ingresso](../output/pdf/three-qr/cases.json)

## Campioni pieni

Tre stress aggiuntivi, oltre a 27 casi del corpus precedente con dieci righe:

| Caso | Contenuto | Byte C0 | Versione dei 3 QR/Q | Modulo necessario nei riquadri da 12,3 mm |
|---|---|---:|---|---:|
| piene-ripetute | Dieci righe interamente compilate, valori ripetuti, operazione 20 cifre | 360 | 10/10/10 | 0,18923 mm |
| piene-diverse, usato nel PDF | Dieci righe compilate con valori diversi, operazione 18 cifre | 359 | 10/10/10 | 0,18923 mm |
| piene-globali-estesi | Righe piene, operazione 20 cifre, coobbligato, atto, ufficio, anagrafica Unicode estesa | 617 | 13/13/13 | 0,15974 mm |

L'esemplare locale presenta **18 caselle** per l'operazione: la demo usa 18 cifre
per rispettarle. I casi a 20 cifre restano nel benchmark e nel round trip binario,
senza troncamenti. Non si deduce da questo esemplare una lunghezza normativa
universale: l'adapter del PDF dovrà indicare ciò che un modello non può rappresentare.

Ogni rigo contiene sezione, tributo, ente, anno, rateazione, quattro flag,
numero immobili, detrazione e importo. Debito e credito rimangono esclusivi:
9 righe a debito e 1 a credito, saldo ricalcolato. Gli importi scelti sono grandi
per stressare i campi; i codici sono sintetici e le combinazioni non sono validate
fiscalmente. "Pieno" indica copertura dei campi, non conformità fiscale.
Il caso esteso è un ulteriore stress, non un limite massimo dimostrato del dominio.

## Capacità con il modulo iniziale da 0,30 mm

In 12,3 mm entrano 41 moduli complessivi: QR versione 4 più quiet zone.
Capacità misurata con Segno in modo alfanumerico, prefisso `F24QM0:` incluso:

| Correzione | Byte grezzi per QR | Intestazione + CRC per frammento | Byte documento disponibili nei tre QR |
|---|---:|---:|---:|
| L | 71 | 18 | 159 |
| M | 55 | 18 | 111 |
| Q | 40 | 18 | 66 |
| H | 28 | 18 | 30 |

I 359 byte del caso stampato superano anche il limite L. Per tutti i 30 casi
da dieci righe, il candidato C0 non entra nei tre riquadri rispettando il modulo
di 0,30 mm; il CSV riporta 360 misure L/M/Q/H × 0,30/0,35/0,40 mm.
Questo vale per **la codifica e l'involucro misurati**, non è una dimostrazione
che qualunque protocollo futuro o compressione sia impossibile. Non è stata
introdotta compressione per ottenere artificialmente un caso favorevole.

## Codifica compatta sperimentale C0

Implementazione in `src/f24q/compact.py`, distinta dalla precedente demo `P0B`
e dal futuro protocollo `F24Q1:`. Involucro: ASCII `C0`, oggetto documento, CRC-32C
big-endian a quattro byte sui byte precedenti.

L'ordine dei campi è quello di `FIELDS` in `src/f24q/preliminary.py`.
Ogni oggetto inizia con una maschera big-endian di `ceil(numero campi / 8)` byte.
I righi aggiungono un byte per i quattro flag, nell'ordine `ravv`, `immobVariati`,
`acconto`, `saldo`; la maschera distingue false da assenza. Bit sconosciuti rifiutati.

- Interi unsigned: gruppi little-endian da sette bit, bit alto di continuazione;
  rappresentazione minima, massimo dieci byte. Gli importi restano centesimi.
- Tributo: intero big-endian a due byte, ricostruito esattamente in quattro cifre.
- Sezione: byte 0 ER, 1 RG, 2 EL. Righe: numero in un byte seguito dagli oggetti.
- Stringhe numeriche ASCII di 1–63 cifre: tag `0x80 | numero cifre`, valore
  big-endian in `ceil(bit_length(10^cifre - 1) / 8)` byte. La lunghezza preserva
  gli zeri iniziali; un valore fuori intervallo viene rifiutato.
- Altre stringhe: UTF-8, tag con lunghezza in byte 0–126; tag 127 seguito da
  lunghezza unsigned per stringhe più lunghe. Nessuna normalizzazione distruttiva.

Campi sconosciuti, importi incoerenti, codifiche non canoniche, byte residui,
CRC errato e input troncati sono rifiutati. Limite 32768 byte e nessuna rete.
Questo candidato non aggiunge validazione CF/tributi, XSD o compatibilità fiscale.

## Frammentazione M0

Implementazione `src/f24q/multipart.py`. Ogni QR trasporta:

```text
F24QM0: + Base45(
  "M0" (2 byte)
  SHA-256(documento)[0:8] (8 byte)
  indice 0..2 (1 byte)
  numero frammenti = 3 (1 byte)
  lunghezza documento, big-endian (2 byte)
  frammento
  CRC-32C del blocco precedente, big-endian (4 byte)
)
```

Il documento C0 è suddiviso in tre blocchi contigui di dimensione massima
`ceil(lunghezza / 3)`, senza replicare l'intero contenuto in ogni QR.
Il lettore richiede tutti e tre i frammenti; controlla indice, lunghezze, gruppo,
CRC del frammento, hash del documento ricomposto e infine CRC e struttura C0.
Può riceverli in qualunque ordine. Duplicati identici delle due copie sono
ignorati; documenti mescolati e duplicati incoerenti sono rifiutati.

È un involucro applicativo sperimentale, **non QR Structured Append**. Una normale
fotocamera non riunisce automaticamente i dati. Hash e CRC non autenticano
emittente o pagamento; l'identificatore del gruppo serve contro scambi accidentali.

## Verifiche e limiti

- Round trip integrale: tutti i 108 campioni originali e i 3 stress nuovi; tutti
  i sei ordini dei frammenti e duplicati identici fra copie.
- Rigetto di documento incompleto, gruppi mescolati, corruzione, modifiche del
  documento anche con CRC del frammento ricalcolato, bit ignoti e byte residui.
- PDF a 300 dpi: **6/6 QR** letti dalla pagina completa. Idem a 600 dpi.
  Ricostruzione esatta anche dalle singole triplette di ciascuna copia.
- 42 prove software sui frammenti, con trasformazioni del benchmark precedente:
  **41/42** riuscite. Un insuccesso nel terzo frammento ridotto al 65%, 300 dpi.
  Le prove di prospettiva usano canvas costante e possono ritagliare margini;
  "fotocopia" è soltanto una simulazione. Vedi `degradation.csv`.
- Moduli da 0,189 mm corrispondono a circa 2,24 pixel a 300 dpi e 4,47 a 600 dpi.
  Questa lettura ideale non misura sbavature della stampante, ricampionamento,
  qualità della carta o messa a fuoco di un telefono.

Il prossimo gate è **stampa al 100%**, senza adattamento pagina, e scansione dei
tre QR con dispositivi diversi, misurando il recupero completo delle dieci righe
e dell'operazione. Non eseguito in questa sessione. Il requisito iniziale 0,30 mm
non è stato dichiarato superato e l'overlay generale rimane da abilitare solo
dopo verifica del modello e della dimensione reale del payload.

## Riproduzione

```bash
.venv/bin/python scripts/study_three_qr.py --output out/three-qr
.venv/bin/pytest tests/test_compact_multipart.py -q
.venv/bin/ruff check .
```

Lo script verifica l'hash dell'esemplare, produce casi, capacità, benchmark,
PDF vettoriale, anteprima, report e letture. Non pubblica, non trasmette e non paga.
