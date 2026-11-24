# Dipendenze Java

Versioni fissate in [pom.xml](../pom.xml). Il JAR contiene il codice e le
risorse delle dipendenze di esecuzione.

| Libreria | Uso | Licenza |
|---|---|---|
| [Jackson](https://github.com/FasterXML/jackson-databind) | JSON UTF-8 e parsing con vincoli | Apache-2.0 |
| [ZXing Core](https://github.com/zxing/zxing) | Codifica e decodifica QR | Apache-2.0 |
| [Apache PDFBox](https://pdfbox.apache.org/) | Compilazione e lettura del PDF dimostrativo | Apache-2.0 |
| [JUnit](https://docs.junit.org/5.13.4/user-guide/) | Test, escluso dal JAR applicativo | EPL-2.0 |

## Dimostratore web

Le risorse distribuite localmente sono file ufficiali non modificati.
Il browser usa le API native per zlib. Playwright serve per i test
e non è richiesto dal dimostratore.

| File | Provenienza | Licenza |
|---|---|---|
| `web/vendor/jsQR.js` | [jsQR 1.4.0](https://www.npmjs.com/package/jsqr/v/1.4.0), `dist/jsQR.js`, SHA-256 `bc40c8a15196236b2314db0856f72ca0b49980cd5413b8c852a7349f5fee0859` | [Apache-2.0](../web/vendor/jsqr.LICENSE.txt) |
| `web/vendor/qrcode.mjs` | [qrcode-generator 2.0.4](https://www.npmjs.com/package/qrcode-generator/v/2.0.4), `dist/qrcode.mjs`, SHA-256 `ea91d7118a5395289170da848b7c6758b996163bfbccf312591ab65a4911b7c0` | [MIT](../web/vendor/qrcode.LICENSE.txt) |
| Playwright | [Lockfile dei test](../web/package-lock.json) | Apache-2.0 |

## Licenze da deliberare prima della release stabile

Il repository non contiene una licenza dichiarata per il codice o
per la specifica F24Q. Per il software originale, Apache-2.0 è una
scelta da sottoporre al titolare, compatibile con il riuso delle
dipendenze principali e con avvisi di copyright, attribuzioni e
concessione in materia di brevetti. Per la specifica e la
documentazione originali, valutare CC BY 4.0 per rendere esplicito
il riuso con attribuzione. Le due decisioni richiedono la conferma
del titolare e degli eventuali altri aventi diritto.

Il [registro delle fonti](format-specifications.md) identifica il
modello statico AdE SHA-256
`54d19bde466846da94579ef7bf7609e20f70146401e9fc3df324861461146167`.
Il fondo è già incluso nella baseline del progetto e nel suo JAR.
Il kit locale usa quel fondo nelle copie dimostrative. Prima di una
distribuzione pubblica occorre chiarire i diritti di redistribuzione
del template e delle copie derivate. Gli originali del corpus esterno
e i JAR ministeriali restano esclusi dallo ZIP. Il [manifest del corpus](external-corpus.json)
registra condizioni note, provenienza e hash.
