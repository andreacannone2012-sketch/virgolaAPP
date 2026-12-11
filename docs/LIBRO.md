# Modalità Libro — Virgola 2.0

## Aprire un PDF come libro

I PDF importati come libri si aprono nel lettore dedicato. Dal menu della nota si può anche uscire dalla modalità Libro per tornare alla modalità foglio normale.

- **Pagina singola o doppia**: automatico in base alla larghezza realmente disponibile; è possibile fissare singola o doppia per quel PDF. La copertina resta sempre singola, le pagine successive si accoppiano.
- **Sfogliare**: frecce, cursore in basso e scorrimento orizzontale con un dito quando la pagina è interamente visibile. Nella doppia pagina si avanza per spread.
- **Zoom e posizione**: con due dita si ingrandisce e si sposta lo spread come un unico foglio. Lo zoom è unico per libro; il punto centrale viene conservato per pagina, così si ritrova la stessa porzione quando si torna su una pagina già letta. Pagina e layout vengono ricordati per documento.
- **Scrivere e sottolineare**: penna, evidenziatore, gomma, testo, immagini e selezione agiscono sopra il PDF. Le annotazioni restano nel formato documento già usato da Virgola.
- **Appunti**: il pannello laterale si apre dalla barra del lettore, si può ridimensionare e chiudere. Non viene creata una nota Appunti durante l'importazione. Alla prima apertura esplicita si crea o si recupera il documento collegato; la larghezza e lo stato del pannello vengono ricordati.
- **Anteprime**: il lettore e le anteprime usano la stessa routine di rasterizzazione PDF. La copertina di libreria compone PDF, testo, immagini e annotazioni; miniature e copertine vengono validate e salvate in modo atomico.

## Collegamenti nel PDF

Con lo strumento **Mano/Link**:
- trascina per spostare la pagina senza scrivere o cancellare;
- tocca un collegamento PDF incorporato per seguirlo;
- se non c'è un'annotazione link in quel punto, Virgola controlla gli URL stampati nella pagina e, in seconda battuta, i QR;
- gli indirizzi web (HTTP/HTTPS) chiedono conferma prima di aprire il browser;
- se un QR contiene testo non web, Virgola mostra il contenuto e permette di copiarlo.

La lettura degli URL stampati usa le coordinate del testo estratto dal PDF; la scansione QR rasterizza soltanto la pagina toccata. Entrambe le operazioni avvengono localmente, senza inviare il documento a servizi esterni.

## Pagine, indice e segnalibri

La barra del lettore contiene elenco pagine, indice, segnalibri, frecce, cursore e numero pagina.
- **Indice**: letto dai capitoli incorporati nel PDF con PDFBox, fuori dal thread principale.
- **Miniature**: le pagine vengono mostrate con il contenuto del PDF e le annotazioni.
- **Segni**: elenco delle pagine su cui hai evidenziato, scritto o preso appunti.
- **Vai a pagina**: si può usare il numero stampato. Se differisce dalla numerazione PDF, il lettore mantiene lo scarto impostato.
- **Segnalibri**: vengono salvati per singolo libro nelle preferenze del dispositivo.

## Esportazione

Dal menu si può esportare il libro con gli Appunti affiancati. Sono incluse le pagine che hanno Appunti.

## Architettura

- LettoreLibro: stato, navigazione, superfici e sincronizzazione dello spread.
- MotorePdfLibro: unico proprietario del PdfRenderer nella sessione, coda seriale, cache LRU e rilascio delle risorse.
- LivelloPdfLibro: disegna il PDF dietro la superficie interattiva.
- SuperficiePaginaLibro: mantiene stabile la EditorView e commuta tra editor normale e livello annotazioni trasparente.
- LayoutLibro: policy pura per orientamento, larghezza e impaginazione degli spread.
- RilevatoreCollegamentiPdf: URL stampati tramite PDFBox e QR tramite ZXing, entrambi offline.
- Anteprima: usa la routine comune di rasterizzazione e il compositore delle annotazioni.

## Verifiche e limiti

- Test JVM per layout, navigazione, stato salvato e unicità delle icone.
- Test JVM e build CI di entrambe le varianti debug sono passati al commit `0f3b8283fb232224652b49b03f7bdcd474b469e9` (workflow Android — Virgola, esecuzione 158). Gli APK CI sono artefatti temporanei, non release di distribuzione.
- La verifica su tablet/dispositivo reale resta necessaria per controllare qualità del gesto, resa visiva, precisione dei rettangoli link/QR e prestazioni su PDF grandi.
- Le annotazioni link incorporate nel PDF dipendono dalle API di sistema supportate da Android; URL stampati e QR costituiscono il percorso di compatibilità.
- La cache delle bitmap è rigenerabile: PDF originali, tratti, oggetti e Appunti restano i dati persistenti.
