# Collaudo fisico con smartphone

## Quale PDF provare per primo

**Iniziare da `out/print-trial/05-comparison-sheet.pdf`: QR singolo nella colonna
di destra, modulo 0,40 mm, lato 35,60 mm, correzione Q.** È il caso a dieci righe
diversificate, compresso senza perdita: un solo simbolo evita la ricomposizione
e il modulo più grande permette di verificare prima la leggibilità ottica.
Poi confrontare il singolo centrale da 0,35 mm e quello sinistro da 0,30 mm.

La prova fisica precedente con tre QR da 12,3 mm è stata dichiarata dall'utente
non affidabile. Non sono disponibili modello del telefono, stampante, scala o
conteggio dei tentativi; questo è un esito riferito, non una statistica misurata.
**Nessuna nuova prova fisica è stata eseguita dall'agente.**

## Generazione

Dal repository, con dipendenze e Poppler installati come da README:

```bash
.venv/bin/python scripts/print_trial.py
```

La generazione lavora offline. Produce i cinque PDF e i report in
`out/print-trial/`; non sovrascrive un `physical-results.csv` già esistente.
Per confrontare margini diversi: `--margins 5 7 10` (valori in millimetri).

| PDF | Contenuto del collaudo |
|---|---|
| `01-single-qr.pdf` | Prima copia con dieci righe compilate; QR C0 singolo Q, 33,95 mm, sul secondo foglio |
| `02-double-qr.pdf` | Stesso caso, due frammenti D0/C0 Q da 26,95 mm sul secondo foglio |
| `03-compressed-qr.pdf` | Stesso caso compresso Z0, singolo Q da 31,15 mm sul secondo foglio |
| `04-extended-stress.pdf` | Dati opzionali estesi, singolo Z0/Q da 35,35 mm sul secondo foglio |
| `05-comparison-sheet.pdf` | Stesso caso base Z0/Q a 0,30/0,35/0,40 mm: tre singoli e tre coppie |

Nei primi quattro PDF il modello è a pagina 1, con **solo la prima copia**
compilata; la seconda è identica al sorgente. A pagina 2 ci sono i QR e le
dimensioni, seguiti dal testo integrale dei dati, per confronto senza strumenti.
I QR non entrano nel modello rispettando i vincoli verificati: sono quindi su
allegato, con un esito di impossibilità esplicito, non un overlay dichiarato riuscito.

Nel caso esteso l'operazione a 20 cifre non entra nelle 18 caselle di questo
esemplare. Non viene troncata: QR e trascrizione la conservano integralmente;
la legenda elenca i dati riportati solo nelle pagine allegate. Il dimostratore
non è un generatore completo di modulistica ufficiale.

## Stampa e controllo della scala

1. Selezionare A4 e **dimensioni effettive / 100%**. Disattivare "adatta", "riduci
   pagine grandi", stampa opuscolo e più pagine per foglio.
2. Stampare prima solo il foglio di confronto. Usare carta e qualità ordinarie
   del contesto reale, annotandole; non interpolare un'immagine o uno screenshot.
3. Misurare il segmento da 100 mm fra le due tacche. Registrare la misura reale
   nel CSV. Se differisce sensibilmente, correggere la scala prima di valutare
   la dimensione dei moduli; non correggere il risultato soltanto nel report.
4. Controllare che quiet zone, bordo del foglio e simboli non siano tagliati.
5. Dopo il confronto, stampare pagina 2 di `03-compressed-qr.pdf` e poi il caso
   esteso. Le pagine dati servono per controllare i valori; non occorre ristamparle
   a ogni tentativo. Tutti i documenti sono sintetici e non pagabili.

## Acquisizione e cinque tentativi esplorativi

Usare inizialmente la normale fotocamera del telefono, luce uniforme, niente
zoom digitale, foglio piano e nessun riflesso. Avvicinarsi gradualmente finché
il simbolo viene riconosciuto; evitare di inquadrare tutti i simboli insieme.

Per ogni configurazione fare **cinque tentativi**, riallontanando la fotocamera
fra uno e l'altro. Registrare anche fallimenti, numero di simboli letti e tempo.
Per due frammenti un tentativo completo richiede **entrambi** i QR e la verifica
dei dati; non contare due letture singole come due acquisizioni complete.

I contenuti sono testi offline `F24QC0:`, `F24QZ0:` oppure `F24QD0:`, non URL.
Se la fotocamera riconosce il simbolo ma non permette di mostrare/copiare testo,
registrare questa limitazione separatamente dall'insuccesso ottico. Un eventuale
scanner già presente sul telefono è una configurazione diversa: annotarne il nome.
Non sviluppare un'app dedicata per completare il test.

## Verifica locale delle stringhe

Salvare il testo acquisito in `out/print-trial/captured.txt`, UTF-8, una stringa
completa per riga. Non aggiungere virgolette, non cambiare maiuscole, spazi o
caratteri; anche uno spazio finale Base45 può essere significativo.

Per un QR singolo: una riga. Per la coppia: due righe `F24QD0:`, ordine libero.
Non mescolare la riga superiore singola del foglio di confronto con i due simboli
delle righe inferiori. Duplicati identici sono accettati, documenti diversi no.

```bash
.venv/bin/python scripts/verify_trial.py out/print-trial/captured.txt
```

Per lo stress esteso:

```bash
.venv/bin/python scripts/verify_trial.py out/print-trial/captured.txt \
  --case piene-globali-estesi
```

Lo strumento controlla involucro, CRC, hash, decompressione limitata, ricomposizione,
struttura e uguaglianza con il caso sintetico atteso. Stampa tutti i dati e
`VERIFICA RIUSCITA` soltanto se coincidono integralmente. Verificare comunque
CF, identificativo operazione, dieci righe e saldo contro la trascrizione PDF.
Una lettura riconosciuta ma con testo non verificabile non è un successo completo.

## Registrazione e finalisti

Usare `out/print-trial/physical-results.csv`, una riga per tentativo. Campi:
fase (`exploratory` o `finalist`), caso, variante, telefono/OS/app, stampante,
dpi, carta, scala, calibrazione misurata, numero tentativo, simboli letti,
acquisizione completa, corrispondenza dati, secondi e note.

Non contiene risultati precompilati. Dopo l'esplorazione scegliere le varianti
più leggibili e fare **almeno venti acquisizioni complete per finalista**,
preferibilmente con telefoni/stampanti diversi, mantenendo i gruppi separati.
Riportare successi/tentativi, errori di contenuto e tempi, senza scartare fallimenti.
Il riscontro di venti acquisizioni non certifica un'affidabilità universale:
serve per decidere se proseguire il pilot e quali condizioni verificare ancora.
