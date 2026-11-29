# Studio comparativo della codifica F24Q

Baseline `4dc9dca09fcd42aa6d9ce75f337d23e516b1c23d`. Java genera JSON compatto ordinato, CRC-32C, zlib livello 9 e Base45. Node e Firefox generano lo stesso formato usando CompressionStream. Sui tre casi IMU, dieci righe e stress, Java ha prodotto rispettivamente 587, 609 e 2348 caratteri. Node ha prodotto 587, 614 e 2349, Firefox 599, 618 e 2418. Il livello o l'implementazione del compressore sono liberi nel protocollo.

## Metodo

Il corpus, generato con seed **240129**, comprende 15 casi realistici sintetici e cinque di stress. Include gli esempi esistenti, da uno a dieci righi, persone fisiche e giuridiche, ER/RG/EL, crediti e debiti, indirizzi estesi, Unicode ripetitivo e ad alta entropia, valori oltre 2⁵³ e assenza distinta da zero e falso. Un caso supera la capacità QR con tutte le combinazioni. Il benchmark esegue 800 confronti, con una prova di riscaldamento e sette ripetizioni per ciascuna misura per caso. Ogni decodifica confronta il documento completo con il JSON canonico originario. Misure eseguite su Linux x86_64, Intel Core i5-8250U, CPython 3.14, OpenJDK 17, Node 22.22.1 e Firefox 157.0 headless. Le versioni e le mappe sperimentali sono emesse in `environment.json`.

Sono stati confrontati JSON, JSON abbreviato con una tabella completa, CBOR a chiavi testuali e CBOR a chiavi numeriche con tre enumerazioni per la sezione. Ogni rappresentazione è passata per zlib 1/6/9, Zopfli, Brotli 5/11, Zstandard 3/19, XZ 6 e riferimento senza compressione. Il CRC e i sei caratteri del prefisso sono inclusi. La tabella delle capacità usa i bit effettivi alfanumerici, compresi indicatore di modalità e contatore. ZXing ha confermato tutte le versioni L/M/Q/H per le cinque combinazioni finaliste. La quiet zone è di quattro moduli. [Strumento](../research/wire/study.py) · [Codec fissati per il benchmark](../research/wire/requirements.txt)

## Risultati

| Combinazione | Caratteri realistici p50 / p95 / max | Casi realistici entro QR M | Mediana area in moduli² | Mediana encode / decode, ms |
|---|---|---|---|---|
| JSON + zlib 9 | 480 / 609 / 609 | 15/15 | 4761 | 0,291 / 0,344 |
| JSON + Zopfli | 465 / 602 / 602 | 15/15 | 4761 | 72,058 / 0,378 |
| JSON breve + Brotli 11 | 305 / 383 / 383 | 15/15 | 3249 | 1,711 / 0,251 |
| CBOR testuale + zlib 9 | 447 / 599 / 599 | 15/15 | 4761 | 0,219 / 0,277 |
| **CBOR numerico + zlib 9** | **254 / 363 / 363** | **15/15** | **2809** | **0,142 / 0,176** |
| CBOR numerico + Brotli 11 | 270 / 365 / 365 | 15/15 | 3249 | 1,140 / 0,153 |

Tempi end-to-end delle combinazioni nel benchmark Python, aggregati dalle mediane per caso. Il CSV riporta anche p95 e peggior misura per ciascun caso. Sul gruppo stress le mediane del testo sono 2348 per JSON + zlib 9, 1862 per CBOR numerico + zlib 9, 1704 per CBOR numerico + Brotli 11 e 1682 per JSON abbreviato + Brotli 11. Sul totale dei cinque stress CBOR numerico + Brotli 11 vince con 12.595 caratteri. Sul totale dei casi realistici vince CBOR numerico + Zopfli (3743 caratteri), seguito da CBOR numerico + zlib 6 e 9 (3746). Non si giustifica un encoder Zopfli di produzione per questo risparmio.

