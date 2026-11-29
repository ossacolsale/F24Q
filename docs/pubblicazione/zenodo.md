# Archiviare F24Q e ottenere un DOI

La priorità è archiviare soltanto materiali autorizzati. Per F24Q il deposito manuale consente di scegliere uno ZIP sorgente approvato e descrivere le licenze dei diversi materiali. Se viene scelto l’archivio automatico, verifica prima quali file del repository riceverà Zenodo.

## Integrazione con GitHub

1. Accedi a Zenodo e collega il tuo account GitHub. Dopo il via libera alla divulgazione, sincronizza l’elenco dei repository nella schermata GitHub di Zenodo e abilita F24Q **prima** di pubblicare la prima release. [Abilitare un repository](https://help.zenodo.org/docs/github/enable-repository/)
2. Controlla l’archivio sorgente del commit da rilasciare, i metadati e le licenze. Se l’archivio è adatto, pubblica la release GitHub approvata e verifica l’arrivo del record e i file effettivamente archiviati. La sola creazione di un tag non sostituisce la pubblicazione della release. [Archiviare una release](https://help.zenodo.org/docs/github/archive-software/github-upload/)
3. Verifica il DOI della versione e l’eventuale DOI di tutte le versioni. Inserisci i riferimenti pertinenti in `CITATION.cff`, nel README, nelle note di release e sul sito personale dopo aver controllato il record a cui risolvono. Il DOI rende identificabile e citabile il record nel tempo e documenta la sua pubblicazione. La verifica di diritti e paternità segue un percorso distinto. [DOI in Zenodo](https://help.zenodo.org/docs/deposit/describe-records/reserve-doi/)

## Deposito manuale

Carica un solo ZIP con i sorgenti approvati in un deposito di tipo **Software**. Questo è il formato richiesto per l’archiviazione in Software Heritage attraverso Zenodo. Il pacchetto offline con JAR e kit di stampa resta tra i download della release.

Copia autore, titolo, versione e riferimenti da `CITATION.cff`. Indica Apache-2.0 per software, schemi e fixture originali e CC BY 4.0 per specifica, documentazione e grafica originali. Usa la descrizione del record e `LICENSE.md` per definire il perimetro di ogni licenza e rinviare agli avvisi dei componenti di terzi. Controlla che la licenza mostrata nel record corrisponda ai file effettivi. Pubblica il deposito soltanto dopo l’approvazione dei suoi contenuti. [Caricamento manuale](https://help.zenodo.org/docs/github/archive-software/manual-upload/) · [Licenze multiple](https://help.zenodo.org/docs/deposit/describe-records/licenses/)

Il repository usa `CITATION.cff` come unica fonte bibliografica, senza duplicare gli stessi dati in `.zenodo.json`. Zenodo può leggerlo per l’integrazione automatica e darebbe precedenza a un eventuale `.zenodo.json`. La licenza principale in `CITATION.cff` riguarda il software citato. I metadati effettivi di un deposito misto vanno controllati insieme al pacchetto prima di renderlo pubblico. [Metadati Zenodo per GitHub](https://help.zenodo.org/docs/github/describe-software/zenodo-json/)
