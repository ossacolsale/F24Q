# Verifiche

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
