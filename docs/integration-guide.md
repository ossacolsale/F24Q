# Integra F24Q

L’Integration SDK riusa il motore della CLI. Genera **F24Q2**, legge F24Q2 e F24Q1 e opera offline. Il modello dati mantiene `schemaVersion: 1`. [Specifica wire](wire-v2.md) · [Modello dati](protocol.md) · [Matrice dei convertitori](interoperability-matrix.md)

Uno scanner di terzi può consegnare direttamente il testo alfanumerico integrale, inclusi gli spazi Base45. Il campionamento del dimostratore è una strategia di riferimento per immagini e video. [Prove di acquisizione e kit comparativo](acquisizione-ottica.md)

| Obiettivo | Percorso |
|---|---|
| Generare un QR da un tracciato o da più deleghe | [CLI per gestionali e comuni](#cli-per-gestionali-e-comuni) |
| Leggere un testo da scanner e ottenere un tracciato | [Acquisizione e contesto](#dallo-scanner-al-gestionale) |
| Integrare una libreria | [Java](#sdk-java) · [JavaScript e TypeScript](#sdk-javascript-e-typescript) |
| Verificare un’implementazione indipendente | [Conformance Kit](../sdk/conformance/README.md) |

Gli esempi partono dalla radice del pacchetto estratto. Per compilare a partire dal repository, eseguire `mvn package`, poi `python3 scripts/assembla-release.py`. Tutti gli input degli esempi sono sintetici.

## CLI per gestionali e comuni

La CLI richiede Java 17 o successivo. Per un gestionale fiscale o legacy, genera un PNG dal profilo contribuente storico e verifica il risultato con una rilettura.

```sh
JAR=target/f24q-1.0.0.jar
WORK=$(mktemp -d)
GOLDEN=src/test/resources/it/f24q/f24a0-2015-golden.f24
java -jar "$JAR" formats --json
java -jar "$JAR" convert auto "$GOLDEN" qr-png "$WORK/delega.png" --json
java -jar "$JAR" compare auto "$GOLDEN" qr-png "$WORK/delega.png"
```

L’esito atteso è `Dati fiscali coincidenti`. Preferisci l’ID esplicito quando il gestionale conosce già la revisione. Il processo usa file locali e scrive gli errori strutturati su stderr con `--json`. Restituisce 0 per successo, 2 per errore e 3 per confronto difforme o lotto parziale con rifiuti.

Un comune o uno studio può elaborare più deleghe. Il comando crea un PNG per delega e un manifest JSON in una nuova directory. `--solo-qr` rende facoltativo il fondo AdE e permette di usare il QR su un allegato separato, con quiet zone integra.

```sh
python3 - "$WORK/lotto.json" <<'PY'
import json, sys
from pathlib import Path
doc = json.loads(Path("examples/f24-semplificato-10.json").read_text())
Path(sys.argv[1]).write_text(json.dumps([doc, doc]))
PY
java -jar "$JAR" batch json-batch "$WORK/lotto.json" "$WORK/allegati" --solo-qr --json
java -jar "$JAR" compare json examples/f24-semplificato-10.json qr-png "$WORK/allegati/delega-0002.png"
```

Il manifest riporta due deleghe riuscite. Per una fornitura telematica già supportata usa il suo ID al posto di `json-batch` e il relativo file.

## Dallo scanner al gestionale

Una banca, uno sportello o un lettore testuale può passare il testo direttamente a `F24Q.decode` o a `decodeF24Q` e mappare i campi nel proprio modello. La CLI offre la stessa conversione per i programmi che invocano un processo. Il contesto separato contiene solo i dati richiesti dal profilo di destinazione. I tracciati storici sono utilizzabili in prove locali.

```sh
java -jar "$JAR" convert auto "$GOLDEN" qr-text "$WORK/scanner.txt"
java -jar "$JAR" convert qr-text "$WORK/scanner.txt" json "$WORK/delega.json"
java -jar "$JAR" context auto "$GOLDEN" "$WORK/contesto.json"
java -jar "$JAR" convert qr-text "$WORK/scanner.txt" f24a0-contribuente-2015 "$WORK/uscita.f24" --context "$WORK/contesto.json"
java -jar "$JAR" compare auto "$GOLDEN" auto "$WORK/uscita.f24"
```

Il confronto atteso coincide. In un sistema ricevente reale usa il contesto del proprio canale, il consenso e i controlli pertinenti. Il progetto opera offline. [Contesto F24A0 e CBI storico](profili-storici.md) · [Contesto F24EP](f24ep.md)

## SDK Java

L’artefatto leggero `target/f24q-1.0.0-sdk.jar` usa il classifier Maven **sdk** con il POM del software. Il JAR eseguibile conserva le dipendenze incorporate. La facciata offre `encode`, `decode`, `encodePng`, `decodePng`, `validate`, `leggi`, `scrivi`, `differenze`, `catalogo` ed `esportaDocumenti`. JSON e XML usano gli stessi ID della CLI. `Documenti` copia deleghe e contesto, e `ConversionError` espone codice, campo e rapporto opzionale. Gli errori di decodifica e I/O possono produrre `IOException`. Le operazioni in memoria possono essere usate in concorrenza con input stabili durante la chiamata. Il profilo PDF statico usa la proprietà JVM `f24q.template`.

Con Maven e Java 17 installa il JAR nella cache locale e compila il progetto di esempio:

```sh
mvn org.apache.maven.plugins:maven-install-plugin:3.1.2:install-file \
  -Dfile=target/f24q-1.0.0-sdk.jar -DpomFile=pom.xml -Dclassifier=sdk
mvn -f sdk/java/pom.xml package
java -cp "sdk/java/target/classes:target/f24q-1.0.0.jar" F24QExample examples/f24-semplificato.json
```

Output atteso `F24Q2: 1 righi, saldo 12345 centesimi` per l’input IMU sintetico. L’esempio accetta anche la fornitura storica del primo comando e ricostruisce una struttura applicativa in memoria. Lo ZIP include Javadoc in `docs/api/java/index.html`. L’artefatto SDK è separato dal JAR eseguibile. Le dipendenze di conversione rimangono nel POM comune per mantenere una sola build. [API Java](../src/main/java/it/f24q/F24Q.java) · [Dipendenze e licenze](dependencies.md)

## SDK JavaScript e TypeScript

Installa il tarball locale con Node 22. Le dichiarazioni usano `bigint` per ogni intero, compresi schema, numero di immobili e importi. `parseJSON` e `toJSON` preservano gli interi oltre la precisione di `Number`. Le API testuali usano le API standard di compressione e sono indipendenti dal DOM.

```sh
npm install --prefix "$PWD" --offline --ignore-scripts ./sdk/javascript/f24q-1.0.0.tgz
node sdk/javascript/example.mjs src/test/resources/it/f24q/exact-v2.json
```

Esito atteso `F24Q2: 3 9223372036854775806`. Nel browser servi la radice estratta via `python3 -m http.server 8000 --bind 127.0.0.1` e apri `http://127.0.0.1:8000/sdk/browser/`. La pagina legge l’input sintetico locale e mostra **F24Q2:** insieme al saldo, dopo il confronto integrale. [Modulo](../web/f24q.mjs) · [Dichiarazioni](../sdk/javascript/f24q.d.mts)

## Implementazioni indipendenti

Usa il Conformance Kit autonomo con il confronto Python a interi esatti. La specifica definisce Base45, CRC-32C e il sottoinsieme CBOR. Per Java e Kotlin sono disponibili le API Java dell’SDK. In .NET puoi combinare ZLibStream e System.Formats.Cbor, in Go compress/zlib con una libreria CBOR e in Python zlib e cbor2. PHP e Swift possono usare zlib con una libreria CBOR adatta agli interi a 64 bit. Il codice deve applicare anche i vincoli F24Q di forma e ordine. I riferimenti fuori da Java e JavaScript indicano API di partenza. [Conformance Kit](../sdk/conformance/README.md) · [Studio dei codec](wire-optimization-study.md)

**English.** Use the Java library, Node/browser module or offline CLI to produce F24Q2, read both wire versions and convert the profiles listed in the matrix. Keep channel context local and separate from the tax form. The Conformance Kit compares complete typed JSON, including 64-bit amounts.

## Percorsi per integratori

| Integratore | Input disponibile | Strumento | Output ottenibile | Lavoro residuo |
|---|---|---|---|---|
| Comune | Deleghe F24Q JSON o fornitura storica supportata | CLI `batch --solo-qr` | PNG per delega e manifest | Mappare i dati del gestionale e impaginare l’allegato |
| Software house | Tracciato storico supportato o PDF di un profilo documentato | CLI `convert` o Java `leggi` | Documento JSON/XML o QR | Identificare il profilo e gestire i rifiuti |
| Banca | Testo acquisito dallo scanner | Java `decode`, JavaScript `decodeF24Q` o CLI | Campi fiscali da mappare nel gestionale | Applicare controlli e contesto del proprio canale. Nessun canale bancario è integrato |
| Commercialista | Lotto di deleghe o tracciato storico supportato | CLI `batch`, `context` e `compare` | PNG separati e manifest, oppure esportazione del profilo storico con contesto | Preparare e verificare deleghe e contesto |
| Sviluppatore Java | Modello F24Q o file di un formato a catalogo | JAR SDK Maven | Dati validati, JSON/XML, testo QR e PNG | Adattare i campi e gestire gli errori |
| Sviluppatore JavaScript | JSON, documento tipizzato o testo QR letto da uno scanner | Modulo ESM in Node 22 o browser | Modello con `bigint`, JSON canonico e testo QR | Collegare l’acquisizione ottica o l’interfaccia applicativa |
| Gestionale legacy | File di un profilo supportato o testo QR | CLI locale con `--json` | File convertito e diagnostica strutturata | Invocare il processo e gestire codici di uscita e file |
