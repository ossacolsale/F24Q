# F24Q — istruzioni operative

Baseline adattata da [AgentForge](https://github.com/ossacolsale/AgentForge-Universal-AGENTS.md/blob/main/AGENTS.md).

- Leggi `README.md` e i documenti pertinenti in `docs/`; controlla Git prima di modificare e conserva il lavoro esistente.
- Mantieni le modifiche entro il perimetro autorizzato. Preserva le API e la lettura F24Q1. Nessun agente secondario per attività gestibili direttamente.
- Java 17+ con Maven, sorgenti in `src/main/java/`. Mantieni riproducibili fixture, comandi e risultati.
- F24Q è sperimentale e offline: nessun pagamento, trasmissione o API bancaria. XML F24Q non è un tracciato ufficiale; profili AdE/CBI correnti disabilitati finché fonti vigenti e validatori non sono verificati; profili storici distinti utilizzabili per prove offline.
- Mai perdere campi fiscali, troncare dati o includere IBAN nel QR. Importi esclusivamente in centesimi interi; identificatori testuali preservati. CRC e QR non provano autenticità.
- Non inventare modulistica ufficiale. Allegato come scelta predefinita; overlay escluso senza verifica geometrica su entrambe le copie, quiet zone inclusa. Un'area bianca non autorizza a occupare un campo compilabile.
- Usa solo dati sintetici nei test e report. Registra provenienza, hash e limiti delle fonti; distingui documenti correnti verificati, storici e indisponibili.
- Verifica prima i casi mirati ed economici; esegui `mvn package` dopo modifiche al codice. Rendi espliciti controlli non eseguiti e limiti sperimentali; niente suite ripetute senza causa.
- Documenta requisiti e risultati nei file dedicati. Registra le licenze e le attribuzioni dei materiali distribuiti. Verifica gli archivi con la procedura in `docs/validation.md`.
- Comunica in italiano in modo sintetico.
- A chiusura di ogni modifica sostanziale, anche a fine conversazione, commit e push del codice sono autorizzati: eseguili alla prima occasione utile dopo le verifiche pertinenti. Includi solo file del lavoro richiesto, preserva modifiche estranee e non usare force-push. Deployment e altre operazioni distruttive richiedono autorizzazione separata.
