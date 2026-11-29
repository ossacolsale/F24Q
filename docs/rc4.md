# F24Q 1.0.0-rc.4

## Dimostratore sul dispositivo

Avvia un server statico dalla radice del repository o dello ZIP estratto.

```bash
python3 -m http.server 8000 --bind 127.0.0.1 --directory web
```

Apri `http://localhost:8000/` sul computer. Per usare il telefono sulla
stessa rete privata, avvia il comando con `--bind IP_LOCALE_DEL_COMPUTER`
e apri `http://IP_LOCALE_DEL_COMPUTER:8000/` sul telefono. Consenti
l'accesso solo sulla rete privata. Sul telefono, un normale URL HTTP
della LAN consente l'acquisizione da foto PNG/JPEG o da testo.
La fotocamera nel browser richiede HTTPS con certificato attendibile
o un'altra origine sicura riconosciuta dal browser, oltre al permesso
dell'utente. Puoi scattare la foto con l'app fotocamera e poi importarla.

Il browser carica HTML, CSS e script inclusi nel pacchetto. Tutte le
conversioni avvengono in memoria sul dispositivo. L'app non usa
archivi del browser e il codice non apre richieste di rete. Usa
un browser aggiornato con `CompressionStream`, `DecompressionStream`
e, per le foto, `createImageBitmap`. La pagina mostra tutti i dati
recuperati, inclusi importi a credito e a debito. I campi assenti
restano assenti. L'utente conferma la propria verifica prima
del download di JSON, XML, PNG o testo QR. Il CRC verifica l'integrità
dei dati e non autentica il documento. Gli adattatori F24A0 e CBI
rimangono nella CLI Java.

## Verifiche

```bash
mvn package
python3 -m unittest discover -s scripts/tests
cd web
npm ci --ignore-scripts
npx playwright install firefox
npm test
```

La suite browser usa viewport mobile e legge davvero il PNG stress
generato da Java con jsQR. Java recupera la delega dal PNG e dal testo
prodotti da JavaScript. La prova attraversa anche XML Java → browser →
XML e JSON, conserva interi fino a `Long.MAX_VALUE`, Unicode,
zeri iniziali, flag falsi e zero. I test rifiutano CRC errati, chiavi
duplicate, DTD, campi XML estranei, stream zlib con residui e
payload troppo espansi. La disponibilità della fotocamera e la
leggibilità su carta restano prove fisiche.

## Controllo AdE

Una nuova acquisizione HTTPS senza cache del 24 novembre 2026 ha
confermato l'hash `d0e8465d4d00bd2186ab413acdce9048ca3612d2dac0decbcfaafdc3a3acf491`.
L'indice riporta 7.4.7 e il binario disponibile è 7.4.6. I JAR restano
locali. Il modulo viene invocato esclusivamente per il diagnostico.
[Identità dei JAR e procedura](official-validation.md)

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

### Nuovi casi sintetici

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

## Semplificato statico

Il formato `pdf-semplificato` riconosce il fondo AdE acquisito dall’utente,
con due copie in una pagina A4. Confronta revisione, risorse
e geometria con il riferimento, quindi legge soltanto il livello
testuale controllato con Helvetica standard e caselle del profilo.
Le due copie devono concordare. Il lettore rifiuta comandi grafici
estranei, campi residui, dati bancari, cifratura, copie discordanti e
totali incoerenti. Il profilo è intenzionalmente conservativo con PDF
risalvati da altri software. Per Genzano editabile e Tax Automation Lab
ordinario sono disponibili gli importatori già esistenti.

```bash
JAR=target/f24q-1.0.0-rc.4.jar
java -cp "$JAR" scripts/CompilaPiatto.java \
  /percorso/modello.pdf \
  examples/f24-semplificato-piatto.json target/piatto-prova.pdf
java -Df24q.template=/percorso/modello.pdf -jar "$JAR" convert auto target/piatto-prova.pdf qr-text target/piatto-prova.txt
java -jar "$JAR" compare json examples/f24-semplificato-piatto.json qr-text target/piatto-prova.txt
java -jar "$JAR" convert qr-text target/piatto-prova.txt f24a0-contribuente-2015 target/piatto-prova.f24
```

## Kit di stampa e archivio

```bash
mvn package
python3 scripts/assembla-rc4.py  # nella revisione 6c48cb7 della rc.4
```

Il comando crea `output/pdf/f24q-rc.4/` e
`target/f24q-1.0.0-rc.4.zip`. Nel kit ci sono due PDF A4 fronte-retro,
PNG, stringhe QR, JSON, XML e dimensioni misurate dal numero di moduli.
Stampa al 100% e sul lato lungo; verifica 100 mm fra le tacche. Dopo
la scansione esporta JSON o testo QR dal lettore e confronta
la cattura con il riferimento.

```bash
java -jar "$JAR" compare json output/pdf/f24q-rc.4/semplificato-10.json qr-text cattura.txt
java -jar "$JAR" compare json output/pdf/f24q-rc.4/stress.json json cattura-stress.json
```

[Dipendenze e licenze](dependencies.md) · [Matrice dei formati](interoperability-matrix.md)
