# Guida operativa

Nel browser puoi iniziare da acquisizione o compilazione. Per la CLI usa Java 17 o successivo. Nel checkout dei sorgenti compila con Maven, nel pacchetto estratto il JAR è già pronto.

```bash
JAR=target/f24q-1.0.0.jar
java -jar "$JAR" formats
java -jar "$JAR" convert --help
```

## Dal telefono

1. **Acquisisci** apre la fotocamera, una foto, un PNG/JPEG, il testo QR o un file JSON/XML. Avvicinati gradualmente finché il QR occupa gran parte dell’inquadratura, con il bordo bianco interamente visibile. Mantieni ferma la mano, riduci i riflessi e attendi la messa a fuoco. Il browser espone torcia, zoom e autofocus secondo il dispositivo. Se la lettura dal vivo tarda, scegli **Scatta una foto**.
2. **Compila** permette di inserire una delega da zero. Usa importi come `123,45`, senza separatori delle migliaia, e lascia vuoto il campo di debito o credito non utilizzato. Uno zero inserito è un valore presente. Il saldo si calcola automaticamente.
3. **Verifica ed esporta** mostra ogni riga. Confronta codice fiscale, tributi, anni e saldo con il documento originale. Per correggere scegli **Modifica dati**, poi rivedi il documento. Conferma la revisione e scegli JSON, XML o **Genera QR** per salvare PNG o testo.

Sul computer usa il comando locale del [README](../README.md). Per il telefono, con Python 3.14+, usa un certificato TLS attendibile che comprenda l’IP LAN del computer nel SAN. Il server cerca `cert.pem` e `key.pem` in `${XDG_CONFIG_HOME:-$HOME/.config}/f24q/tls/`. La chiave deve avere permessi 0600. Puoi indicare i percorsi esterni con `--cert` e `--key`.

```sh
python3 scripts/serve-web.py --bind 192.168.1.10 --port 8443
```

Sostituisci l’IP con quello del computer e apri `https://192.168.1.10:8443/` sul telefono nella stessa rete.

## PDF

Per `pdf-demo`, `pdf-semplificato` e il batch che crea PDF, procurati il [modello statico AdE identificato nel registro](format-specifications.md). Il JAR accetta la revisione verificata tramite l’opzione JVM `-Df24q.template=/percorso/modello.pdf` prima di `-jar`. Il demo conserva il QR sul retro. In lettura la CLI confronta il fronte
a 120 dpi con la ricostruzione dai dati. Controllare sul retro i campi
fiscali eventualmente assenti dal fronte.

Il kit di stampa usa allegati F24Q originali. Per aggiungere PDF demo al kit locale, passa `--template /percorso/modello.pdf` a `scripts/kit-stampa.py`. Anche i test Maven legati al modello usano una copia locale, passata con `mvn -Df24q.template=/percorso/modello.pdf package`.

### Convertire il PDF semplificato statico in entrambe le direzioni

`pdf-semplificato` scrive due copie concordanti sulla revisione esatta identificata per hash nel [registro](format-specifications.md). Il profilo scrive il livello testuale sui campi del modello ed è pensato per lo scambio locale verificabile. L’allegato QR rimane separato. L’eventuale data riproduce il valore della delega e la conversione non attesta l’avvenuto versamento.

```bash
MODELLO=/percorso/modello.pdf
java -jar "$JAR" convert json examples/f24-semplificato-piatto.json qr-png delega.png
java -Df24q.template="$MODELLO" -jar "$JAR" convert qr-png delega.png pdf-semplificato delega.pdf
java -Df24q.template="$MODELLO" -jar "$JAR" convert pdf-semplificato delega.pdf qr-text ritorno.txt
java -jar "$JAR" compare json examples/f24-semplificato-piatto.json qr-text ritorno.txt
```

L’export rilegge entrambe le copie prima di restituire il PDF. Se cambia un campo restituisce `UNREPRESENTABLE`. Per esempio, il modulo ha 18 caselle per l’identificativo operazione e una casella vuota non può distinguere `false` da un flag assente. Anche caratteri non supportati dal font, contatti e indirizzi fuori dal modello bloccano l’export. Il formato `pdf-demo` conserva i campi v1 nel QR sul retro.

