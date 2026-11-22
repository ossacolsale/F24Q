# Convalida ufficiale F24A0

## Esito della sessione

Il 22 novembre 2026 l'avviso AdE del 12 novembre identificava il controllo
F24A0 **7.4.6**. Nell'ambiente Linux disponibile entrambi gli indirizzi ufficiali
del pacchetto Desktop Telematico 1.4.0 hanno restituito un errore di verifica
del certificato TLS. Anche gli endpoint HTTPS della tabella di associazione
dei moduli autonomi (`ws.agenziaentrate.it` per il PDF,
`iws.agenziaentrate.it` per il JSON) erano irraggiungibili. I controlli TLS
sono stati mantenuti attivi. Il modulo non è stato eseguito e nessun file
è stato sottoposto all'Agenzia. [Avviso 7.4.6](https://telematici.agenziaentrate.gov.it/Main/Avviso?id=20261112135937) · [Distribuzione Desktop Telematico](https://telematici.agenziaentrate.gov.it/Main/Desktop.jsp) · [Specifiche di distribuzione dei controlli](https://telematici.agenziaentrate.gov.it/pdf/SpecificheTecnicheControlli.pdf)

## Procedura su una postazione con Desktop Telematico

1. Aprire Desktop Telematico. Nel gestore delle applicazioni verificare che
   siano installati Entratel e **Controlli per F24 Telematici (F24A0)**.
   Registrare la versione effettivamente installata.
2. Generare un file sintetico nella variante desiderata con la
   [guida F24Q](user-guide.md). Conservare il file originale e il suo hash.
   Usare esclusivamente **Documenti → Controlla → Singolo file** in Entratel.
3. Selezionare il file con **Sfoglia**, verificare che il tipo di documento
   sia **F24A0** e selezionare **Solo controllo**, se l'opzione è disponibile.
   Avviare il controllo. La procedura termina con la lettura del diagnostico.
4. Aprire il diagnostico prodotto dal controllo (tipicamente `.dgn`) con
   Desktop Telematico. Registrare il numero di documenti controllati,
   gli scarti, i codici di errore, la versione e l'ambiente. Per certificare
   un profilo controllare entrambi i sensi su esempi della stessa versione
   e verificare ogni delega, anche nelle forniture cumulative.
5. Conservare il diagnostico originale in locale. Con F24Q si può registrare
   l'esito dichiarato e collegarlo all'hash della fornitura e dell'evidenza.

[Manuale Entratel, § 8.2.1](https://telematici.agenziaentrate.gov.it/pdf/Manuale_Utente_Entratel.pdf)

```bash
java -jar "$JAR" check-report record f24a0-contribuente-2015 prova.f24 7.4.6 \
  not-run esito-locale.json
java -jar "$JAR" check-report verify esito-locale.json prova.f24 --json
```

Dopo un controllo effettivo, registrare `passed` o `failed` in un file
nuovo e aggiungere `--evidence percorso.dgn` a entrambi i comandi. La
verifica degli hash attesta la corrispondenza dei file alla registrazione.
F24Q conserva l'esito come `declared` perché il contenuto del diagnostico
è interpretato dall'operatore. La convalida strutturale F24Q, il controllo
formale AdE, l'accettazione di una delega da parte del canale e l'effettivo
addebito sono esiti distinti. F24Q si limita alla preparazione offline.
