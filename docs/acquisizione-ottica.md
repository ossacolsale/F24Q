# Acquisizione ottica F24Q1 e F24Q2

Baseline del lettore `d117074`. Si parte dalla stessa delega sintetica con dieci righi e campi anagrafici estesi. I controlli separano il recupero alfanumerico dalla ricostruzione della delega verificata da CRC-32C. Camere, immagini e alterazioni di questa campagna sono sintetiche.

## La scena originale da 302 pixel

Il QR F24Q2 v30 ha 137 moduli per lato, più otto di quiet zone. Nella scena da 1920 × 1080 il simbolo ne occupa 302, cioè circa 2,08 pixel per modulo. Le dimensioni geometriche effettive dipendono dal ridimensionamento del Canvas e dal suo arrotondamento.

| Tentativo | Area elaborata | Lato del QR approssimato | Pixel per modulo | Griglia jsQR sul candidato principale |
|---|---|---:|---:|---|
| Intero a 1050 | 1050 × 591 | 165 px | 1,14 | 133 |
| Intero a 1500 | 1500 × 844 | 236 px | 1,63 | 129 |
| Intero a 1800 | 1800 × 1013 | 283 px | 1,95 | 133 |
| Intero nativo | 1920 × 1080 | 302 px | 2,08 | 133 |
| Centro 78%, nativo | 842 × 842 | 302 px | 2,08 | 133 |
| Centro 50% a 480 | 480 × 480 | 268 px | 1,85 | **137** |

La traccia di jsQR individua i finder pattern sul simbolo. Nei tentativi falliti la stima della dimensione produce 129 o 133 moduli. Talora i bit indicano comunque v30 ed è riconosciuto il formato. Dalla griglia errata il decoder ricava dati incompleti e il lettore non ottiene testo. Nel tentativo riuscito la griglia a 137 permette correzione Reed–Solomon, estrazione del testo integrale e validazione del documento. Anche il testo del primo simbolo, passato direttamente ai decoder Java e JavaScript, dà la delega attesa.

