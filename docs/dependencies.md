# Dipendenze e licenze

Licenze dichiarate dai pacchetti utilizzati; nessuna libreria PDF AGPL introdotta.
L'elenco delle versioni eseguite è in `requirements-dev.lock`.

| Dipendenza | Licenza dichiarata | Scopo |
|---|---|---|
| Segno | BSD-3-Clause | QR Model 2 e misura della versione effettiva |
| base45 | MIT | Trasporto alfanumerico dei byte |
| Pillow | MIT-CMU | Occupazione raster e prove di degradazione |
| pypdf | BSD-3-Clause | Dimensioni, cifratura e lettura struttura PDF |
| cryptography, extra pypdf | Apache-2.0 / BSD-3-Clause | PDF sorgente cifrato AES |
| ReportLab, solo sviluppo | BSD | Fixture geometrica sintetica |
| zxing-cpp, solo sviluppo | Apache-2.0 | Lettura effettiva dei QR raster |
| pytest, solo sviluppo | MIT | Test |
| Ruff, solo sviluppo | MIT | Lint e formattazione |
| Poppler, eseguibili di sistema | GPL-2.0-or-later secondo distribuzione/build | Rendering e testo via processo separato |

Poppler è un prerequisito di sistema e non viene incorporato o redistribuito nel
package Python. Le licenze dei documenti fonte sono distinte da quelle del codice
e delle dipendenze. Nessuna licenza del repository è scelta per conto dell'autore.
