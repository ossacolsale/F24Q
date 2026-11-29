# Verifiche

## Chiusura F24Q2 e collaudo ottico · 29 novembre 2026

Java 17 con `mvn package` ha superato 41 test. Cinque controlli del corpus esterno e il PDF Genzano sono stati saltati. I 5 test Python e i 3 test web con Firefox 146.0.1 sono superati. La suite web conserva tutte le nove scene originali per entrambi i wire. Verifica inoltre foto, fotocamera sintetica, integrità CRC, revisione, file sovradimensionati, esportazione JSON/XML e rigenerazione del QR.

Il Conformance Kit comprende anche un vettore Node ↔ Java con caratteri Unicode supplementari vicino al limite del modello. Il confronto ottico, i valori di prestazione e le istruzioni del kit da 60 mm sono nelle [prove di acquisizione](acquisizione-ottica.md).

## Consolidamento F24Q2 e Integration SDK · 29 novembre 2026

| Controllo | Esito |
|---|---|
| Java 17, `mvn package` | 40 test superati e 6 saltati, di cui 5 per il corpus esterno e 1 per il PDF Genzano. Il fondo semplificato fornito localmente ha consentito le prove PDF mirate. |
| Python e Firefox headless | 5 test Python e 3 test web superati. Il lettore web ha recuperato entrambi i wire e ha scambiato PNG, testo, XML e JSON con Java. Nelle nove scene web di regressione, i due percorsi foto e fotocamera hanno letto 9/9 per F24Q1 e 8/9 per F24Q2. Il caso F24Q2 denso al centro, ridotto a 302 pixel, è il limite osservato in quella batteria. |
| Distribuzione estratta | Verificati hash, esempio Java con la libreria, installazione npm, tipi TypeScript, esempio Node con interi a 64 bit, esempio browser, conversioni CLI e confronto con i vettori indipendenti. |

Le altre scene sintetiche, in cui F24Q2 migliora i tassi aggregati con entrambi i lettori, sono nello [studio dei codec](wire-optimization-study.md). I collaudi fisici sono facoltativi. I profili correnti congelati restano descritti nella [matrice](interoperability-matrix.md).

## Perimetro del pilota offline · 29 novembre 2026

