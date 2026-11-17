# Geometria e decisione di posizionamento

Decisione iniziale della fase 1: **annex** per il futuro rendering. La CLI non
abilita overlay e non modifica i PDF originali. La successiva prova mirata qui
sotto dimostra un caso limitato con QR direttamente sul modello.

## Aggiornamento: demo con QR integrati, richiesta dall'utente

La ricerca iniziale provava quattro origini e lati da 15 mm in su: non era
sufficiente per escludere uno spazio più piccolo in un'altra posizione.
Una ricerca mirata ha individuato un riquadro bianco fra logo e dicitura
"DELEGA IRREVOCABILE" su entrambe le copie dell'esemplare con identificativo.

Creato `output/pdf/f24-semplificato-demo-qr-integrati.pdf`: un foglio con entrambe
le copie compilate con gli stessi dati sintetici e un QR vettoriale su ciascuna.
Dimensione completa 14,7 mm, quiet zone di quattro moduli inclusa; QR versione 6,
livello Q, modulo 0,30 mm. Coordinate dall'angolo superiore sinistro del foglio:

- Prima copia: x 63,500 mm, y 5,292 mm.
- Seconda copia: x 63,500 mm, y 149,148 mm.

La seconda copia è allineata alle coordinate reali dell'esemplare, con scarto
verticale di 407,783 pt, anziché assumere una semplice ripetizione a metà pagina.
Verifica di collisione a 288 dpi: zero pixel stampati nei due riquadri, anche con
un margine aggiuntivo di 1 pt. Ispezione visiva del PDF completata. Due QR letti
su due a 300 dpi e due su due a 600 dpi, payload e dati recuperati identici.

Per ottenere questa misura è stato usato un profilo binario **dimostrativo P0B**
di 55 byte per una sola riga ER: CF, cognome, nome, tributo, anno, debito, saldo e
CRC-32C. Non è la RFC F24Q v1 e non è il formato array del benchmark precedente.
Non sono stati eliminati dati compilati sul modello. Il layout binario esatto,
gli hash, le coordinate e le verifiche sono in
`output/pdf/overlay-demo-report.json`; i dati nel JSON affiancato al PDF.

Questa prova dimostra la fattibilità geometrica di **questo caso a una riga su
questo esemplare**. Non certifica il modello corrente AdE, la leggibilità fisica
o la capienza per dieci righe e tutti i campi opzionali. Il generatore generale
deve ancora misurare il payload effettivo e rifiutare gli overlay troppo grandi.

## Misure degli esemplari

Lo [studio successivo di tre QR](three-qr-study.md) produce anche una demo da
dieci righe e identificativo operazione: entra con tre QR da 12,3 mm per copia,
ma richiede moduli da 0,189 mm, inferiori all'ipotesi iniziale di 0,30 mm.
Le prove software sono positive; resta aperto il gate di leggibilità fisica.

Origine delle coordinate: angolo superiore sinistro del CropBox, mm. Entrambi
i fogli hanno MediaBox/CropBox coincidenti, rotazione 0, UserUnit 1. Si analizza
solo la pagina con il modulo; la seconda pagina del PDF storico è di istruzioni.

| Esemplare locale | MediaBox pt | Larghezza × altezza mm | Copie | Etichette identificativo operazione |
|---|---|---|---:|---:|
| storico CCIAA | 0,0,595.22,842 | 209,980 × 297,039 | 2 | 0 |
| pagina estratta dal Comune | 0,0,595,842 | 209,903 × 297,039 | 2 | 2 |
| fixture geometrica non ufficiale | 0,0,595.2756,841.8898 | 210,000 × 297,000 | 2 pannelli | 0 |

Nell'esemplare con identificativo l'ispezione visiva conferma due copie, dieci
righe ciascuna, e il campo operazione su entrambe. Logo, intestazione, contribuente,
griglia, firma e dati bancari occupano il foglio. Il taglio tratteggiato è vicino
alla metà (circa 148,5 mm). Il programma assume due regioni di metà pagina: per
un modello differente la divisione va ricalibrata e verificata, non dedotta dalle
sole dimensioni A4. La modalità prudenziale non autorizza mai overlay.

## Procedura

- Poppler `pdftoppm`: CropBox, 144 dpi, scala di grigi, annotazioni comprese.
- Occupato ogni pixel con luminanza <245; anche sfondi e linee sottili contano.
- Dilatazione di almeno 1 mm attorno ai segni, per margine di guardia.
- Per ogni copia si provano origini locali `(3,3)`, `(8,5)`, `(15,8)`, `(35,5)` mm
  e lati 15/20/25/30/35/40/50 mm, **quiet zone compresa**: 28 candidati per copia.
- Controllo dei bordi arrotondato verso l'esterno, conteggio dei pixel collidenti,
  coordinate e stato semantico in `placement_report.json`.
- Heatmap su celle da circa 2 mm; immagine candidati con esempi di lato 30 mm.

## Evidenza

| Esemplare | Collisioni contribuente | Collisioni banca | Autorizzazioni overlay |
|---|---:|---:|---:|
| Storico | 28/28 | 28/28 | 0 |
| Con identificativo | 28/28 | 28/28 | 0 |
| Fixture sintetica | 5/28 | 25/28 | 0 |

Nella fixture geometrica il primo candidato è libero nel pannello superiore e
collide in quello inferiore: test e report dimostrano che verificare una sola
copia sarebbe insufficiente. Gli spazi bianchi non hanno comunque un'autorizzazione
semantica. La fixture prova il rilevamento, non propone un nuovo modello F24.

I candidati ufficiali campionati intersecano logo/intestazione o campi del modello.
**Non è una ricerca esaustiva dell'intera pagina**, né prova che qualunque overlay
sia impossibile. Nel solo campionamento iniziale non era emersa un'area libera
su entrambe le copie: le prove mirate successive sopra documentate correggono
quel limite. Il [benchmark](benchmark.md) mostra inoltre lati fino a circa 62 mm per
i campioni posizionali Q: nessun dato può essere scartato per ridurre tale misura.

Report e immagini:

- [Esemplare storico](../reports/f24-semplificato-storico/placement_report.json),
  [heatmap](../reports/f24-semplificato-storico/occupancy.png).
- [Esemplare con identificativo](../reports/f24-semplificato-identificativo-esemplare/placement_report.json),
  [candidati](../reports/f24-semplificato-identificativo-esemplare/candidates.png),
  [heatmap](../reports/f24-semplificato-identificativo-esemplare/occupancy.png).
- [Fixture non ufficiale](../reports/synthetic/placement_report.json),
  [heatmap](../reports/synthetic/occupancy.png).

## Limiti e passaggio successivo

Il raster non distingue un vuoto stampabile da un campo che verrà compilato e
non certifica la modulistica corrente. Il PDF corrente approvato direttamente da
AdE rimane da acquisire; versioni dei tracciati e controlli ufficiali sono elencati
nelle [lacune](regulatory-gaps.md). La scelta annex non equivale all'implementazione
dell'allegato: compilazione, QR vettoriale, riassunto, CF mascherato e hash del
documento logico appartengono alla fase 3.
