# Decisioni e opzioni di riserva

## D-002 — Conversione bidirezionale fra QR e formati ufficiali

**Requisito approvato il 22 novembre 2026.** La versione candidata
implementa il protocollo QR, il PDF demo, l’import AcroForm e i profili storici F24A0 e CBI F4. Gli adapter verso i tracciati di
versamento vigenti sono in attesa delle verifiche indicate nelle [fonti](sources.md).

F24Q deve consentire di scegliere il formato ufficiale di destinazione quando
si parte da un QR e di generare QR a partire da ciascun formato ufficiale
supportato. Il catalogo deve indicare canale, variante, versione, direzioni
disponibili e stato di convalida. Ogni nuova specifica ufficiale verificata può
entrare nel catalogo tramite un adapter dedicato. L'interscambio esterno si
basa sui formati pubblicati dai rispettivi titolari.

| Formato o canale | Appunto per l'implementazione |
|---|---|
| F24A0 AdE | Supportare i tracciati posizionali per invio in proprio e per intermediari (Entratel, comprese le forniture cumulative). Verificare specifiche applicabili e controllo Desktop Telematico. |
| Varianti F24 AdE | Censire F24 Accise, F24 Elementi Identificativi (ELIDE) e F24 Enti Pubblici (F24EP). Verificare per ciascuna il tracciato applicabile e i campi da aggiungere al modello dati del QR. |
| F24 CBI | Supportare il tracciato bancario dopo acquisizione delle specifiche applicabili, tenendo conto delle eventuali varianti di istituto. |
| XML F24 SISTER | Trattare l'XML come formato del servizio SISTER per lo specifico flusso documentato. Verificare specifica, esempi e compatibilità dei dati prima di abilitarlo. |
| PDF F24 semplificato | Prevedere la conversione in entrambe le direzioni per modelli e revisioni verificati. In importazione, segnalare campi illeggibili o ambigui. La stampa dimostrativa è una modalità esplicita. |
| F24 Web e servizi online | Censire eventuali file ufficiali importabili o esportabili dal servizio. Creare un adapter solo in presenza di un formato di scambio documentato. |

### Criteri di accettazione

- Importare ed esportare offline, con scelta del formato e della variante.
  Se una fornitura contiene più deleghe, consentire di scegliere una delega
  oppure produrre un QR per ciascuna delega rappresentabile.
- Verificare in entrambe le direzioni che ogni dato rappresentabile rimanga
  identico, inclusi importi in centesimi e identificativi con zeri iniziali.
- Prima di completare la conversione, indicare i campi obbligatori mancanti,
  quelli privi di corrispondenza e quelli oltre i limiti del formato scelto.
  Bloccare le conversioni che perderebbero campi fiscali e rifiutare i payload
  oltre capienza. Per eventuali coordinate di addebito richieste dal tracciato,
  acquisire il valore localmente ed esplicitamente in fase di export. L'IBAN
  resta escluso dal QR operativo secondo la regola del progetto.
- Per ogni adapter documentare fonte, versione e limiti, confrontare esempi
  sintetici nelle due direzioni e verificare l'output con il validatore
  ufficiale applicabile prima di dichiarare la compatibilità. Nessuna
  conversione avvia una trasmissione o un versamento.

Fonti di partenza: [specifiche F24A0 del 2015](https://www.cgiamestre.com/wp-content/uploads/2015/03/Agenzia-delle-Entrate-Provvedimento-9-marzo-2015-n.-33665.pdf),
[avviso AdE sul controllo F24A0 del 12 novembre 2026](https://telematici.agenziaentrate.gov.it/Main/Avviso?id=20261112135937),
[guida di un gestionale con export Entratel e CBI](https://help.zucchetti.it/cms/kb/soluzioni/software-gestionali/tieni-il-conto-pro/supporto-e-risorse/aree-applicative/adempimenti-fiscali/modello-f24.html),
[istruzioni XML SISTER](https://assistenzaipocat.agenziaentrate.gov.it/Knowledgebases/new_Sister_TP/attach/SISTER_Istruzioni%20Compilazione%20Modello%20F24.pdf)
e [F24 Web](https://telematici.agenziaentrate.gov.it/Main/F24web.jsp).

## D-001 — F24 ultrasemplificato (proposta non implementata)

Se il layout tradizionale non offre spazio per QR leggibili con dati completi,
valutare in una fase distinta un nuovo layout sperimentale, provvisoriamente
"F24 ultrasemplificato": tutti i campi del semplificato, due copie e QR sufficientemente
grandi su un unico A4, con quiet zone e margini di stampa espliciti.

Stato: **idea di riserva; nessun nuovo modello disegnato o implementato**.
Non sarebbe automaticamente un modello valido per pagamenti: adozione e impiego
andrebbero valutati separatamente con i soggetti competenti e le fonti normative
vigenti. L'attuale studio conserva la modulistica acquisita e produce allegati
quando non trova una configurazione interna compatibile con i vincoli.

## Consolidamento 1.0.0

Il formato wire v1 e i suoi vettori storici sono congelati. La presentazione in euro appartiene al solo editor. La fotocamera espone tutto il fotogramma e conserva il campionamento adattivo. Il fondo AdE rimane disponibile per confronti locali tramite copia verificata per SHA-256. Il kit distribuibile stampa due allegati autonomi senza riprodurre il modulo. [Specifica](protocol.md) · [Condizioni dei materiali](dependencies.md)


## Wire F24Q2

Lo studio comparativo ha selezionato CBOR deterministico con chiavi numeriche, CRC-32C, zlib e Base45 con correzione M. Il prefisso F24Q2 identifica il nuovo wire. Il modello dei dati conserva la versione 1. La lettura del wire storico F24Q1 è mantenuta. [Misure](wire-optimization-study.md) · [Specifica](wire-v2.md)

Il confronto ottico su entrambe le implementazioni e sulle otto maschere conferma il congelamento di F24Q2. Il ritaglio alternativo appartiene al lettore web. Il requisito per un lettore indipendente è consegnare il testo QR integrale al decoder del wire. [Chiusura e risultati ottici](acquisizione-ottica.md)
