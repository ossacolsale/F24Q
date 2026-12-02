# Verifiche e manutenzione

## Software 1.0.0 e wire F24Q2 · 29 novembre 2026

Java 17 con `mvn package` ha superato 41 test. Cinque controlli del corpus esterno e il PDF Genzano sono stati saltati. I 5 test Python e i 3 test web con Firefox 146.0.1 sono superati. La suite web conserva tutte le nove scene originali per entrambi i wire. Verifica inoltre foto, fotocamera sintetica, integrità CRC, revisione, file sovradimensionati, esportazione JSON/XML e rigenerazione del QR.

Il Conformance Kit comprende anche un vettore Node ↔ Java con caratteri Unicode supplementari vicino al limite del modello. Il confronto ottico, i valori di prestazione e le istruzioni del kit da 60 mm sono nelle [prove di acquisizione](acquisizione-ottica.md).

La distribuzione è stata verificata da una directory estratta con checksum, esempi Java e Node, compilazione TypeScript, esempio browser, CLI e vettori indipendenti. [Guida SDK](integration-guide.md)

## Compilare e confezionare

Dal checkout dei sorgenti, usare JDK 17, Maven, Python 3.14 e Node 22. La CI installa il Firefox selezionato dal lockfile e verifica la distribuzione.

```sh
mvn package
python3 -m unittest discover -s scripts/tests
npm ci --ignore-scripts --prefix web
(cd web && npx playwright install firefox)
npm test --prefix web
python3 scripts/assembla-release.py
(cd target && sha256sum -c f24q-1.0.0.sha256 f24q-1.0.0-conformance.sha256 f24q-1.0.0.tgz.sha256)
```

Per ripetere l'assemblaggio, scegliere destinazioni nuove con `--archive` e `--kit`. Verificare anche `sha256sum -c SHA256SUMS` nella radice di ogni ZIP estratto. La versione software è dichiarata nel POM, nel manifesto npm e nell'assemblatore. Per una release, allineare questi riferimenti, `CITATION.cff` e il changelog prima di associare gli artefatti verificati al tag del commit.

Il [corpus esterno](external-corpus.md) descrive i test facoltativi per Tax Automation Lab. Il modello statico AdE si fornisce con `-Df24q.template=/percorso/modello.pdf`. Per confronti su monitor e carta usare il [kit ottico](acquisizione-ottica.md#confronto-su-monitor-e-carta).

## Collaudo AcroForm Genzano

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
Per il modello statico è disponibile il profilo separato descritto nella [guida operativa](user-guide.md#convertire-il-pdf-semplificato-statico-in-entrambe-le-direzioni).

```bash
JAR=target/f24q-1.0.0.jar
CORPUS=/percorso/al/corpus
ADE_JARS=/percorso/ai/validatori
java -cp "$JAR" scripts/CompilaSemplificato.java "$CORPUS/genzano" \
  examples/f24-semplificato-10.json target/genzano-sintetico.pdf
java -jar "$JAR" convert auto target/genzano-sintetico.pdf qr-text target/genzano-qr.txt
java -jar "$JAR" convert qr-text target/genzano-qr.txt f24a0-contribuente-2015 target/genzano.f24
python3 scripts/check-ade.py --jar-dir "$ADE_JARS" --work target/ade-pdf target/genzano.f24
mvn -Df24q.corpus="$CORPUS" -Df24q.genzanoFixture=target/genzano-sintetico.pdf package
```

## Evidenze precedenti

| Revisione | Risultato documentato |
|---|---|
| rc.2 · 22 novembre 2026 | 24 test Java. Golden F24A0 indipendente di 7.600 byte. Verifiche su CBI F4, fronte PDF alterato, AcroForm con valore incoerente e controlli formali locali. |
| rc.3 · 24 novembre 2026 | 32 test Java con corpus e PDF Genzano. Batteria F24A0 in [convalida ufficiale](official-validation.md#batteria-automatizzata-f24a0-746). |
| rc.4 · 24 novembre 2026 | 35 test Java, 3 Python e 2 web. Scambio di PNG, testo, XML e JSON tra Java e browser. Tre campioni aggiuntivi positivi in AdE 7.4.6. |
| 26 novembre 2026 | 37 test Java con corpus e Genzano, 5 Python e 2 web. Nove scene sintetiche F24Q1 da 1920 × 1080, inclusi simboli da 1064 e 1040 pixel ai bordi. |
| 29 novembre 2026 | Verificati QR → PDF semplificato → QR e ricostruzione F24EP a saldo zero. La prima batteria F24Q2 aveva un fallimento a 302 pixel, poi risolto come descritto nel [rapporto ottico](acquisizione-ottica.md). |

## Collaudo fisico storico di F24Q1

Nelle prove della versione candidata rc.5 sono stati acquisiti un semplificato da dieci righi e lo stress da dieci
righi su schermo, carta e da fotografia JPEG. Il server HTTPS locale ha
funzionato. Una migliore illuminazione artificiale ha permesso di
superare le difficoltà incontrate nella scansione diretta.

Con `compare json ... json ... --json` e con la riscrittura canonica
`convert json ... json ...`, tutte e quattro le acquisizioni
corrispondono integralmente ai riferimenti del repository. I tre JSON
stress sono anche identici byte per byte fra loro. I saldi ricalcolati
sono 474791 centesimi per il normale e 6043362794827069 per lo stress.
Il controllo fiscale formale del normale passa. Lo stress contiene
un codice fiscale deliberatamente sintetico che il controllo formale
rifiuta. Il collaudo fisico riguarda le quattro acquisizioni completate.
Telefono, browser, numero di tentativi e tasso di riuscita non
sono stati rilevati.

Sul banco Firefox 146.0.1 (Playwright 1.58.2), sette scene sintetiche
da 1920 × 1080 hanno usato gli stessi pixel e jsQR per entrambe le
strategie. Il test verifica il testo integrale del QR.

| Scene sintetiche | Limite fotocamera rc.4 / adattivo rc.5 | Limite foto rc.4 / adattivo rc.5 |
| --- | --- | --- |
| Normale integro | sì / sì | sì / sì |
| Stress integro | sì / sì | no / sì |
| Stress ridotto | no / sì | sì / sì |
| Normale ruotato di 8° | no / sì | sì / sì |
| Stress con sfocatura moderata | sì / sì | sì / sì |
| Stress con luce ridotta | sì / sì | sì / sì |
| Stress decentrato | no / sì | sì / sì |
| Totale | 4/7 → 7/7 | 6/7 → 7/7 |

## Esiti su carta precedenti alla versione Java

- Tre QR da 12,3 mm stampati sul fronte hanno dato una lettura inaffidabile.
- I due QR singoli delle prove successive hanno restituito integralmente il
  contenuto atteso. Il segmento nominale da 100 mm misurava 94 mm.
- Il QR SX da 82,5 mm sul retro ha restituito tutti i 2.577 caratteri.
- Nella prova A4 di riduzione, il QR SX più piccolo era di 49,5 mm includendo
  la quiet zone. È stato letto integralmente da un telefono a poco meno di
  45 mm misurati sul foglio, come riportato dall'utente.

Queste misure riguardano il prefisso sperimentale SX.

I resoconti originali delle [rc.3](https://github.com/ossacolsale/F24Q/blob/b32ef22/docs/rc3.md), [rc.4](https://github.com/ossacolsale/F24Q/blob/b32ef22/docs/rc4.md) e [rc.5](https://github.com/ossacolsale/F24Q/blob/b32ef22/docs/rc5.md) restano consultabili nella revisione storica. Le istruzioni di compilazione correnti sono quelle sopra.
