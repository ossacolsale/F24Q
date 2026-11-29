# Evoluzione di F24Q

## Software 1.0.0 · note per la release

Una proposta aperta per rappresentare una delega F24 semplificata in un QR. Enti e gestionali possono produrre e leggere autonomamente i simboli. Il software comprende un lettore e compilatore web offline, una CLI Java e un kit per il confronto su carta e schermo.

F24Q è una proposta di Giancarlo Mangiagli. [Paternità e genesi](AUTHORS.md) · [Citazione](CITATION.cff)

- Il wire F24Q2 usa CBOR numerico con zlib, Base45 e CRC-32C. Il modello conserva il dizionario e la versione dei dati. I lettori riconoscono anche F24Q1. La libreria Java e il modulo JavaScript sono distribuibili localmente con un Conformance Kit.
- L’anteprima mobile mostra l’intero fotogramma. La scansione prosegue dopo un QR estraneo, gli importi si compilano in euro con virgola e la revisione precede l’esportazione.
- Lo ZIP comprende schemi, vettori, materiale per integratori e una presentazione istituzionale. I test di stampa usano due deleghe sintetiche. Per i profili che richiedono il fondo AdE, il JAR usa una copia locale verificata per hash.
- CBI e F24A0 storici restano disponibili per prove offline. I canali correnti, il pagamento e l’autenticazione del mittente esulano dalle capacità della release.

Le integrazioni per il pilota offline comprendono il PDF semplificato statico bidirezionale e i profili storici F24A0 verificati sui campioni documentati. Il profilo sperimentale F24EP a saldo zero resta disponibile per riprodurre i collaudi. [Matrice](docs/interoperability-matrix.md) · [Verifiche](docs/validation.md) · [Licenze](LICENSE.md)

## Evidenze delle versioni candidate

- [rc.5 · acquisizione adattiva e ispezione CBI](docs/rc5.md)
- [rc.4 · browser offline, import PDF e collaudi](docs/rc4.md)
- [rc.3 · schemi, API e controlli AdE](docs/rc3.md)
- [Versioni precedenti e verifiche di stampa](docs/validation.md)
