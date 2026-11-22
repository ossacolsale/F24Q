# Collaudo fronte-retro con dati estesi

Il [PDF A4](../output/pdf/f24-semplificato-retro-stress.pdf) ha due pagine.
Sul fronte c'è l'esemplare F24 semplificato con i campi vuoti e la dicitura demo.
Sul retro c'è un unico QR vettoriale. Stampare fronte-retro al 100%, con
ribaltamento sul lato lungo, e acquisire il testo del QR con il telefono.

## Dati del collaudo

Il caso deriva da `piene-globali-estesi`. Contiene dieci righe fiscali, debiti,
crediti e detrazioni fino a 15 cifre in centesimi, saldo calcolato, identificativi
con zeri iniziali, coobbligato, data di versamento, anagrafica e denominazione
lunga, partita IVA, sede legale, domicilio fiscale, contatti, intestatario e
riferimento di versamento. L'IBAN dimostrativo ha 27 caratteri e cifre di
controllo `00`, volutamente invalide. L'IBAN è incluso esclusivamente in questo
collaudo sintetico, nella fixture SX, come richiesto per la prova di capacità.

Le lunghezze degli importi sono limiti scelti per il test. La fixture combina
campi di persona fisica, società e metadati aggiuntivi per misurare la capacità
con testi lunghi e vari. Il test riguarda conservazione dei dati e lettura del
codice, senza verifica della congruenza fiscale o dell'ammissibilità dei campi
nei tracciati ufficiali. Il profilo SX usa JSON UTF-8, zlib e Base45.

## Misure e verifica

Il payload occupa 2.577 caratteri. Con correzione Q supera la capacità di un
singolo simbolo. Con correzione M entra in un QR versione 35, con moduli da
0,50 mm e lato di 82,5 mm, quiet zone inclusa. Nel raster del PDF a 282, 300 e
600 dpi, ZXing ha rilevato un solo QR sul retro e ha recuperato tutti i dati.
Il raster a 282 dpi approssima il fattore di scala del 94% osservato nella
stampa precedente. La successiva prova su carta del QR da 82,5 mm ha restituito
tutti i 2.577 caratteri, identici alla fixture.

```bash
.venv/bin/python scripts/duplex_stress.py
.venv/bin/python scripts/duplex_stress.py --verify out/print-trial/captured_duplex.txt
```

La verifica confronta l'intera struttura con la fixture sintetica. Conservare
il testo acquisito per intero, compresi eventuali spazi finali.

Il fronte usa l'[esemplare locale con identificativo operazione](sources.md),
SHA-256 `ff6548cec0dff819cd4b8c9dbf50eacf171d7f46b7243ae1c5bf1239f2506cb1`.
SHA-256 del PDF di collaudo
`2f8fc60db37aeca20164f32cc2fa6dbeccf8f8293090445dbea68214624a14f9`.

## Prova di riduzione

Il [foglio A4](../output/pdf/f24q-prova-riduzione.pdf) contiene quattro copie
dello stesso QR 35-M, con lo stesso payload e quiet zone di quattro moduli.

| Posizione | Modulo | Lato con quiet zone |
|---|---:|---:|
| In alto a sinistra | 0,45 mm | 74,25 mm |
| In alto a destra | 0,40 mm | 66,00 mm |
| In basso a sinistra | 0,35 mm | 57,75 mm |
| In basso a destra | 0,30 mm | 49,50 mm |

Tutte le copie risultano integre nei raster a 282, 300 e 600 dpi. Per il
collaudo su carta, stampare al 100%, inquadrare un codice alla volta e annotare
la posizione del più piccolo che il telefono riesce a leggere.

```bash
.venv/bin/python scripts/duplex_stress.py --reduction-sheet
```
