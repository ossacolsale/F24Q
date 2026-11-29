# Conformance Kit F24Q

Verifica gli hash del kit con `sha256sum -c SHA256SUMS`. I riferimenti sono sintetici. Un confronto riuscito verifica la delega tecnica per i vettori provati.

| Input da leggere | JSON da ricostruire |
|---|---|
| `src/test/resources/it/f24q/reference-v1.txt` e `reference-v2.txt` nella stessa cartella | `examples/f24-semplificato.json` |
| `src/test/resources/it/f24q/reference-v1-stress.txt` e `reference-v2-stress.txt` nella stessa cartella | `src/test/resources/it/f24q/stress.json` |
| `src/test/resources/it/f24q/reference-v2-exact.txt` | `src/test/resources/it/f24q/exact-v2.json` |
| `src/test/resources/it/f24q/reference-v2-unicode.txt` | L’IMU sintetica con gli indirizzi descritti sotto |
| `output/pdf/f24q-1.0.0/{semplificato-10,stress}.{txt,png,xml}` | Il corrispondente JSON nella stessa cartella |
| `src/test/resources/it/f24q/f24a0-2015-golden.f24` | `examples/f24a0-contribuente.json` |
| `src/test/resources/it/f24q/f24ep-2016-golden.f24` | `examples/f24ep-imu-zero.json` e contesto locale `examples/f24ep-imu-zero-contesto.json` |

I vettori F24Q2 IMU, stress ed exact sono prodotti con cbor2/zlib indipendenti dagli encoder di riferimento. Il vettore exact contiene 2⁶³−1, zeri iniziali, importo zero e booleano falso. Il caso stress aggiunge Unicode e campi estesi. Preserva l’ordine dei righi e gli spazi Base45.

Il vettore Unicode è generato in Node.js e verificato in Java. Il documento atteso è `examples/f24-semplificato.json` con `indirizzi.sedeLegale` e `indirizzi.residenza`. In entrambi, i campi `via`, `dettaglio`, `comune`, `provincia`, `cap` e `paese` contengono ciascuno 512 ripetizioni di U+1F600. Il JSON compatto con scalari UTF-8 occupa 25.429 byte. Il vettore verifica il conteggio dei byte UTF-8 nel limite logico del wire.

Verifica che il tuo lettore rifiuti `invalid-v1.txt` e i tre file `invalid-v2-*.txt` nella cartella delle risorse. Questi ultimi contengono rispettivamente CRC alterato, chiave CBOR duplicata e frame che supera il limite di decompressione.

Con Python 3 confronta l'output JSON del tuo lettore:

```sh
python3 sdk/conformance/check.py src/test/resources/it/f24q/exact-v2.json ottenuto.json
```

Esito atteso `Documenti coincidenti, con interi e tipi esatti.` Il comparatore restituisce 0 per uguaglianza, 1 per differenze e 2 per input invalido. L’identità del testo compresso è facoltativa. [Wire F24Q2](../../docs/wire-v2.md) · [Modello e wire storico](../../docs/protocol.md)
