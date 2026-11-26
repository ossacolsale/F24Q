# Profili storici · prove offline

F24A0 e CBI restano disponibili per riprodurre i collaudi. Nuovi sviluppi sospesi in attesa di specifiche e riscontri indipendenti. Per i comandi impostare `JAR=target/f24q-1.0.0.jar`.

## QR e F24A0

L'esempio sintetico usa il sottoinsieme del tracciato contribuente 2015
verificato localmente. Un QR acquisito dalla fotocamera può essere salvato
come testo `F24Q1:` in UTF-8, preservando eventuali spazi finali. Anche
il formato `qr-png` è supportato.

```bash
java -jar "$JAR" convert json examples/f24a0-contribuente.json qr-text prova-qr.txt
java -jar "$JAR" convert qr-text prova-qr.txt json recuperato.json
java -jar "$JAR" validate json recuperato.json --fiscal
java -jar "$JAR" convert qr-text prova-qr.txt f24a0-contribuente-2015 prova.f24
java -jar "$JAR" inspect prova.f24 --json
java -jar "$JAR" convert f24a0-contribuente-2015 prova.f24 qr-png ritorno.png
java -jar "$JAR" compare json recuperato.json qr-png ritorno.png
```

Il passaggio successivo per un collaudo ministeriale è **Solo controllo**
in Desktop Telematico. La [procedura di controllo](official-validation.md)
spiega come leggere e registrare il diagnostico.

### Contesto F24A0

Il file `--context` è un oggetto JSON locale. Nel profilo contribuente,
in assenza di versante diverso, il fornitore deriva dall'anagrafica della
delega. Per il coobbligato 02, 03 o 07 indicare l'anagrafica completa del
`versante` nel gruppo. Se il fornitore non è ricavabile, scriverlo
esplicitamente in `fornitore`. Il sottoinsieme 2015 consente di lasciare
vuoto l'IBAN del contribuente, con eventuali coordinate da fornire sul
canale nella fase successiva al controllo. Nessun conto viene inferito.

L'intermediario usa `origine` `E` per conto dei contribuenti e `Y` per
conto dell'intermediario. Serve `fornitore` con codice fiscale e anagrafica.
Per `Y` occorre il parametro esplicito `accettaAddebitoIntermediario` e
l'IBAN dell'intermediario con titolare coerente se viene compilato nel file.
Per `E` con saldo positivo, inserire nel gruppo il
`codiceFiscaleTitolare` e un `iban` oppure l'oggetto `bban` con
`abi`, `cab`, `conto` e `cin`. Nei gruppi a saldo zero omettere
i campi di addebito. Sono supportati inoltre `campoUtente`,
`indirizziFornitore` e, a seconda del profilo, i recapiti del fornitore o
del versante.

`gruppi` è un array ordinato. Ogni elemento specifica `numeroDeleghe`
e le eventuali informazioni condivise dal gruppo M, come `versante`,
`indirizzoVersante` e riferimenti utente. Se omesso, il contribuente
produce un solo gruppo. L'intermediario crea un gruppo per delega.
Quando si importa un tracciato storico, `context` ricostruisce il JSON del
canale in un percorso locale. Su sistemi POSIX gli output hanno permessi
`0600`. Proteggere il contesto e il diagnostico perché possono riferirsi
a informazioni personali o bancarie.

```bash
java -jar "$JAR" convert f24a0-intermediario-2015 cumulativo.f24 json-batch deleghe.json
java -jar "$JAR" context f24a0-intermediario-2015 cumulativo.f24 contesto-locale.json
java -jar "$JAR" extract auto cumulativo.f24 2 qr-png seconda-delega.png
java -jar "$JAR" convert json-batch deleghe.json f24a0-intermediario-2015 ricostruito.f24 \
  --context contesto-locale.json
```

### CBI F4 storico

Il formato `cbi-f24-f4-2015` richiede un contesto con `mittente`
(codice SIA), `ricevente` (ABI), `creazione` (GGMMAA),
`supporto`, `veicolatore` e l'array `deleghe` allineato agli
input. In ciascuna voce indicare `protocollo`, `cab`, `conto`,
`flagFirmatario`, `titolare`, `tipoTitolare`, `mittenteFisico`,
`abiAttestazione` e `cabAttestazione`. `cin` è richiesto per validare
coordinate che comprendono paese e cifre di controllo. Il domicilio
fiscale del contribuente, la data e il saldo positivo fanno parte dei
dati F24Q. Se ufficio, atto o operazione si riferiscono a uno o più righi
tra più righi della stessa sezione, il contesto richiede gli indici a
base 1 in `ufficioRighe`, `attoRighe` o `operazioneRighe`.

Il sottoinsieme accetta il riferimento nullo `00000000`. Le tabelle
CBI che assegnano i formalismi ai singoli tributi vanno acquisite prima
di interpretare riferimenti valorizzati. Se un anno o un riferimento è
presente in F24Q, l'export rifiuta la conversione. Il file di contesto
può essere estratto da una fornitura F4 appartenente al profilo.

```bash
java -jar "$JAR" convert cbi-f24-f4-2015 storico.f24 json-batch deleghe-cbi.json
java -jar "$JAR" context cbi-f24-f4-2015 storico.f24 contesto-cbi.json
java -jar "$JAR" convert json-batch deleghe-cbi.json cbi-f24-f4-2015 ricostruito-cbi.f24 \
  --context contesto-cbi.json
```
