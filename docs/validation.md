# Verifiche

Il comando `mvn package` esegue i test JUnit e genera il JAR. Le prove
coprono lettura di un vettore generato indipendentemente, documenti sintetici
da una e dieci righe, importi lunghi, Unicode, zeri iniziali, input non valido,
ritorno da PNG e dal retro del PDF. Il PDF è stato verificato con Poppler per
entrambe le pagine. I binari di build sono esclusi da Git.

## Esiti su carta precedenti alla versione Java

- Tre QR da 12,3 mm stampati sul fronte hanno dato una lettura inaffidabile.
- I due QR singoli delle prove successive hanno restituito integralmente il
  contenuto atteso. Il segmento nominale da 100 mm misurava 94 mm.
- Il QR SX da 82,5 mm sul retro ha restituito tutti i 2.577 caratteri.
- Nella prova A4 di riduzione, il QR SX più piccolo era di 49,5 mm includendo
  la quiet zone. È stato letto integralmente da un telefono a poco meno di
  45 mm misurati sul foglio, come riportato dall'utente.

Le prove fisiche riguardano il prefisso di collaudo SX. Resta da verificare
su carta il QR della versione Java e da misurare la ripetibilità. La
compatibilità ufficiale con i canali di versamento richiede prove ulteriori
descritte nelle [fonti](sources.md).

Il prototipo Python, la modulistica storica, la documentazione del benchmark
e gli artefatti di collaudo restano consultabili nella revisione
[9a46384](https://github.com/ossacolsale/F24Q/tree/9a46384).