| Campione | Prima, testo / QR M / lato con quiet zone | Dopo, testo / QR M / lato con quiet zone |
|---|---|---|
| IMU | 587 / v15 / 34,0 mm | 297 / v10 / 26,0 mm |
| Dieci righe | 609 / v16 / 35,6 mm | 363 / v11 / 27,6 mm |
| Stress storico | 2348 / v33 / 62,8 mm | 1862 / v30 / 58,0 mm |

A modulo fisso 0,40 mm, il lato con quiet zone diminuisce del 24%, 22% e 8% nei tre casi. Sui 15 casi realistici la mediana del testo cala del 47% e quella dell'area del simbolo senza quiet zone del 41%. A parità di lato da 50 mm, il modulo sul caso a dieci righe passa da circa 0,562 a 0,725 mm.

La mediana dei byte compressi passa da 316 a 165. Nei tre campioni della tabella i byte compressi passano rispettivamente da 387 a 194, da 402 a 238 e da 1561 a 1237. Le griglie QR M passano da 77 a 57, da 81 a 61 e da 149 a 137 moduli per lato, quiet zone esclusa.

## Lettura sintetica e codifica QR

Su simboli generati con le stesse impostazioni, dieci condizioni per ciascuno dei due casi, si confronta il recupero esatto del testo. Le scene condividono dimensioni, sfocatura, rotazione, prospettiva, contrasto, JPEG, decentramento e seed del rumore. Il confronto esatto del testo è associato al round-trip integrale già eseguito sulla stessa rappresentazione.

| Combinazione M | jsQR | ZXing |
|---|---|---|
| JSON + zlib 9 | 7/20 | 7/20 |
| JSON + Zopfli | 7/20 | 7/20 |
| JSON breve + Brotli 11 | 15/20 | 12/20 |
| **CBOR numerico + zlib 9** | **11/20** | **12/20** |
| CBOR numerico + Brotli 11 | 16/20 | 13/20 |

Sulla baseline L ha ottenuto 10/20 con entrambi i lettori, Q 4/20 e H 6/10. Il caso denso non entra con H e rende il confronto parziale. Si mantiene M come compromesso di interoperabilità. Queste sono scene comparate riproducibili, con un solo encoder di simboli per le prove di degradazione. I tassi dipendono dalle condizioni scelte. Il kit HTML stampabile confronta i finalisti, include quiet zone e riferimento da 100 mm. I risultati non comprendono nuove prove fisiche.