Il nesso tra campionamento, griglia e fallimento è riprodotto sulla scena originale. Risoluzione, arrotondamento e interpolazione influenzano la stima. La traccia non isola un singolo finder, un singolo pixel o una sola maschera quale causa universale. Il binarizzatore jsQR usa soglie locali su blocchi da 8 × 8 e il localizzatore stima la dimensione a partire dalle lunghezze osservate. Con pochi pixel per modulo cambiano le sequenze discrete che arrivano alla stima. Il ricampionamento riuscito usa persino meno pixel del ritaglio nativo. [Codice jsQR](https://github.com/cozmo/jsQR)

## Intervento

Nel video il terzo tentativo del ciclo usa un ritaglio centrale pari alla metà del lato minore del fotogramma, limitato a 480 × 480 e interpolato dal Canvas senza ingrandimento. Gli altri tre tentativi mantengono campo intero o centro ampio. Nelle foto il ritaglio piccolo viene provato in coda. L’anteprima continua a mostrare l’intero fotogramma e, se la lettura si prolunga, suggerisce di avvicinarsi o scattare una foto. La quiet zone resta necessaria per qualunque lettura.

Nel pannello di 64 scene vicine alla soglia, il nuovo ritaglio bilineare recupera 12 dei 35 insuccessi del ciclo originale, inclusa la scena a 302 pixel. Nearest-neighbor e aumento del contrasto ne recuperano 12 ciascuno. Lo sharpening ne recupera 14, con buffer e calcolo ulteriori. La soglia adattiva campionata ne recupera 10, il fotogramma nativo 4. L’ingrandimento del centro al 78% recupera da 2 a 6 scene secondo l’interpolazione e fallisce nel caso originale. Per l’implementazione di riferimento è sufficiente il ritaglio bilineare. Questi conteggi includono entrambi i wire, entrambi gli encoder e 16 combinazioni per coppia.

## Metodo del confronto esteso

- **Curva.** Due wire, due encoder, dodici lati da 250 a 800 pixel e sette profili di scena danno 336 fotogrammi da 1920 × 1080. Stesso testo per encoder web e ZXing a parità di wire. I profili comprendono centro, fase subpixel, decentramento, sfocatura, luce ridotta con rumore a seed 240129, JPEG e distorsione prospettica con rotazione. Si confronta l’intero testo e si valida la delega per ogni acquisizione riuscita. I tempi del ciclo includono campionamento e jsQR, senza attese della fotocamera o del parser del wire.
- **Livelli QR e codec.** Fotogrammi separati da 1000 × 760. Il pannello dei livelli confronta gli stessi lati fisici o lo stesso passo per modulo, incluso il bordo bianco. Per zlib e Brotli si riusano i finalisti CBOR del primo studio con prefisso sperimentale identico, tre documenti, due taglie per documento e tutte le otto maschere. Sono confronti del testo ottico. La correttezza del contenuto sperimentale è già documentata nel primo studio. [Metodo e dati dei wire sperimentali](wire-optimization-study.md)
- **Risorse.** Si contano dimensioni e tempi di ogni chiamata a jsQR. Un campione separato esegue 48 tentativi su un simbolo piccolo e decentrato, usando le attese effettive di 210 o 360 ms del dimostratore. Un timer a 50 ms misura i ritardi dell’event loop. Su Linux si registra la somma RSS dei processi browser, che può contare più volte pagine condivise. Tale misura include il browser e non rappresenta la memoria di uno smartphone.

### Risultati prima e dopo

| Indicatore | F24Q1 con lettore precedente | F24Q2 con lettore precedente | F24Q2 con lettore aggiornato |
|---|---:|---:|---:|
| Testo stressogeno | 2.348 caratteri | 1.862 caratteri | 1.862 caratteri |
| QR stressogeno | v33-M | v30-M | v30-M |
| Scene originali, video e foto | 9/9 | 8/9 | 9/9 |
| Recupero integrale nella curva video | 66/168 (39,3%) | 83/168 (49,4%) | 89/168 (53,0%) |
| Tempo mediano / p95 del ciclo, tutti gli esiti | 607 / 876 ms | 578 / 828 ms | 614 / 907 ms |
| Tempo mediano / p95 del ciclo, sole letture riuscite | 293 / 681 ms | 249 / 671 ms | 253 / 783 ms |
| Dipendenze del lettore | jsQR e Canvas | jsQR e Canvas | jsQR e Canvas |

Nel lettore aggiornato F24Q1 passa da 66 a 73 letture, senza perdere alcuna delle letture riuscite nel ciclo precedente. Anche F24Q2 conserva tutte le letture già riuscite. Il miglioramento F24Q2 si osserva con simboli JavaScript (40 → 44 su 84) e Java (43 → 45 su 84). Nelle 18 fotografie accoppiate per wire, F24Q1 resta a 10 e F24Q2 passa da 7 a 11. Il ciclo a fotogramma fisso usa in media 2,55 tentativi prima e 3,14 dopo per F24Q2. Il nuovo campionamento può quindi allungare il tempo prima di un esito. Nel test statico il tentativo precedente da 1050 duplicato è contato una sola volta. Nel video in corso ogni tentativo può vedere un fotogramma diverso. Per il costo di una scansione prolungata si veda sotto.

| Lato nel fotogramma, px | F24Q1 prima → dopo | F24Q2 prima → dopo |
|---:|:---:|:---:|
| 250 | 0 → 0 | 6 → 6 |
| 275 | 0 → 1 | 2 → 2 |
| 290 | 5 → 5 | 9 → 9 |
| 302 | 6 → 8 | 2 → 7 |
| 310 | 6 → 6 | 7 → 7 |
| 325 | 0 → 4 | 2 → 3 |
| 350 | 7 → 7 | 10 → 10 |
| 385 | 4 → 4 | 3 → 3 |
| 430 | 10 → 10 | 8 → 8 |
| 500 | 8 → 8 | 12 → 12 |
| 650 | 10 → 10 | 10 → 10 |
| 800 | 10 → 10 | 12 → 12 |

Ogni cella è su 14 scene. Le curve non sono monotone perché contano maschera, geometria e fase di campionamento. Nelle 24 scene per profilo, F24Q2 aggiornato legge 19 in centro, 22 subpixel, 9 decentrate, 12 sfocate, 9 con luce ridotta e rumore e 18 JPEG. La prospettiva combinata con rotazione, su una forma trapezoidale con sommità larga l’88% della base, resta il profilo non letto da jsQR per entrambi i wire in questo pannello. Le percentuali sono riferite ai campioni selezionati e non stimano il tasso sul campo.

### Secondo decoder

Sui medesimi 36 fotogrammi per wire selezionati dalla curva, ZXing Java recupera 8 F24Q1 e 18 F24Q2. Il nuovo lettore jsQR recupera rispettivamente 19 e 21. Un fallback equivalente a ZXing aumenterebbe di 2 le 21 letture F24Q2 di questo sottoinsieme. Questa misura riguarda ZXing Java. Un port browser richiederebbe una verifica e un componente aggiuntivo per la distribuzione offline. `BarcodeDetector` non è esposto nei Firefox 146.0.1 e Chrome 157.0.8103.78 Linux provati. Nello stesso test Chrome ha letto la scena originale da 302 pixel con il nuovo campionamento dopo il fallimento del precedente. Rimane jsQR come unico decoder web. [ZXing Java](https://github.com/zxing/zxing) · [ZXing JavaScript](https://github.com/zxing-js/library) · [Shape Detection API](https://wicg.github.io/shape-detection-api/)

### Correzione QR e scelta del compressore

Le celle indicano jsQR / ZXing, con il totale comune per ciascun livello. I lati di riferimento sono 165 px per IMU, 190 per il normale e 302, 430 e 530 per lo stressogeno. Con passo modulo costante si ridimensiona il lato secondo il numero di moduli con quiet zone e si arrotonda al pixel.

| Campione e confronto | L | M | Q | H |
|---|---:|---:|---:|---:|
| IMU, stessa superficie | 5/6 · 4/6 | 2/6 · 4/6 | 5/6 · 4/6 | 0/6 · 0/6 |
| IMU, stesso passo | 2/6 · 5/6 | 2/6 · 4/6 | 1/6 · 1/6 | 4/6 · 4/6 |
| Dieci righi, stessa superficie | 4/6 · 4/6 | 5/6 · 5/6 | 0/6 · 0/6 | 2/6 · 1/6 |
| Dieci righi, stesso passo | 2/6 · 2/6 | 5/6 · 5/6 | 3/6 · 3/6 | 3/6 · 2/6 |
| Stressogeno, stessa superficie | 5/18 · 5/18 | 1/18 · 2/18 | 0/18 · 0/18 | Fuori capienza |
| Stressogeno, stesso passo | 6/18 · 7/18 | 1/18 · 2/18 | 0/18 · 0/18 | Fuori capienza |

L favorisce la lettura dello stressogeno in queste scene. M offre più margine di correzione di L, legge meglio il normale con entrambi i decoder e contiene tutti i documenti provati. Nei tre campioni le versioni M sono 10/11/30, le versioni Q 13/14/35. I vantaggi Q o H sono circoscritti ad alcune scene. M rimane il livello normativo unico. [Livelli di correzione QR](https://www.qrcode.com/en/about/error_correction.html)

Con tutte le maschere e condizioni accoppiate, jsQR recupera 182/240 testi CBOR+zlib e 173/240 CBOR+Brotli. Nello stressogeno il confronto è 38/80 contro 31/80 e zlib è pari o migliore in ognuna delle otto maschere del pannello, benché i testi sperimentali occupino rispettivamente QR v30 e v28. Nel sottoinsieme ZXing la misura è 18/48 contro 16/48. Il vantaggio ottico di Brotli osservato nella prima batteria dipende quindi dalla selezione delle scene e dei simboli. La compressione migliore di Brotli su alcuni payload densi non giustifica un secondo algoritmo normativo. F24Q2 è congelato con zlib, CRC-32C, Base45 e correzione M. [Prima batteria](wire-optimization-study.md) · [Specifica](wire-v2.md)

### Acquisizione prolungata

Firefox 146.0.1 headless, Node 22.22.1, Linux x86_64. La scena da 250 pixel decentrata resta illeggibile per tutti i 48 tentativi in ciascuna versione del lettore.

| Misura del tentativo prolungato | Prima | Dopo |
|---|---:|---:|
| Tempo mediano / medio / p95 per tentativo | 119 / 166 / 333 ms | 111 / 144 / 321 ms |
| Tentativi/s, con le attese dell’app | 2,40 | 2,54 |
| Intervallo osservato del timer da 50 ms, p95 / massimo | 160 / 357 ms | 150 / 379 ms |
| RSS campionata dei processi browser, minimo–massimo | 721–894 MiB | 790–871 MiB |

Il ritaglio nuovo usa al massimo 230.400 pixel e 0,88 MiB per un buffer RGBA. Sostituisce un tentativo video da 620.550 pixel nella scena 1080p e aggiunge al massimo un tentativo fotografico. I massimi dei singoli canvas restano quelli preesistenti, 1800 pixel di lato nel video e 2100 in foto. La prova dura circa 20 secondi per procedura. La RSS aggregata oscilla e parte da un browser già riscaldato per la procedura nuova. Sui dispositivi mobili la cadenza dipende dalla risoluzione, dal browser e dall’hardware. I tentativi jsQR occupano ancora il thread principale, come mostrano i ritardi del timer. In questo intervento il ritaglio riduce il costo medio della scansione ripetuta e non richiede un Worker.

## Riproduzione

Con Java 17, Node 22, Playwright e il Firefox del lockfile, eseguire dal checkout. `finalists.json` è il file riportato nella [riproduzione dello studio dei codec](wire-optimization-study.md#riproduzione).

```sh
mvn package
git show d117074:web/qr-image.mjs > /tmp/f24q-qr-image-baseline.mjs
node research/wire/acquisition.mjs tune /tmp/f24q-tune target/f24q-1.0.0.jar /tmp/f24q-qr-image-baseline.mjs
node research/wire/acquisition.mjs curve /tmp/f24q-curve target/f24q-1.0.0.jar /tmp/f24q-qr-image-baseline.mjs
node research/wire/acquisition.mjs formats /tmp/f24q-ottica-formati target/f24q-1.0.0.jar /tmp/f24q-qr-image-baseline.mjs /percorso/finalists.json
node research/wire/acquisition.mjs profile /tmp/f24q-profilo target/f24q-1.0.0.jar /tmp/f24q-qr-image-baseline.mjs
```

I dati finali incorporano due riesecuzioni mirate. Il profilo prospettico è stato rigenerato proiettando in una tela intermedia, poi ruotando l’immagine intera, per eliminare l’interpolazione dei bordi di ciascuna riga. Al pannello dei livelli sono stati aggiunti i due lati più grandi per lo stressogeno. Lo strumento riproduce direttamente entrambi gli aggiornamenti. I tempi possono variare secondo il carico del computer.

## Confronto su monitor e carta

Il kit nella distribuzione è in `output/pdf/f24q-1.0.0/confronto-ottico/`. Contiene PNG originali, le versioni QR, la quiet zone di quattro moduli e un foglio A4 HTML. I due stressogeni sono affiancati a 60 mm complessivi, il normale F24Q2 è a 45 mm. Aprire `index.html` e acquisire un simbolo per volta, prima F24Q1 e poi F24Q2. Per carta stampare al 100%, controllare la linea da 100 mm e ripetere. Il kit è facoltativo per la revisione del branch. Le quattro letture fisiche restano fuori dai risultati di questa campagna.