I convertitori integrati sono descritti nella [matrice di interoperabilità](interoperability-matrix.md). La build Maven con Java 17 ha superato 36 test, con 6 prove esterne saltate. Sono stati verificati il percorso QR → PDF semplificato → QR e la ricostruzione F24EP a saldo zero tramite il pacchetto estratto. I riscontri AdE riguardano i campioni documentati. [F24A0](official-validation.md#verifica-mirata-del-29-novembre-2026) · [F24EP](f24ep.md#riscontri-del-29-novembre-2026)

Per decisione del maintainer, il pilota e la revisione complessiva su `main` procedono senza ulteriori collaudi fisici su smartphone. Le prove fisiche storiche restano documentate. La procedura riportata sotto è disponibile per eventuali prove future.

## Consolidamento software 1.0.0 · 26 novembre 2026

Il maintainer ha riferito che nello stressogeno reale il QR doveva superare di molto i bordi del mirino rc.5. La nuova anteprima usa tutto il video con proporzioni conservate. Le letture complete e i tentativi centrali elaborano le dimensioni native del video. La scena resta interamente visibile anche durante il tentativo centrale.

| Controllo locale | Esito |
|---|---|
| Maven con corpus e fixture Genzano | 37 test Java superati, zero saltati. Include PDF sintetici compilati, PDF Tax Automation Lab, confronti delle copie, vettori storici e rifiuti. |
| Python | 5 test superati sul server statico e sugli strumenti di controllo. |
| Firefox 146.0.1, Playwright 1.58.2 | 2 test web superati. Nove scene da 1920 × 1080 hanno restituito l’intero testo con i percorsi fotocamera e foto, inclusi simboli di 1064 e 1040 pixel ai bordi. Il caso stressogeno al bordo richiede un ulteriore tentativo fotografico a 1050 pixel. |
| Ciclo acquisizione e scambio | In un flusso video sintetico un QR estraneo e uno con prefisso valido ma dati corrotti sono seguiti da una delega valida e la traccia viene chiusa all’acquisizione. PNG, testo, XML e JSON riletti da Java. Verificate revisione, importi oltre 2⁵³, errori di inserimento e assenza di richieste remote della pagina. |
| Distribuzione estratta | Verificati SHA-256 di ogni file e sei confronti integrali con gli originali (due deleghe × PNG, testo QR e XML). Il profilo PDF richiede il fondo giusto e rifiuta copie assenti o diverse. Il server HTTPS dell’archivio ha servito nove risorse identiche ai file e ha respinto tre percorsi non pubblici. |
| Allegati e licenze | Verificati i riferimenti interni e le ancore Markdown, la corrispondenza tra campi, tipi e obbligatorietà dei due schemi, le fixture JSON/XML e le risorse SVG. Controllate visivamente le due pagine PDF e la copertina. |
| Controllo dei materiali | Esaminati l’elenco esplicito dei file, la provenienza delle fixture e il JAR annidato. Ricercati chiavi private, certificati, token riconoscibili e coordinate bancarie italiane. L’unica coordinata in chiaro rilevata appartiene al generatore di test con identificativi bancari a zero. Le firme testuali e la revisione della provenienza hanno portata circoscritta. |

Per riprodurre dal checkout eseguire i comandi seguenti. Per includere i test esterni nella build Maven, usare le proprietà indicate nel [corpus](external-corpus.md) e nel [collaudo Genzano](rc3.md#semplificato-editabile). Playwright richiede Firefox nella versione del lockfile. La CI installa il browser e verifica il pacchetto senza pubblicarlo.

```sh
mvn package
python3 -m unittest discover -s scripts/tests
npm ci --ignore-scripts --prefix web
npm test --prefix web
python3 scripts/assembla-release.py
(cd target && sha256sum -c f24q-1.0.0.sha256)
```

Lo ZIP contiene un JAR eseguibile e un’app web già pronta. Per ricompilare Java usare il checkout completo. Dopo l’estrazione `sha256sum -c SHA256SUMS` verifica i singoli file. Il kit in `output/pdf/f24q-1.0.0/` contiene i due QR e fogli HTML stampabili al 100%. Il maintainer può riusare direttamente i due PDF già stampati della rc.5.

### Procedura facoltativa per prove su smartphone

1. Sul computer avvia `python3 scripts/serve-web.py --bind 192.168.1.10 --port 8443`, sostituendo l’IP LAN coperto dal certificato. Sul telefono apri l’URL HTTPS indicato, ricarica la pagina e scegli **Attiva fotocamera**.
2. Acquisisci dal vivo prima il normale, poi lo stressogeno. Avvicinati lentamente mantenendo tutto il bordo bianco, attendi la messa a fuoco e limita riflessi e movimento. Per ciascuno verifica le dieci righe e salva il JSON come `normale-letto.json` e `stress-letto.json`. Annota telefono, browser, supporto, numero di tentativi ed esito. Una foto riuscita dopo un insuccesso dal vivo va registrata separatamente.
3. Copia i due JSON sul computer. Dalla radice del pacchetto esegui il confronto integrale qui sotto in una shell POSIX. La CLI valida ogni documento e lo riscrive in forma canonica. Il comando deve stampare due conferme, inclusi i campi facoltativi e la provenienza. Annota eventuali difficoltà d’inquadratura insieme all’esito della prova.

```sh
staging=$(mktemp -d)
verifica() {
  java -jar target/f24q-1.0.0.jar convert json "$2" json "$staging/$1-atteso.json" &&
  java -jar target/f24q-1.0.0.jar convert json "$3" json "$staging/$1-letto.json" &&
  cmp "$staging/$1-atteso.json" "$staging/$1-letto.json" &&
  echo "$1 verificato integralmente"
}
verifica normale examples/f24-semplificato-10.json normale-letto.json &&
verifica stress src/test/resources/it/f24q/stress.json stress-letto.json
```

## Versione candidata 1.0.0-rc.2

Il 22 novembre 2026, con Java 17 e Maven 3.9.12, `mvn clean verify` e
`mvn package` si sono conclusi con 24 test JUnit superati ciascuno.
GitHub Actions esegue la stessa compilazione e verifica su Java 17.

- I vettori QR v1 preesistenti restano leggibili. Sono coperti zeri
  iniziali, Unicode, CRC, payload danneggiato e limite di espansione.
- Il caso F24A0 contribuente riproduce byte per byte un golden di
  7.600 byte costruito indipendentemente dalle tabelle dell'allegato 1.
  SHA-256 `4645b9c514ed2e081b512fe0ff29ac128e0b04ef1e2865898911da7e99a022b4`.
  I test includono 10 righi misti, crediti, saldo zero, importi ai limiti,
  coobbligato, progressivi M/V in forniture cumulative e fallimenti di formato.
- Per CBI F4 storico sono verificati progressivi, lunghezze e posizioni
  dei record, saldi ER/RG/EL, più deleghe, contesto indipendente dal QR
  e rifiuto di riferimenti non mappati.
- Per il PDF sono verificati un fronte demo coerente, il rifiuto di un
  fronte alterato, la rilettura del QR e l'importazione AcroForm con confronto
  dell'aspetto. Una fixture con valore interattivo diverso da quello
  visibile viene rifiutata.
- Dal JAR è stato eseguito il percorso JSON → QR → F24A0 storico →
  QR PNG → confronto, oltre alla lettura di un PDF con dieci righi e
  alla verifica degli hash di un esito registrato come `not-run`.

I controlli fiscali locali coprono forma, cifra di controllo, codice
omocodico e coerenza con sesso/data quando presenti. Non consultano
anagrafe, tabelle tributo o regole correnti di compensazione. I profili
storici verificano anche le regole strutturali di tracciato descritte
nella [mappatura](field-mapping.md).

## Corpus esterno del 24 novembre 2026

Le prove JUnit in `ExternalCorpusTest` confrontano gli export Tax
Automation Lab con le posizioni della specifica e con l'output F24Q.
Verificano i valori letti da quattro PDF del generatore e i rifiuti
per campi fuori profilo, totale alterato, copie discordanti e layout
estranei. Sono riproducibili con `mvn -Df24q.corpus=/percorso package`.
Il 24 novembre 2026 su OpenJDK 17.0.21.1 e Maven 3.9.12 il comando
ha superato tutti i 29 test, inclusi i cinque sul corpus.
Senza la proprietà la suite esegue le prove che usano i file del progetto.
Fonti, esiti e dati attesi sono nel [corpus](external-corpus.md).
Il controllo autonomo AdE e i suoi diagnostici sono descritti in
[Convalida ufficiale](official-validation.md).

## Esiti su carta precedenti alla versione Java

- Tre QR da 12,3 mm stampati sul fronte hanno dato una lettura inaffidabile.
- I due QR singoli delle prove successive hanno restituito integralmente il
  contenuto atteso. Il segmento nominale da 100 mm misurava 94 mm.
- Il QR SX da 82,5 mm sul retro ha restituito tutti i 2.577 caratteri.
- Nella prova A4 di riduzione, il QR SX più piccolo era di 49,5 mm includendo
  la quiet zone. È stato letto integralmente da un telefono a poco meno di
  45 mm misurati sul foglio, come riportato dall'utente.

Le prove fisiche riguardano il prefisso di collaudo SX. Resta da verificare
su carta il QR della versione Java e da misurare la ripetibilità. La
compatibilità ufficiale con i canali di versamento richiede prove ulteriori
descritte nelle [fonti](sources.md).

Il prototipo Python, la modulistica storica, la documentazione del benchmark
e gli artefatti di collaudo restano consultabili nella revisione
[9a46384](https://github.com/ossacolsale/F24Q/tree/9a46384).

## Versione candidata 1.0.0-rc.3

Il [collaudo rc.3](rc3.md) aggiunge la batteria AdE deterministica,
lo scambio XML/JSON/QR, il batch e la verifica delle copie Genzano.
Il 24 novembre 2026 la build Maven con corpus e PDF sintetico Genzano
ha eseguito 32 test, tutti superati.

## Versione candidata 1.0.0-rc.4

Il 24 novembre 2026 Maven ha superato 35 test con corpus e fixture
Genzano, la suite Python ha superato 3 test e la suite web 2.
La suite browser ha letto un PNG prodotto da Java e Java ha riletto
PNG, testo, XML e JSON prodotti dal browser. Tre nuovi campioni
sono risultati positivi nel modulo AdE 7.4.6 e i 14 diagnostici
precedenti sono stati verificati in cache. [Dettagli e riproduzione](rc4.md)
