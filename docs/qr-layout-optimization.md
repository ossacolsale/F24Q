# Ottimizzazione geometrica e codifica — 17 novembre 2026

## Decisione e risultati verificati

La prova fisica riferita dall'utente ha smentito l'affidabilità pratica dei tre
QR da 12,3 mm: non vengono più proposti come soluzione raccomandata. Questa fase
mantiene C0/M0 compatibili e misura alternative, senza un protocollo definitivo,
lettore mobile o funzioni di pagamento.

**Nell'esemplare analizzato non è emersa una configurazione interna sufficiente
per `piene-diverse` o `piene-globali-estesi` con uno/due QR M/Q e moduli di almeno
0,30 mm.** Sono disponibili cinque PDF stampabili: i quattro casi impossibili
usano un allegato esplicito, il quinto confronta le dimensioni. La prova fisica
nuova è ancora a carico dell'utente: procedura in [print-trial.md](print-trial.md).

## Geometria dell'intera prima copia

![Zone riservate e massimi quadrati](../reports/print-trial/semantic-zones.png)

Blu: campi e riserve semantiche. Verde: massimi quadrati per margini 5/7/10 mm.
Si esplora tutta la metà superiore, 209,903 × 148,519 mm, non solo l'intestazione.
La seconda copia non riceve né dati né QR. Il sorgente viene conservato invariato.

Metodo riproducibile in `layout_search.py`: raster Poppler 144 dpi, pixel con
luminanza <250 occupati, dilatazione di circa 0,35 mm; griglia conservativa da
0,5 mm con celle arrotondate verso l'esterno. Una programmazione dinamica calcola
il più grande quadrato libero per **ogni ancoraggio**, per ciascun margine.
La coppia massimizza il lato minore di due quadrati uguali; per i simboli reali
si verificano anche coppie di dimensioni diverse, distacco minimo 0,5 mm oltre
le quiet zone. I rettangoli sono cercati a diverse altezze e, per ogni simbologia
generata, alle dimensioni effettive in tutti gli ancoraggi, senza rotazioni implicite.

La mappa semantica manuale protegge delega/agenzia/provincia, anagrafica e
coobbligato, identificativo operazione, tutte le dieci righe/totali e gli spazi
operativi del versamento. Questi vuoti non sono considerati stampabili.
Il file `geometry.json` registra coordinate e motivi; l'hash del PDF deve essere
`ff6548cec0dff819cd4b8c9dbf50eacf171d7f46b7243ae1c5bf1239f2506cb1`.
La mappa vale solo per questo esemplare e non attesta il modello corrente AdE.

| Margine di stampa | Massimo quadrato singolo | Massima coppia, lato di ciascuno |
|---|---:|---:|
| 5 mm | 15,5 mm | 15,5 mm |
| 7 mm | 13,5 mm | 13,5 mm |
| 10 mm | 10,5 mm | 10,5 mm |

Questi sono massimi **sulla griglia e con la mappa conservativa**, non un teorema
su ogni punto continuo del foglio. A margine 5 mm esiste anche una striscia di
circa 121 × 4 mm (e 120,5 × 6 mm), ma le altezze maggiori restringono la larghezza
a circa 37,5 mm. Coordinate complete in
[`geometry.json`](../reports/print-trial/geometry.json). I CSV gzip sotto
`out/print-trial/geometry/` registrano tutti i circa 124 mila ancoraggi per margine,
il massimo lato disponibile e i motivi di esclusione: margine, stampa/guardia,
campo riservato. Le celle bloccate e gli ancoraggi con lato insufficiente restano nel report.

## Capacità e compressione

111 scenari: i 108 casi preesistenti e i 3 stress pieni. Non sono un campione reale
di F24: `field-coverage.csv` descrive soltanto la presenza dei campi nel corpus.
`minimo`, `tipico`, `massimo` sono nomi di scenario, non frequenze statistiche.
Per ogni caso si confrontano C0, C0+zlib, 1/2 simboli, M/Q, 0,30/0,35/0,40 mm e
margini 5/7/10 mm: **7.992 configurazioni**, 366 con esito geometrico positivo,
concentrate nei casi meno estesi o ripetitivi. Nessun modulo viene ridotto per
trasformare un esito negativo in successo.

