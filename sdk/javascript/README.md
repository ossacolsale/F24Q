# F24Q per JavaScript e TypeScript

Il modulo usa le API standard CompressionStream, DecompressionStream, Blob e TextEncoder. Gli interi sono bigint. Usa parseJSON e toJSON del modulo per i file F24Q. I testi generati hanno prefisso F24Q2 e il lettore riconosce anche F24Q1.

Dal pacchetto estratto, installa localmente il tarball senza servizi esterni.

```sh
npm install --prefix "$PWD" --offline --ignore-scripts ./sdk/javascript/f24q-1.0.0.tgz
node sdk/javascript/example.mjs examples/f24-semplificato.json
```

Il browser può importare direttamente web/f24q.mjs da una copia locale servita via HTTP o HTTPS. La specifica e la guida sono nel repository F24Q.
