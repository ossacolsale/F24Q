# Sicurezza e interoperabilità

- Il programma legge file locali. Non include client HTTP, URI remoti, banche,
  autenticazione, IBAN, firma o invio di pagamenti. I comandi finali ipotizzati nel
  piano non sono ancora esposti.
- Le fixture sono sintetiche e contengono CF deliberatamente non validi: non
  identificano contribuenti. Passare i controlli dei campioni non significa superare
  la validazione fiscale, né identificare una persona.
- Il CRC-32C misura integrità accidentale. Non autentica l'emittente; non fornisce
  cifratura. I dati dentro un QR sono leggibili da chiunque possieda il documento.
- Base45, quiet zone e correzione QR sono strumenti di trasporto. Le letture delle
  prove sono confrontate con la stringa attesa completa, non solo con l'esistenza
  di un simbolo riconosciuto.
- Nessun campo sconosciuto viene ignorato dal candidato posizionale: il campione
  viene rifiutato. Assenza, zero, false e stringhe presenti restano distinti; non si
  tronca mai un payload per adattarlo al QR. Gli overflow sono righe esplicite CSV.
- Il limite P0 del JSON nominativo è 32768 byte per campione. Non è un decoder di
  input ostili: il parser XML sicuro, i limiti del futuro decoder e le estensioni
  critical/non-critical appartengono alla fase 2.
- Poppler viene eseguito senza shell con timeout e solo sul PDF locale. Il PoC non
  modifica il PDF analizzato. Per file non fidati resta appropriato un ambiente
  isolato e aggiornato; il raster non costituisce una verifica semantica del modulo.
- La futura applicazione dovrà mostrare i dati analizzati e separare codificabilità,
  plausibilità fiscale, conformità del tracciato e accettazione/esecuzione bancaria.
  Non è stata realizzata alcuna conferma di pagamento, perché qui non esiste invio.