Intervalli effettivi, involucro Z0 completo incluso nei byte compressi:

| Profilo | Righe | Byte C0 | Byte Z0 |
|---|---:|---:|---:|
| minimo | 1 | 60–65 | 68–74 |
| minimo | 2 | 72–79 | 77–83 |
| minimo | 5 | 110–119 | 90–97 |
| minimo | 10 | 174–186 | 90–101 |
| tipico | 1 | 102–111 | 104–114 |
| tipico | 2 | 117–128 | 113–128 |
| tipico | 5 | 171–181 | 134–140 |
| tipico | 10 | 259–271 | 134–144 |
| molto completo (`massimo`) | 1 | 576–586 | 203–214 |
| molto completo | 2 | 589–606 | 212–231 |
| molto completo | 5 | 640–672 | 229–242 |
| molto completo | 10 | 729–784 | 230–245 |

| Stress pieno | C0 | zlib senza involucro | Z0 completo | Risparmio Z0/C0 |
|---|---:|---:|---:|---:|
| piene-ripetute | 360 | 116 | 124 | 65,6% |
| piene-diverse | 359 | 299 | 307 | 14,5% |
| piene-globali-estesi | 617 | 384 | 392 | 36,5% |

La compressione può peggiorare i documenti piccoli e il caso ripetuto non predice
quello diversificato. Si usa zlib standard livello 9, senza dizionari o eliminazione
di campi: il vantaggio è misurato, non richiede una compressione F24 proprietaria.
Non è stata introdotta una codifica specializzata ulteriore, non giustificata
dai risultati necessari a questa fase.

Con margine 5 mm e modulo 0,30 mm, il caso a righe diversificate richiede:

| Codifica | Simboli | M: lato di ciascuno | Q: lato di ciascuno | Esito |
|---|---:|---:|---:|---|
| C0 | 1 | 25,5 mm | 29,1 mm | Non entra |
| C0 | 2 | 19,5 mm | 23,1 mm | Non entra |
| Z0 | 1 | 23,1 mm | 26,7 mm | Non entra |
| Z0 | 2 | 19,5 mm | 21,9 mm | Non entra |

Il solo stress ripetuto entra con due Z0/M da 14,7 mm a modulo 0,30 mm: non è
una soluzione generale. L'esteso non entra neppure con due Z0/M da 20,7 mm.
Ogni riga del CSV registra byte prima/dopo, numero/versioni/correzione, modulo,
lati con quiet zone, margine, coordinate o rifiuto, capacità residua in byte
grezzi per simbolo e overflow. La capacità residua usa il prefisso alfanumerico
effettivo di sette caratteri, non una tabella byte-mode applicata a Base45.

## Rettangolari e compatibilità

Encoder/decoder già disponibile: zxing-cpp 3.1.1. Confrontati 15 rappresentanti,
compressione sì/no e 1/2 simboli: 240 tentativi. 99 generazioni riuscite e rilette
esattamente dal software; 141 overflow, esplicitamente conservati. Per ogni simbolo
si usano le dimensioni restituite dal writer, quiet zone compresa, non quelle del
solo contenuto. 39 tentativi trovano almeno un posizionamento in qualche scenario
piccolo; nessuno dei due stress principali entra nelle configurazioni provate.

| Simbologia | Configurazione valutata | piene-diverse compresso | Conclusione |
|---|---|---|---|
| rMQR | M e H, selezione automatica forma standard | Overflow con 1 e 2 simboli | Capacità insufficiente in questo involucro; utile soltanto per profili minori |
| Data Matrix rettangolare | ECC200 16×48, versione Zint 30, quiet zone del writer | Overflow con 1 e 2 simboli | Non sostituisce un QR capiente; DMRE non introdotto |
| PDF417 | Writer standard, correzione automatica registrata | 1: 277×106 unità; 2: 226×79 ciascuno | A 0,30 mm: 83,1×31,8 mm oppure 67,8×23,7 mm; non trova spazio |