```bash
java -jar "$JAR" convert json examples/f24-semplificato.json qr-text prova-qr.txt
java -Df24q.template=/percorso/modello.pdf -jar "$JAR" convert qr-text prova-qr.txt pdf-demo demo.pdf
java -Df24q.template=/percorso/modello.pdf -jar "$JAR" convert pdf-demo demo.pdf json da-pdf.json --json
```

Un AcroForm esterno richiede `--map mappa.json`, salvo il [layout Genzano riconosciuto](rc3.md#semplificato-editabile). La mappa associa il nome
completo di ciascun campo PDF a un percorso F24Q e a un tipo.
L'esempio mostra una voce della mappa:

```json
{
  "campi": {
    "Contribuente.CF": {"percorso": "contribuente.codiceFiscale", "tipo": "testo"}
  }
}
```

I tipi sono `testo`, `intero` (anche per importi già in centesimi),
`euro-it` (ad esempio `1.234,50`) e `flag` per checkbox.
Un rigo usa percorsi come `righe.1.codiceTributo`.
La CLI verifica che i valori nei campi coincidano con l'aspetto e rifiuta
campi ignoti, ambigui e dati fiscali essenziali mancanti. Il report indica
i percorsi coinvolti. I PDF firmati, cifrati, XFA e le scansioni sono fuori
dal profilo AcroForm.

```bash
java -jar "$JAR" convert pdf-acroform compilato.pdf qr-png da-acroform.png \
  --map mappa.json --json
```

Per il PDF ordinario piatto di **Tax Automation Lab F24 1.0.1** è disponibile
`pdf-f24`, riconoscibile anche con `auto`. La CLI legge le tre copie e
verifica importi, subtotali, saldo finale e coerenza tra le pagine.

```bash
java -jar "$JAR" convert pdf-f24 tal-demo-0.pdf json da-pdf-piatto.json --json
```

Il profilo copre anagrafica e righi ER/RG/EL nei campi verificati.
Gli altri layout, le scansioni, le sezioni INPS/INAIL, le detrazioni
aggregate, le coordinate bancarie e i dati senza una corrispondenza
verificata causano un rifiuto. I limiti e gli esempi sono nel
[collaudo con corpus esterno](external-corpus.md).

`inspect`, `validate`, `convert`, `extract`, `compare`, `context` e
`check-report` hanno una guida `--help` e output strutturato `--json`.
I codici di uscita sono 0 per successo, 2 per errore, 3 per confronto
fiscale con differenze. Gli output esistenti sono protetti da sovrascrittura.


## XML e conversione multipla

```bash
java -jar "$JAR" convert json examples/f24a0-contribuente.json xml delega.xml
java -Df24q.template=/percorso/modello.pdf -jar "$JAR" batch auto fornitura.f24 risultati
java -Df24q.template=/percorso/modello.pdf -jar "$JAR" batch json-batch deleghe.json risultati-parziali --partial
java -jar "$JAR" batch json-batch deleghe.json allegati --solo-qr
```

`batch` scrive un QR PNG e un PDF demo per delega, più `manifest.json`.
Con `--solo-qr` genera i PNG e il manifest senza un fondo PDF.
La modalità rigorosa pubblica la directory solo quando tutte le
conversioni riescono. Con `--partial` il manifest riporta gli indici
riusciti e quelli falliti. Un tracciato sorgente strutturalmente
invalido va risolto prima dell'estrazione. Per i formati telematici
`context` conserva separatamente il contesto. [Schemi e API](rc3.md#xml-e-api)

Il [profilo statico pdf-semplificato](rc4.md#semplificato-statico) legge
le due copie del fondo AdE verificato anche senza QR. Il
[lettore web/mobile](rc4.md#dimostratore-sul-dispositivo) scambia QR, JSON e XML v1.

[Istruzioni sperimentali per F24A0 e CBI](profili-storici.md)