Per il caso denso F24Q2, le versioni M teoriche sono 30 con Base45, 29 in binario diretto, 34 con Base64 o esadecimale, 30 con Base32 senza padding. Il confronto include un identificativo di sei byte e usa la modalità consentita da ciascun alfabeto. Base45 usa 11 bit per coppia di caratteri e rimane trasferibile attraverso scanner testuali. Si mantiene la preservazione degli spazi iniziali, interni e finali. [Base45](https://www.rfc-editor.org/rfc/rfc9285.html) · [Livelli di correzione QR](https://www.qrcode.com/en/about/error_correction.html)

## Integrità e sostenibilità

CRC-32C copre i byte della rappresentazione prima della compressione ed è verificato dopo l'espansione limitata. Il controllo Adler-32 di zlib appartiene al framing. Reed–Solomon opera sui codeword QR. CRC-64 aumenterebbe il frame di quattro byte. Un hash troncato non autenticato potrebbe essere ricalcolato insieme al payload. Le verifiche Java e JavaScript coprono corruzione, troncamenti, stream con residui o concatenati, espansione oltre limite e codifiche invalide. I decoder controllano duplicati, tipi, ordine e interi oltre intervallo. [Sicurezza](security.md)

Le API elencate operano localmente. Un integratore che usi un codec CBOR generalista deve applicare il sottoinsieme deterministico e validare il modello F24Q. Java e JavaScript lo implementano direttamente, con interi esatti e senza ulteriori codec di runtime. [RFC CBOR](https://www.rfc-editor.org/rfc/rfc8949.html) · [API zlib](https://www.zlib.net/manual.html)

| Ambiente | zlib | CBOR e interi |
|---|---|---|
| Java / Kotlin JVM | `java.util.zip` | SDK Java con `long`, oppure [Jackson CBOR](https://github.com/FasterXML/jackson-dataformats-binary) e [kotlinx.serialization CBOR](https://kotlinlang.org/api/kotlinx.serialization/kotlinx-serialization-cbor/), Apache-2.0 |
| JavaScript | [Compression Streams](https://compression.spec.whatwg.org/) | Modulo F24Q in ESM con `bigint`, senza WebAssembly |
| Python | `zlib` standard | [cbor2](https://github.com/agronholm/cbor2), MIT, con `int` esatto |
| .NET | [ZLibStream](https://learn.microsoft.com/dotnet/api/system.io.compression.zlibstream) | [System.Formats.Cbor](https://learn.microsoft.com/dotnet/api/system.formats.cbor), parte di [.NET Runtime](https://github.com/dotnet/runtime/blob/main/LICENSE.TXT), MIT, con `Int64` |
| C / C++ | Interfaccia C zlib | [libcbor](https://github.com/PJK/libcbor), MIT, con verifica del limite prima della conversione a `int64_t` |
| PHP | [gzcompress](https://www.php.net/manual/en/function.gzcompress.php), estensione zlib | [CBOR PHP](https://github.com/Spomky-Labs/cbor-php), MIT. Per gli interi nativi serve un runtime a 64 bit |
| Go | [compress/zlib](https://pkg.go.dev/compress/zlib) | [fxamacker/cbor](https://github.com/fxamacker/cbor), MIT, con `int64` |
| Swift | Interfaccia C zlib | [SwiftCBOR](https://github.com/valpackett/SwiftCBOR), Unlicense, con controllo del dominio `Int64` |

Zopfli produce zlib standard, quindi aggiungerebbe costo solo all'encoder. Brotli è standardizzato e ha un'implementazione C con licenza MIT. La disponibilità dell'API di compressione varia con il runtime. Una distribuzione che debba includerlo su ambienti privi del codec richiede una libreria, un binding nativo o WebAssembly. MessagePack richiederebbe un'altra mappatura binaria, Protobuf un nuovo schema e un controllo esplicito della presenza, ASN.1 PER strumenti e schema dedicati. Queste tre alternative sono state valutate a livello progettuale. [Zopfli, Apache-2.0](https://github.com/google/zopfli) · [Brotli, MIT](https://github.com/google/brotli)

**Decisione.** Il wire iniziale offre ampia interoperabilità. Nel corpus F24Q il passaggio a CBOR numerico ha un vantaggio misurabile superiore al costo del piccolo codec. CBOR numerico + zlib, CRC-32C, Base45 e correzione M è il compromesso scelto. Brotli resta il miglior compressore aggregato sullo stress e ha il miglior risultato ottico jsQR tra le scene comparate. F24Q2 è il wire raccomandato. I riferimenti continuano a leggere F24Q1. [Specifica F24Q2](wire-v2.md)

Il collaudo di chiusura ha esteso il confronto accoppiato a tutte le maschere QR e ai livelli L/M/Q/H per F24Q2. Nel pannello esteso zlib ha recuperato più testi di Brotli. I risultati sui livelli e la correzione del caso da 302 pixel confermano F24Q2 come wire definitivo. [Risultati e limiti del collaudo di chiusura](acquisizione-ottica.md)

## Riproduzione

Costruire un JAR della baseline dal commit indicato e salvare `web/protocol.mjs` della stessa revisione in un file separato. Nel checkout corrente installare le dipendenze di ricerca in un virtualenv, installare Playwright da `web/package-lock.json` e il Firefox previsto. I file di risultato si scrivono in una directory nuova.

```sh
python research/wire/study.py /percorso/risultati
java -cp /percorso/baseline.jar research/wire/Bench.java baseline /percorso/risultati
node research/wire/native.mjs baseline /percorso/risultati /percorso/protocol-v1.mjs
python research/wire/optical.py /percorso/risultati
node research/wire/native.mjs optical /percorso/risultati
java -cp /percorso/baseline.jar research/wire/Bench.java optical /percorso/risultati
```

Il benchmark usa solo fixture sintetiche e file locali. Le librerie di ricerca sono separate dagli artefatti di produzione.
