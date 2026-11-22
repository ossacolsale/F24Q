# F24Q v1 — specifica candidata

F24Q trasporta offline i dati di una singola delega F24 semplificata in un
simbolo QR. La specifica è del progetto F24Q. L'interoperabilità con i tracciati
di versamento ha requisiti di convalida propri.

## Codifica

1. Serializzare l'oggetto seguendo il modello sotto, in JSON UTF-8 senza BOM.
   La CLI produce JSON senza spazi di formattazione, con le chiavi ordinate in
   ordine lessicografico. L'ordine dei righi è significativo e va preservato.
   L'ordine delle chiavi degli oggetti e gli spazi di formattazione non
   modificano il significato del payload.
2. Calcolare CRC-32C (Castagnoli) sui byte JSON e accodarlo su quattro byte
   big endian.
3. Comprimere l'intero blocco con zlib (RFC 1950, DEFLATE), in un solo stream
   senza dizionario. Livello e implementazione di compressione sono liberi.
4. Codificare il blocco compresso in Base45 (RFC 9285), preceduto dai sei caratteri
   ASCII `F24Q1:`. Due byte big endian danno tre cifre Base45 in ordine dal
   peso minore al maggiore; l'eventuale ultimo byte ne dà due. Gli spazi
   nell'alfabeto Base45 sono significativi, anche alla fine. Nei file di testo
   una sola terminazione di riga finale LF o CRLF è ammessa come delimitatore.
5. Rappresentare il testo in un QR Model 2 in modalità alfanumerica,
   correzione M, con quiet zone di almeno quattro moduli per lato. Se il testo
   supera 3.391 caratteri, prefisso incluso, rifiutare il documento.

Il lettore verifica i gruppi Base45, limita l'espansione zlib a 32.772 byte
incluso il CRC e rifiuta byte residui, stream troncati e CRC errati. Il limite
del JSON UTF-8 prima della compressione è di 32.768 byte. Il testo contiene i
dati in chiaro dopo decodifica. CRC e correzione QR controllano l'integrità,
senza autenticare l'origine del documento.

## Modello dati

Tutti i campi elencati sono facoltativi, salvo quelli marcati come
obbligatori. I nomi sono sensibili alle maiuscole. Sono rifiutati campi
sconosciuti, chiavi duplicate e valori `null`. Le stringhe generiche hanno
una lunghezza massima di 1.024 unità UTF-16, devono avere almeno un carattere
diverso da spazio bianco e devono contenere solo scalari Unicode validi,
senza caratteri di controllo ISO. Il lettore preserva la sequenza di caratteri.
Date di calendario valide in formato `AAAA-MM-GG`, con anno da 0001 a 9999.
Gli importi sono interi non negativi da 0 a 9223372036854775807, espressi in
centesimi e scritti in notazione decimale intera.

| Campo | Tipo e vincoli |
|---|---|
| `schemaVersion` (obbligatorio) | Intero `1`. |
| `contribuente` (obbligatorio) | Oggetto. `codiceFiscale` obbligatorio, 16 caratteri ASCII maiuscoli alfanumerici o 11 cifre. `partitaIva` 11 cifre. Testi `nome`, `cognome`, `denominazione`, `comuneNascita`, `provinciaNascita`. `dataNascita` data e `sesso` pari a `M` o `F`. |
| `coobbligato` | Oggetto con entrambi i campi obbligatori. `codiceFiscale` come sopra, `codiceIdentificativo` di due cifre. |
| `codiceUfficio`, `codiceAtto`, `identificativoOperazione` | Stringhe. Ufficio da 1 a 3 caratteri maiuscoli alfanumerici ASCII, atto da 1 a 11 cifre, operazione da 1 a 20 caratteri maiuscoli alfanumerici ASCII. |
| `righe` (obbligatorio) | Array ordinato di 1–10 oggetti riga. |
| `saldoFinaleCentesimi` (obbligatorio) | Importo uguale alla somma dei debiti meno i crediti. |
| `dataVersamento` | Data. |
| `indirizzi` | Oggetto con `sedeLegale`, `domicilioFiscale`, `residenza`. Ogni indirizzo è un oggetto con testi `via`, `civico`, `dettaglio`, `frazione`, `comune`, `provincia`, `cap`, `paese`. |
| `contatti` | Oggetto con testi `email`, `pec`, `telefono`. |
| `provenienza` | Oggetto con testi `tipo`, `attendibilita`, `nota`. |

Oggetto riga:

| Campo | Tipo e vincoli |
|---|---|
| `sezione` (obbligatorio) | Stringa `ER`, `RG` o `EL`. |
| `codiceTributo` (obbligatorio) | Stringa di quattro caratteri maiuscoli alfanumerici ASCII. |
| `codiceEnte` | Stringa da 1 a 4 caratteri maiuscoli alfanumerici ASCII. |
| `annoRiferimento`, `rateazioneMeseRif` | Stringhe di quattro cifre. |
| `ravv`, `immobVariati`, `acconto`, `saldo` | Booleani. |
| `numeroImmobili` | Intero da 0 a 999. |
| `detrazioneCentesimi` | Importo. |
| `debitoCentesimi`, `creditoCentesimi` | Importi. Deve comparire esattamente uno dei due anche quando il valore è zero. |

Identificativi come `0000` restano stringhe. Un campo assente è distinto da
`false` e da zero. L'IBAN è escluso dal QR v1. Gli eventuali dati di addebito
richiesti dal canale si acquisiscono separatamente al momento dell'export.

## Vettori e compatibilità

Il [documento sintetico](../examples/f24-semplificato.json) corrisponde al
[vettore v1](../src/test/resources/it/f24q/reference-v1.txt), creato con una
seconda implementazione di zlib, Base45 e CRC. Diverse codifiche zlib valide
possono dare stringhe differenti per lo stesso documento.

Il prefisso `F24QSX:` identificava un collaudo precedente. Il comando
`inspect-sx` ne consente la lettura a scopo diagnostico. La conversione v1
richiede il prefisso, il CRC e il modello qui descritti.

Riferimenti: [JSON RFC 8259](https://www.rfc-editor.org/rfc/rfc8259),
[zlib RFC 1950](https://www.rfc-editor.org/rfc/rfc1950),
[Base45 RFC 9285](https://www.rfc-editor.org/rfc/rfc9285),
[capacità QR Model 2](https://www.qrcode.com/en/about/version.html).
