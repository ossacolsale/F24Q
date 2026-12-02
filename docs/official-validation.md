# Convalida ufficiale F24A0

## Provenienza dei validatori

Il 24 novembre 2026 i due mirror HTTPS Linux di Desktop Telematico 1.4.0
hanno fallito la verifica della catena di certificazione TLS
(`curl` 60, emittente locale non reperibile). Gli endpoint
`ws.agenziaentrate.it` e `iws.agenziaentrate.it` non hanno accettato
la connessione sulla porta 443. Il repository ufficiale
`jws.agenziaentrate.it` ha invece fornito la tabella delle associazioni,
l'indice, il JAR F24A0 e la libreria di supporto con TLS verificato.
URL e SHA-256 sono nel [manifest](external-corpus.json).
[Distribuzione Desktop Telematico](https://telematici.agenziaentrate.gov.it/Main/Desktop.jsp)
· [Specifiche dei controlli autonomi § 4 e § 7](https://telematici.agenziaentrate.gov.it/pdf/SpecificheTecnicheControlli.pdf)

L'indice dichiarava **7.4.7 del 16 novembre 2026**. Il diagnostico
e la classe del binario ricevuto riportano **7.4.6 del 12 novembre 2026**.
Un nuovo download con richiesta senza cache ha restituito gli stessi
byte. `jarsigner -verify` ha verificato il JAR con avvisi sul timestamp
e sulla lettura di alcune voci via JarInputStream. I risultati sotto
riguardano la versione eseguita. L'interfaccia grafica Desktop Telematico
e il binario 7.4.7 restano da verificare.
[Indice ufficiale](https://jws.agenziaentrate.it/telematicoControlliAssoSoftware/indice.json)
· [Avviso AdE 7.4.6](https://telematici.agenziaentrate.gov.it/Main/Avviso?id=20261112135937)

## Esiti del controllo autonomo 7.4.6

Linux, OpenJDK 25.0.5.1. Solo diagnostico con due argomenti
(`input` e `dgn`). Nessuna trasmissione, login o autenticazione completata.
Il primo tentativo con il terzo argomento `.dcm` ha attivato internamente
la preparazione del file controllato. La scrittura del file hash è stata
bloccata dal filesystem e quel risultato è stato scartato. I controlli
qui registrati usano la modalità di solo diagnostico.

| Campione | Risultato | SHA-256 fornitura | SHA-256 diagnostico |
|---|---|---|---|
| `f24q-golden.txt`, F24Q contribuente | Positivo. Una delega, saldo 123450 centesimi. | `4645b9c514ed2e081b512fe0ff29ac128e0b04ef1e2865898911da7e99a022b4` | `bf49a75c5fe6a536f09c3106cefceff1ee42c69f9a6e43ac91def293c62b6039` |
| `f24q-cum.txt`, F24Q intermediario Y | Positivo. Due gruppi con una delega ciascuno, saldo aggregato 246900 centesimi, coordinate da impostare in fase successiva. | `d6d38af622119ff6f511782ebdd42ecb2986effefd21400901ca157340d2a2d5` | `00b10a389ae55f2e522f7119c275a418cd02b523e02214e6077760df407c974a` |
| `tal-direct-0.txt` | Negativo. A 84 e A 211 a spazi anziché in formato numerico. | `dcc2093cdbc2b95aae2e3669ea173749705a988d80087ba2268d86bdbdf180e6` | `b4771c4190f37c86d680f405ad37e3ff785a8402de7303e9dcdc3517b9156738` |
| `tal-direct-1.txt` | Negativo. Stessi campi della testata A. | `4ecea51f100ba3ec06a273cd05de43ff5021ff98b4959cb3932bc43b69968629` | `a088ef4683e253c03236a997b2c51eaf9ce9c64376b86198522c7beafede1a5d` |
| `tal-inter.txt` | Negativo. Stessi campi della testata A. | `6fff98899ae8d59095dc9d90afb5c6a8b671ebba4cfe61357bc3e50851b50a9d` | `9af8b61f4736a6c19f46886814877ee48ceabbfc9d94a3319aec908d1d72b55c` |

Per riprodurre le prove, partire dai file nel [corpus locale](external-corpus.md).
Acquisire `ControlliF24A0.jar` e `SuppTelem.jar` dal manifest.
Il campione contribuente si ottiene copiando
`src/test/resources/it/f24q/f24a0-2015-golden.f24`
in `f24q-golden.txt`. Per il cumulativo usare due copie di
`examples/f24a0-contribuente.json` come array JSON. Nel secondo elemento
sostituire soltanto l'anagrafica con il contribuente sintetico
`SNTCLD80A02H501P`, cognome SINTETICO, nome COLLAUDO, sesso M,
nato il 2 gennaio 1980 a ROMA (RM). Il contesto ha il contribuente
del primo elemento come `fornitore`, `origine: "Y"`,
`accettaAddebitoIntermediario: true` e due `gruppi` con
`numeroDeleghe: 1` ciascuno. Convertire l'array da `json-batch` a
`f24a0-intermediario-2015` con il contesto.

```bash
cd "$CORPUS"
CP=ControlliF24A0.jar:SuppTelem.jar
java -Djava.awt.headless=true -cp "$CP" finanze.BQJCB102.main.CtrlFile \
  f24q-golden.txt f24q-solo.dgn
java -Djava.awt.headless=true -cp "$CP" finanze.BQJCB102.generale.MakeDgn f24q-solo.dgn
```

Per gli altri campioni cambiare nome del file in ingresso e del
diagnostico. Leggere l'esito nel `.wri` generato da `MakeDgn`.
I due positivi motivano `sample-passed` nel catalogo sperimentale.
Rimangono aperti il controllo sui profili completi, l'accettazione
da parte dei canali e la corrispondenza con le specifiche correnti.

## Procedura su una postazione con Desktop Telematico

1. Aprire Desktop Telematico. Nel gestore delle applicazioni verificare che
   siano installati Entratel e **Controlli per F24 Telematici (F24A0)**.
   Registrare la versione effettivamente installata.
2. Generare un file sintetico nella variante desiderata con la
   [guida F24Q](user-guide.md). Conservare il file originale e il suo hash.
   Usare esclusivamente **Documenti → Controlla → Singolo file** in Entratel.
3. Selezionare il file con **Sfoglia**, verificare che il tipo di documento
   sia **F24A0** e selezionare **Solo controllo**, se l'opzione è disponibile.
   Avviare il controllo. La procedura termina con la lettura del diagnostico.
4. Aprire il diagnostico prodotto dal controllo (tipicamente `.dgn`) con
   Desktop Telematico. Registrare il numero di documenti controllati,
   gli scarti, i codici di errore, la versione e l'ambiente. Per certificare
   un profilo controllare entrambi i sensi su esempi della stessa versione
   e verificare ogni delega, anche nelle forniture cumulative.
5. Conservare il diagnostico originale in locale. Con F24Q si può registrare
   l'esito dichiarato e collegarlo all'hash della fornitura e dell'evidenza.

[Manuale Entratel, § 8.2.1](https://telematici.agenziaentrate.gov.it/pdf/Manuale_Utente_Entratel.pdf)

```bash
java -jar "$JAR" check-report record f24a0-contribuente-2015 prova.f24 7.4.6 \
  not-run esito-locale.json
java -jar "$JAR" check-report verify esito-locale.json prova.f24 --json
```

Dopo un controllo effettivo, registrare `passed` o `failed` in un file
nuovo e aggiungere `--evidence percorso.dgn` a entrambi i comandi. La
verifica degli hash attesta la corrispondenza dei file alla registrazione.
F24Q conserva l'esito come `declared` perché il contenuto del diagnostico
è interpretato dall'operatore. La convalida strutturale F24Q, il controllo
formale AdE, l'accettazione di una delega da parte del canale e l'effettivo
addebito sono esiti distinti. F24Q si limita alla preparazione offline.

## Batteria automatizzata F24A0 7.4.6

```bash
JAR=target/f24q-1.0.0.jar
ADE_JARS=$(mktemp -d)
python3 scripts/acquire-corpus.py "$ADE_JARS" ControlliF24A0.jar SuppTelem.jar
python3 scripts/check-ade.py --jar-dir "$ADE_JARS" --work target/ade-singolo \
  src/test/resources/it/f24q/f24a0-2015-golden.f24
python3 scripts/collaudo-ade.py --jar "$JAR" --jar-dir "$ADE_JARS" --work target/ade-batteria
```

### Metodo e risultati

Seed `240031`, 115 coppie ammissibili secondo i vincoli del generatore,
36 casi parametrici più un caso mirato per versante e identificativo
operazione. I casi coprono PF/PG, ER/RG/EL, 1/2/5/10 righi, regioni,
comuni, IMU, compensazione, rateazione e origini diretto, E e Y.
L'origine E usa saldo zero. Le forniture sono omogenee per profilo,
con più deleghe e, per E e Y, con più contribuenti. Se uno scarto non
ha un indice univoco, si rigenerano forniture più piccole, inclusi
testata, progressivi, saldi e contatori. Ogni caso passa attraverso
JSON → QR → F24A0 → import e confronto fiscale. La riscrittura
byte per byte controlla anche il contesto. Codici basati sugli esempi
di compilazione dell'Agenzia. [Codici tributo AdE](https://www1.agenziaentrate.gov.it/servizi/codici/ricerca/Ricorrenti.php)

| Confronto | Casi |
|---|---:|
| F24Q e AdE accettano | 37 |
| F24Q e AdE rifiutano | 8 |
| AdE accetta con avvertimenti, F24Q rifiuta | 1 |
| Solo F24Q accetta nella batteria finale | 0 |
| Indeterminati nella batteria finale | 0 |

Il filler A 2 ha prodotto un avvertimento AdE. F24Q conserva il
rifiuto previsto dalla specifica. Il diagnostico breve per tracciati
incompleti viene riconosciuto come negativo solo con intestazione del
modulo nota e messaggio esplicito. Una prima prova aveva usato un CF
dimostrativo PG con cifra di controllo coerente ma scartato da AdE in
A 23 o M 2. Il generatore usa ora un identificativo sintetico accettato
formalmente dal modulo. F24Q verifica forma e cifra di controllo,
mentre il controllo ministeriale applica ulteriori regole anagrafiche.
Il riepilogo AdE può aggregare più deleghe in un pagamento per gruppo M.
Il report attribuisce importi alla singola delega quando la
granularità del diagnostico lo consente.

Il caso con codice ufficio e codice atto è documentato nella [verifica A196](#caso-a196-in-rc5). Per l’origine E a saldo positivo resta necessario un campione autorizzato. L'esito ministeriale riguarda i
campioni processati e non dimostra accettazione o pagamento.

`collaudo-ade.py` restituisce 1 per regressioni, esiti inattesi o
indeterminati. Per i 37 casi positivi richiede esito positivo senza
avvertimenti e totale più data coerenti. Distingue la verifica della
fornitura dal riscontro per delega o per gruppo M. Se il diagnostico
mostra soltanto un importo aggregato, la verifica individuale resta
assente per le deleghe di quel gruppo. Per le nove mutazioni attende
otto rifiuti e un avvertimento AdE sul filler, con rifiuto locale in
tutti i casi. La CLI del controllore singolo usa 0 per positivo, 1 per
negativo, 2 per indeterminato e 3 per soli esiti con avvertimenti o
positivi e avvertimenti. In caso di esiti misti hanno precedenza
indeterminato e negativo.

Prima di riusare la cache, lo script verifica identità di input e
validatore, presenza e hash di entrambi i diagnostici e uguaglianza
fra esito salvato ed esito ricavato nuovamente dai diagnostici.
Il report JSON espone contatori e posizioni senza riportare righe
diagnostiche che potrebbero contenere dati fiscali. Gli originali
restano nelle cartelle locali di lavoro.

Per la riesecuzione rc.4 sono stati riusati 14 diagnostici compatibili.
Risultato della batteria: 37 accettazioni, 8 rifiuti concordi e
l'avvertimento previsto sul filler. Nessuna regressione. Il diagnostico
fornisce un riscontro individuale per 5 deleghe e un riscontro
aggregato per le altre.

### Altri casi sintetici

| Caso | Verifica |
|---|---|
| Semplificato statico AdE, dieci righi | AdE positivo. PDF → QR → F24A0 contribuente e riscontro del dato originario. |
| Tributo 4001 | AdE positivo. Codice atto dimostrativo e rateazione nell'esempio ufficiale. Il codice ufficio è lasciato assente come indicato dalla fonte. |
| Tributo 3912 | AdE positivo. Detrazione nel caso dimostrativo con ente H501, seconda rata e un immobile. |
| Limiti strutturali locali | 6 slot ER, 4 RG, 4 EL. Il test esercita detrazione da 15 cifre e identificativo da 18 caratteri, oltre ai rifiuti immediatamente oltre limite. |

[Compilazione 4001](https://www1.agenziaentrate.gov.it/servizi/codici/ricerca/SezioneErario.php?CT=4001&Ord=1488) ·
[Compilazione 3912](https://www1.agenziaentrate.gov.it/servizi/codici/ricerca/SezioneEntiLocali.php?CT=3912&Ord=1322)

Per un caso positivo con codice ufficio serve un esempio applicabile
al profilo storico con riferimenti verificati. Per l'intermediario E
a saldo positivo servono coordinate dimostrative autorizzate. Il
CBI F4 storico resta sperimentale. Queste prove non certificano la
compatibilità generale con F24A0 né accettazione o pagamento.

## Caso A196 in rc.5

Il 26 novembre 2026 l'indice ufficiale e il binario scaricato due volte con
TLS verificato concordano su **7.4.8 del 25 novembre 2026**. La firma SOGEI
è stata verificata con lo stesso fingerprint bloccato nello script. Gli
hash ammessi per 7.4.8 e il supporto sono nel [manifest](external-corpus.json).
Restano validi gli esiti precedentemente documentati per 7.4.6.
[Indice dei controlli AdE](https://jws.agenziaentrate.it/telematicoControlliAssoSoftware/indice.json)

Il vettore sintetico usa A196, RCB, atto `01068360021`, anno 2024,
debito e saldo di 600000 centesimi, rateazione assente. L'anagrafica e
la data di versamento dimostrativa (16 dicembre 2026) provengono
dall'esempio F24Q.
[Scheda AdE A196](https://www1.agenziaentrate.gov.it/servizi/codici/ricerca/SezioneErario.php?CT=A196&Ord=0111&Q1=&Q2=PER+DEFINIZIONE+DELL%27ACCERTAMENTO&Q3=&Q4=)

```bash
java -jar "$JAR" convert json examples/f24a0-atto-a196.json qr-text a196.qr
java -jar "$JAR" convert qr-text a196.qr f24a0-contribuente-2015 a196.f24
java -jar "$JAR" compare json examples/f24a0-atto-a196.json f24a0-contribuente-2015 a196.f24 --json
python3 scripts/check-ade.py --jar-dir "$JARS" --work "$DIAGNOSTICA" a196.f24
```

`JARS` e `DIAGNOSTICA` indicano directory private esterne. Acquisire
`ControlliF24A0.jar` e `SuppTelem.jar` dai due URL ufficiali nel manifest.
In presenza di un hash nuovo, ricontrollare fonte, versione e firma prima
di aggiornare il manifest. Lo script seleziona l'interprete atteso in base
all'hash del modulo e verifica entrambi i diagnostici.

| Controllo | Riscontro |
| --- | --- |
| JSON → QR → F24A0 → confronto | Dati coincidenti |
| Solo diagnostico, OpenJDK 25.0.5.1 | Positivo. Zero errori e avvertimenti. Una delega elencata per il 16 dicembre 2026, 600000 centesimi. |
| SHA-256 fornitura | `e3adde21c12069501eacd9c2696a64a5e3a5bdde9af7d64a2f3a669a346d4320` |
| SHA-256 DGN | `717546b1cd1a20c0812594a3b746b7dd9e6d5bc38ab6388cca933209ccfa9129` |
| SHA-256 WRI | `48d8bb7b218ffafbdc3a166a711a73ee14d38f921632dd783811220fa83f8ac7` |

La prova ha usato solo il modulo autonomo in modalità diagnostica.
L'interfaccia Desktop Telematico e la batteria precedente con 7.4.8
restano da eseguire quando pertinenti. Il caso intermediario E con
saldo positivo richiede coordinate dimostrative autorizzate.

## Verifica mirata del 29 novembre 2026

L’indice, il modulo 7.4.8 e il JAR di supporto sono stati nuovamente
acquisiti via HTTPS e coincidono con gli SHA-256 registrati nel [manifest](external-corpus.json).
Lo script ha verificato le firme SOGEI e ha eseguito il solo
diagnostico con OpenJDK 25.0.5.1. Quattro campioni sintetici hanno dato
esito positivo con zero errori e zero avvertimenti.

| Campione | Saldi elencati in centesimi | SHA-256 fornitura |
|---|---|---|
| Golden contribuente indipendente | 123450 | `4645b9c514ed2e081b512fe0ff29ac128e0b04ef1e2865898911da7e99a022b4` |
| Contribuente A196 con ufficio e atto | 600000 | `e3adde21c12069501eacd9c2696a64a5e3a5bdde9af7d64a2f3a669a346d4320` |
| Intermediario Y, due contribuenti in due gruppi M | 123450, 123450 | `d6d38af622119ff6f511782ebdd42ecb2986effefd21400901ca157340d2a2d5` |
| Intermediario E, due righi ER/EL con saldo zero | 0 | `1c7d3601533b1a6458c017b454417d1e7530edc74d78998007c1cdab2719b25a` |

Per riprodurre Y, segui la ricetta cumulativa sopra. Per E, usa
`delegation(('PF', 'E', 2, 'mista', 'zero', '0101'), random.Random(SEED))`
da `scripts/collaudo-ade.py`, con il contribuente di `BASE` come
fornitore, `origine` E e un gruppo da una delega. Importa le forniture
con gli ID `-2015`, confronta il contenuto fiscale e usa `extract` per
generare il QR di una delega. La verifica attesta i quattro campioni
dei profili storici. Restano distinti il caso E a saldo positivo,
la convalida di una specifica vigente e l’accettazione del canale.