rMQR è standardizzato da [ISO/IEC 23941:2022](https://www.iso.org/standard/77404.html).
[DENSO](https://www.denso-wave.com/en/adcd/fundamental/2dcode/qrc/rmqr.html)
ne descrive le forme sottili; [Zint](https://zint.org.uk/manual/chapter/6/)
documenta i livelli M/H e i formati rettangolari Data Matrix. I risultati sono
legati ai formati/parametri misurati, non una prova di impossibilità di ogni
parametrizzazione o di ogni futura ottimizzazione. Per le forme automatiche non
si dichiara una capacità residua fissa: il writer può cambiare forma al prossimo byte.

Una lettura ZXing **non garantisce la fotocamera nativa Android/iOS**.
[Apple AVFoundation](https://developer.apple.com/documentation/avfoundation/avmetadataobject/objecttype)
espone API per QR, Data Matrix e PDF417, cosa distinta dall'interfaccia della
fotocamera. La [scheda ufficiale dell'app QRQR](https://play.google.com/store/apps/details?id=com.arara.q)
dichiara supporto rMQR: è una disponibilità di app, non supporto nativo universale.
La compatibilità del telefono effettivo rimane da registrare nella prova fisica.

## Involucri sperimentali e compatibilità

`print_codec.py` lascia immutati encoder/decoder C0 e M0.

- Singolo non compresso: `F24QC0:` + Base45 del C0 esistente.
- Compresso: `F24QZ0:` + Base45(`Z0` + lunghezza C0 uint16 BE + stream zlib
  completo livello 9 + CRC-32C uint32 BE sui byte precedenti). L'involucro costa
  8 byte oltre allo stream zlib. Non è F24Q v1.
- Due frammenti: `F24QD0:` + Base45(header D0 + frammento + CRC-32C).
  Header `>2s8sBBH`: magic `D0`, SHA-256 del documento/prime 8 byte, indice 0/1,
  conteggio 2 e lunghezza totale uint16 BE. Blocchi contigui, primo di
  `ceil(lunghezza/2)` byte; overhead 18 byte per frammento. Non è M0 né Structured Append.

I decoder rifiutano gruppi mescolati, incongruenze, incompleti e CRC errati;
duplicati identici sono tollerati. Z0 limita la decompressione alla lunghezza
dichiarata, massimo 32768 byte, rifiutando stream troncati/concatenati, residui e
superamento del limite, poi applica il decoder C0. Si veda la
[documentazione zlib Python](https://docs.python.org/3/library/zlib.html).
L'hash e i CRC controllano integrità, non attestano l'emittente. Nessuna rete.

## Verifiche e raccomandazione

**488 test superati**, inclusa regressione C0/M0; lint superato. Round trip su
tutti i 111 casi, singolo/doppio e compressi/non compressi; test di ricomposizione,
frammenti incongruenti, espansione eccessiva, stream concatenati/troncati e CLI di
verifica. Gli importi e gli identificativi passano attraverso i controlli C0.

Verificati i cinque PDF a 300 e 600 dpi, tutti i simboli effettivamente stampati,
uguaglianza integrale dei dati recuperati e presenza di tutti i valori nella
trascrizione stampata, più CF, codici tributo/ente e saldo nella prima copia.
Confronto pixel per pixel della seconda metà della prima
pagina contro il sorgente: nessuna modifica. Ispezione visiva di tutte le 21
pagine, incluse anagrafica, righe, identificativo, legende, quiet zone e calibrazione.
Il sorgente mantiene l'hash iniziale. I dati che il dimostratore non sa proiettare
nel modulo sono elencati nella legenda, mai troncati né sottratti al payload.

Provare prima **05, QR singolo a modulo 0,40 mm**, poi 0,35/0,30 e le coppie.
Successivamente pagina 2 di **03** ed **04**. Gli allegati sono un risultato di
collaudo e un'alternativa esplicita, non il raggiungimento dell'obiettivo di
incorporare tutti i dati nel modello. Il successivo gate dipende dai test su carta;
in alternativa è registrato, non implementato, il [Piano B](decisions.md).

Python 3.12/3.13 e fotocamere native non sono stati collaudati: le verifiche sono
state eseguite con Python 3.14.4 e le dipendenze già bloccate nel repository.

Evidenze archiviate in `reports/print-trial/`: diagramma e geometria, benchmark,
copertura scenari e alternative in CSV gzip, summary e verifiche software.
Le coordinate candidate complete si rigenerano sotto `out/print-trial/geometry/`.
