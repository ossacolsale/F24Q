# Dipendenze Java

Versioni fissate in [pom.xml](../pom.xml). Il JAR eseguibile contiene le risorse e
il codice delle dipendenze. Il JAR SDK le risolve tramite lo stesso POM.

| Libreria | Uso | Licenza |
|---|---|---|
| [Jackson](https://github.com/FasterXML/jackson-databind) | JSON UTF-8 e parsing con vincoli | Apache-2.0 |
| [ZXing Core](https://github.com/zxing/zxing) | Codifica e decodifica QR | Apache-2.0 |
| [Apache PDFBox](https://pdfbox.apache.org/) | Compilazione e lettura del PDF dimostrativo | Apache-2.0 |
| [JUnit](https://docs.junit.org/5.13.4/user-guide/) | Test, escluso dal JAR applicativo | EPL-2.0 |

## Dimostratore web

Le risorse distribuite localmente sono file ufficiali non modificati.
Il dimostratore e il modulo npm usano le API native per zlib. Il modulo
distribuito via tarball locale è puro ESM e non ha dipendenze npm di
esecuzione. Playwright serve ai test.

| File | Provenienza | Licenza |
|---|---|---|
| `web/vendor/jsQR.js` | [jsQR 1.4.0](https://www.npmjs.com/package/jsqr/v/1.4.0), `dist/jsQR.js`, SHA-256 `bc40c8a15196236b2314db0856f72ca0b49980cd5413b8c852a7349f5fee0859` | [Apache-2.0](../web/vendor/jsqr.LICENSE.txt) |
| `web/vendor/qrcode.mjs` | [qrcode-generator 2.0.4](https://www.npmjs.com/package/qrcode-generator/v/2.0.4), `dist/qrcode.mjs`, SHA-256 `ea91d7118a5395289170da848b7c6758b996163bfbccf312591ab65a4911b7c0` | [MIT](../web/vendor/qrcode.LICENSE.txt) |
| Playwright | [Lockfile dei test](../web/package-lock.json) | Apache-2.0 |

## Materiale originale e opere di terzi

Software, schemi e fixture originali sono Apache-2.0. Specifica, testi e grafica originali sono CC BY 4.0. Le condizioni e le eccezioni sono nella [licenza del progetto](../LICENSE.md). La presentazione PDF incorpora sottoinsiemi dei font DejaVu. [Avvisi DejaVu](../LICENSES/DejaVu.txt)

Il JAR conserva i LICENSE e NOTICE aggregati, incluse le condizioni per font e profili colore di PDFBox, gli avvisi FastDoubleParser e Schubfach e il testo Apache-2.0. Sono presenti anche i moduli transitivi Jackson, FontBox, pdfbox-io e Commons Logging (Apache-2.0). I componenti di test restano esterni al runtime.

Il fondo AdE richiesto dai profili interessati ha SHA-256 `54d19bde466846da94579ef7bf7609e20f70146401e9fc3df324861461146167`. Il provvedimento attesta la disponibilità gratuita del modello sul sito dell’Agenzia. Non abbiamo verificato una licenza di ridistribuzione del PDF. Il fondo è acquisito separatamente dall’utente. Il codice ne verifica dimensione e hash prima dell’uso. Sorgenti e pacchetti distribuibili contengono soltanto il materiale F24Q e le dipendenze indicate. Il kit distribuibile usa esclusivamente allegati F24Q originali. Per il collaudo locale con il fronte dimostrativo si può indicare la copia identificata nel registro. I PDF esterni e i JAR ministeriali sono esclusi dalla distribuzione. [Registro dei formati e download del modello](format-specifications.md) · [Provvedimento 2012/74461, punto 1.2](https://def.finanze.it/DocTribFrontend/getContent.do?id=%7B178C882C-D254-4B2B-BD1A-A612976801B1%7D) · [Manifest del corpus](external-corpus.json)
