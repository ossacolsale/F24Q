# F24Q 1.0.0-rc.3

## Collaudo ministeriale riproducibile

Il 24 novembre 2026 l'endpoint ufficiale, interrogato con TLS e richiesta
senza cache, ha restituito lo stesso SHA-256 del JAR 7.4.6 del manifest.
L'indice indica 7.4.7. La prova usa il binario effettivamente disponibile.
Il download dei JAR avviene separatamente dai test. Lo script verifica gli
hash documentati, la firma con `jarsigner -verify -strict` e l'impronta del
firmatario SOGEI. Una revisione futura richiede l'aggiornamento verificato
del manifest e dell'interprete. [Provenienza e limiti](official-validation.md)

```bash
JAR=target/f24q-1.0.0-rc.3.jar
ADE_JARS=$(mktemp -d)
python3 scripts/acquire-corpus.py "$ADE_JARS" ControlliF24A0.jar SuppTelem.jar
python3 scripts/check-ade.py --jar-dir "$ADE_JARS" --work target/ade-singolo \
  src/test/resources/it/f24q/f24a0-2015-golden.f24
python3 scripts/collaudo-ade.py --jar "$JAR" --jar-dir "$ADE_JARS" --work target/ade-batteria
```

Sono usati esclusivamente `CtrlFile input dgn` e `MakeDgn dgn`. I processi
sono limitati in durata, memoria JVM e dimensione dei file. Il risultato
si ricava dal diagnostico e dalla sua versione. Un file senza esito
riconoscibile è indeterminato. `check-ade.py` restituisce 0 per esiti
positivi o con avvertimenti, 1 se almeno un file risulta negativo, 2 in
caso di esito indeterminato o errore d'infrastruttura. Il report JSON
riporta evidenze e relativi hash. La cache include input, JAR, firma,
versione, modalità, ambiente e revisione dell'interprete. Gli indeterminati
vengono rieseguiti. I JAR dell'Agenzia restano nella directory locale.

### Batteria eseguita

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

Restano da esercitare un caso positivo con codice ufficio e codice atto
verificabili da una fonte indipendente e un saldo positivo per l'origine E
con coordinate di collaudo autorizzate. L'esito ministeriale riguarda i
campioni processati e non dimostra accettazione o pagamento.

## XML e API

Il formato `xml` usa radice `f24q`, namespace `urn:f24q:documento:1`,
campo `schemaVersion` pari a 1, elementi con gli stessi nomi del JSON
e un elemento `riga` per ogni rigo dentro `righe`. Il protocollo
QR rimane v1. Gli schemi sono nel JAR e in sorgente.
[XSD](../src/main/resources/it/f24q/schema/f24q-v1.xsd) ·
[JSON Schema](../src/main/resources/it/f24q/schema/f24q-v1.schema.json)

L'XML F24Q è un formato nativo locale e non appartiene ai tracciati AdE,
CBI o SISTER. L'XML accetta fino a 128 KiB e una profondità massima di
otto elementi. DTD, entità esterne e accessi di rete sono disabilitati.
Nei campi testuali liberi `encoding="base64"` rappresenta UTF-8 quando
un carattere del modello v1 è escluso da XML 1.0. Il validatore Java
verifica anche la lunghezza UTF-16, i caratteri di controllo, la validità
del calendario, la presenza di un solo importo per rigo e il saldo.
Gli schemi strutturali non sostituiscono il validatore applicativo.

L'API Java 17 è `it.f24q.F24Q` con i metodi `leggi`, `scrivi`,
`differenze` ed `esportaDocumenti`. Il JAR include Jackson. `Documenti`
espone le deleghe e il contesto del canale, da custodire e passare
separatamente quando si riscrive una fornitura telematica.

```java
var deleghe = it.f24q.F24Q.leggi("auto", java.nio.file.Files.readAllBytes(input), null);
byte[] xml = it.f24q.F24Q.scrivi("xml", deleghe);
it.f24q.F24Q.esportaDocumenti(deleghe, output, false);
```

## Semplificato editabile

`pdf-acroform` riconosce senza mappa il layout Genzano verificato
da sfondi e geometria dei widget. Legge fino a dieci righi, controlla
i totali e verifica che i valori interattivi concordino con l'aspetto
delle due copie. Campi di banca valorizzati, valori non rappresentabili,
aspetti mancanti, cifratura e copie incoerenti causano un rifiuto.
Il modello sorgente Genzano è protetto. Il collaudo usa una copia
locale sintetica di compilazione, riprodotta a partire dalla fonte
con l'hash verificato. Il layout statico AdE è usato in `pdf-demo`.
Il percorso Genzano → QR → F24A0 della delega da dieci righi ha dato
esito positivo nel modulo AdE 7.4.6.
Le varianti piatte del semplificato senza QR restano fuori dall'import,
in attesa di un layout compilato verificabile.

```bash
CORPUS=/percorso/al/corpus
java -cp "$JAR" scripts/CompilaSemplificato.java "$CORPUS/genzano" \
  examples/f24-semplificato-10.json target/genzano-sintetico.pdf
java -jar "$JAR" convert auto target/genzano-sintetico.pdf qr-text target/genzano-qr.txt
java -jar "$JAR" convert qr-text target/genzano-qr.txt f24a0-contribuente-2015 target/genzano.f24
python3 scripts/check-ade.py --jar-dir "$ADE_JARS" --work target/ade-pdf target/genzano.f24
mvn -Df24q.corpus="$CORPUS" -Df24q.genzanoFixture=target/genzano-sintetico.pdf package
```

## Stampa e pacchetto

```bash
python3 scripts/kit-stampa.py "$JAR" target/kit-stampa --template /percorso/modello.pdf
java -jar "$JAR" compare json target/kit-stampa/semplificato-10.json qr-text testo-dal-telefono.txt
```

Il kit comprende i due PDF A4 dimostrativi, JSON, XML, PNG, testo
QR e un manifest. Stampare al 100% in duplex sul lato lungo e
misurare la linea da 100 mm fra le tacche. Il QR unico sul retro
usa moduli da 0,40 mm e quattro moduli di quiet zone per lato.

| Kit | QR | Simbolo | Con quiet zone | Caratteri |
|---|---:|---:|---:|---:|
| Semplificato, 10 righi | 16 | 32,4 mm | 35,6 mm | 609 |
| Stress | 33 | 59,6 mm | 62,8 mm | 2348 |

Il retro elenca i campi che il fronte non può rappresentare. Entrambi
i documenti sono dimostrativi e non pagabili. La prova su carta resta
da eseguire. Il pacchetto locale contiene anche il JAR, gli schemi,
i vettori, gli esempi F24A0 e gli script. I PDF o JAR di terzi acquisiti
per il collaudo non fanno parte del pacchetto.

## CBI F4

Il riferimento pubblico acquisito è CBI-F24-001 6.15, § 7.1.
Per estendere i riferimenti tributo servono SIA-RI-VEUN 001 applicabile
alla data, Appendice R con R.1 (formalizzazione) e R.2 (tabelle codici),
oltre all'Appendice T per ufficio e atto. Servono anche il profilo F4
vigente per l'istituto e un campione F4/EF indipendente con righi
ER/RG/EL, saldo e riferimenti validati. L'istituto deve verificare
lunghezze, campi obbligatori del suo profilo, coordinate di prova,
riferimenti per tributo, esiti e rifiuti. Queste evidenze mancano.
L'adattatore storico rimane disponibile per prove offline.
[Specifica storica CBI](https://babons.it/wp-content/uploads/CBI-F24.pdf)
