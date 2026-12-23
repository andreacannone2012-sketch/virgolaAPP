# Modalità Libro — Virgola 2.0

Questo documento descrive ciò che è presente nel codice. Le voci ancora aperte sono raccolte in "Da verificare e da fare".

## Aprire un PDF come libro

I PDF importati come libri si aprono nel lettore dedicato. L'importazione (`StatoApp.importaPdf`, `Archivio.notaDaPdf`) crea una nota con `conPdf = true` e `inLibri = true` e una pagina della nota per ogni pagina del PDF. Non crea Appunti.

La nota PDF si apre subito in modalità libro. Dal menu ⋮ dell'editor si può scegliere "Esci dalla modalità libro" oppure "Leggi come libro"; la scelta è salvata per documento (`Preferenze.apriComeLibro`).

- **Pagina singola o doppia**: automatico in base alla larghezza realmente disponibile dopo il pannello Appunti; si può fissare singola o doppia per quel PDF. La copertina (pagina 0) resta sempre singola; le pagine successive si accoppiano: 1–2, 3–4, 5–6 (indici zero-based). Policy in `ui/libri/model/LayoutLibro.kt`.
- **Sfogliare**: frecce precedente/successiva, cursore nella barra in basso, numero pagina cliccabile per "Vai a pagina", scorrimento orizzontale con un dito quando la pagina è interamente visibile (`LibroUi.kt`, `girandoColDito`). Nella doppia pagina si avanza per spread.
- **Zoom e posizione**: con due dita si ingrandisce e si sposta lo spread come un unico foglio (`zoomUnicoDoppia` in `LibroUi.kt`, `SessioneEditor.zoomLibroDoppia`). Lo zoom è unico per libro; il punto centrale è conservato per pagina e salvato come valore normalizzato rispetto al fit (`Preferenze.vistaLibro`, `Preferenze.salvaVistaLibro`). Pagina, layout, segnalibri, scarto dei numeri e pannello Appunti sono ricordati per documento.
- **Scrivere e sottolineare**: penna, evidenziatore, gomma, testo, immagini e selezione agiscono sopra il PDF. Le annotazioni restano nel formato documento già usato da Virgola (`.tp` e `.oggetti.json`).
- **Appunti**: il pannello laterale si apre dalla barra del lettore, si può ridimensionare e chiudere. Non viene creata una nota Appunti durante l'importazione. Alla prima apertura esplicita si crea o si recupera il documento collegato (`Archivio.appuntiDelLibro`, `SessioneEditor.apriChiudiPannelloAppunti`). Larghezza e stato aperto/chiuso sono salvati per libro nelle preferenze.
- **Anteprime**: la libreria crea la copertina con `Anteprima.crea`: compone pagina PDF, oggetti e tratti. Per il PDF usa prima `MotorePdfLibro.renderizzaDiretta`; se manca, ripiega su `PdfSfondo.immagineAttesa`; se anche questo non produce l'anteprima completa, `CopertinaPdf.crea` genera una copertina semplice dalla prima pagina. Le miniature del pannello pagine usano `SessioneEditor.miniatura`, che rasterizza il PDF direttamente, compone gli oggetti e i tratti e salva il WebP in modo atomico. Copertine e miniature vengono validate con `Anteprima.valida`.

## Collegamenti nel PDF

Con lo strumento **Mano/Link** (`SessioneEditor.toccaCollegamentoPdf`):
- trascina per spostare la pagina senza scrivere o cancellare;
- tocca un collegamento PDF incorporato per seguirlo (`PdfSfondo.collegamento`, API di sistema Android 15+ o S Extension 13+);
- se il collegamento incorporato non c'è o non è disponibile, `RilevatoreCollegamentiPdf` controlla gli URL stampati nella pagina e, in seconda battuta, i QR;
- gli indirizzi web (HTTP/HTTPS) chiedono conferma prima di aprire il browser;
- se un QR contiene testo non web, Virgola mostra il contenuto e permette di copiarlo.

La lettura degli URL stampati usa le coordinate del testo estratto dal PDF; la scansione QR rasterizza soltanto la pagina toccata. Entrambe le operazioni avvengono localmente. I collegamenti interni portano alla pagina di destinazione; dopo un salto compare `BarraTornaDaSalto` per tornare indietro.

## Pagine, indice e segnalibri

La barra del lettore (`BarraLibro` in `LibroUi.kt`) contiene:
- apertura di `SfogliaLibro`, con le schede **Pagine**, **Indice**, **Segnalibri** e **Segni**;
- ricerca nel testo della pagina corrente (`DialogCercaLibro` → `RicercaTestoPdf`);
- segnalibro sulla pagina o sulle due pagine visibili;
- apertura/chiusura del pannello Appunti;
- cambio pagina singola/doppia;
- frecce, cursore e numero di pagina.

Dettagli:
- **Indice**: letto dai capitoli incorporati nel PDF con PDFBox (`IndicePdf.leggi`), fuori dal thread principale (`SessioneEditor.capitoli`).
- **Miniature**: le pagine vengono mostrate con il contenuto del PDF e le annotazioni (`SessioneEditor.miniatura`).
- **Segni**: elenco delle pagine su cui hai evidenziato, scritto o preso appunti (`SessioneEditor.pagineConSegni`).
- **Vai a pagina**: si può usare il numero stampato. Se differisce dalla numerazione PDF, il lettore mantiene lo scarto impostato (`StatoLettoreLibro.nomePagina`, `vaiAStampata`).
- **Segnalibri**: vengono salvati per singolo libro nelle preferenze del dispositivo; si può dare un'etichetta facoltativa.

## Esportazione

Dal menu ⋮ dell'editor, con "Esporta con appunti a lato (PDF)", si esporta il libro con gli Appunti affiancati (`EsportaLibro`). Sono incluse solo le pagine il cui foglio di Appunti ha tratti o oggetti. Ogni pagina esportata è un'immagine: a sinistra la pagina del libro, a destra gli Appunti.

Le altre voci del menu esportano la nota con `EsportaPdf` (PDF vettoriale, oppure la pagina corrente come immagine) o il testo con `ui/esporta/Esporta.kt`.

## Architettura

File e classi presenti nel repository:

- `ui/editor/SessioneEditor.kt`: sessione della nota aperta. Possiede il `Documento`, gli strumenti, il salvataggio, gli Appunti del libro, l'esportazione e il ciclo di vita delle viste. Apre `PdfSfondo` per il PDF della nota e delega la navigazione libro a `LettoreLibro`. In una sessione libro convivono quindi `PdfSfondo` (aperto qui) e `MotorePdfLibro` (aperto dal lettore).
- `ui/editor/LettoreLibro.kt`: confine del lettore. Coordina `StatoLettoreLibro` e `SuperficiLibro`, espone pagina, segnalibri, salti, viste e motore, e gestisce apertura/chiusura della modalità libro.
- `ui/editor/StatoLettoreLibro.kt`: stato di navigazione persistente (pagina, preferenza singola/doppia, segnalibri ed etichette, scarto numeri, salto precedente) tramite `Preferenze`.
- `ui/editor/SuperficiLibro.kt`: crea `MotorePdfLibro`, la vista destra e le viste Appunti. Collega le viste attive in doppia pagina. Se il motore non si apre, usa come ripiego il `PdfSfondo` fornito da `SessioneEditor`.
- `ui/editor/LibroUi.kt`: layout Compose del lettore e del pannello Appunti, barra `BarraLibro`, `SchermoIntero`, gestione dello zoom unico e dello scorrimento per girare pagina.
- `ui/editor/SfogliaLibro.kt`: dialogo con pagine, indice, segnalibri e segni.
- `ui/editor/PannelloPagine.kt`: pannello delle pagine della nota in modalità foglio.
- `ui/libri/model/LayoutLibro.kt`: policy pura per larghezza del pannello Appunti, scelta singola/doppia e sequenza degli spread.
- `ui/libri/reader/MotorePdfLibro.kt`: motore del lettore. Una coda seriale possiede il `PdfRenderer`; apertura e rendering avvengono fuori dal thread UI; richieste uguali vengono unite; cache LRU con budget; callback sul main thread; chiusura deterministica. La funzione statica `renderizzaDiretta` è usata da anteprime, miniature e QR quando non c'è una sessione aperta.
- `ui/libri/reader/LivelloPdfLibro.kt`: disegna il PDF dietro la superficie interattiva, con la stessa matrice pagina-schermo di `FoglioView`. Tiene una cache locale di bitmap e le richiede a `MotorePdfLibro`.
- `ui/libri/reader/SuperficiePaginaLibro.kt`: ospita la `EditorView` stabile e aggiunge o toglie `LivelloPdfLibro`. In modalità libro imposta `FoglioView.soloAnnotazioni = true` e `disegnaPdf = false`; fuori dalla modalità libro ripristina il disegno normale.
- `pdf/PdfSfondo.kt`: renderer usato dall'editor in modalità foglio e come ripiego del lettore. Ha un esecutore dedicato, una cache statica condivisa di bitmap e la lettura delle dimensioni delle pagine (`PdfSfondo.dimensioni`).
- `editor/Anteprima.kt` e `pdf/CopertinaPdf.kt`: generazione di copertine per la libreria, con composizione di PDF, oggetti e tratti e salvataggio WebP validato.
- `pdf/RilevatoreCollegamentiPdf.kt`: URL stampati tramite PDFBox e QR tramite ZXing, entrambi offline.
- `pdf/RicercaTestoPdf.kt`: ricerca nel testo estraibile della pagina del PDF.
- `pdf/IndicePdf.kt`: lettura dei capitoli incorporati nel PDF con PDFBox.
- `ui/libri/ui/IconeLibro.kt`: catalogo `IconaAzioneLibro` con risorsa e descrizione per ogni azione.
- `ui/libri/model/StatoLetturaLibro.kt`: modello puro di stato di lettura con test (`StatoLetturaLibroTest`). Non è usato dal lettore attuale, che usa `StatoLettoreLibro`.

## Verificato nel codice

- Test JVM presenti: `ui/libri/model/LayoutLibroTest.kt`, `ui/editor/LibroUiTest.kt`, `ui/libri/model/StatoLetturaLibroTest.kt`, `ui/libri/ui/IconeLibroTest.kt`, `pdf/GeometriaPdfTest.kt`, `pdf/RicercaTestoPdfTest.kt`, `pdf/ScrittorePdfTest.kt`.
- `IconeLibroTest` verifica che due azioni diverse non usino la stessa risorsa e che le descrizioni accessibili siano presenti.
- Pipeline `.github/workflows/android-libri.yml`: parte su push verso `main`, `miglioramento`, `feature/libri-2-0` e `fix/qualita-rendering-pdf-libro`, su pull request verso `main` e `miglioramento`, e su avvio manuale. Esegue `:app:testLiberaDebugUnitTest`, `:app:testCompletaDebugUnitTest`, `:app:assembleLiberaDebug` e `:app:assembleCompletaDebug`, poi pubblica gli artifact `virgola-libri-2-0-libera-debug` e `virgola-libri-2-0-completa-debug` (conservazione 7 giorni).
- Questa documentazione non registra l'esito di una specifica esecuzione CI. L'esito va letto nella pagina GitHub Actions del commit relativo.

## Da verificare e da fare

- Non esiste in questo documento una registrazione di verifica su tablet reale. Resta necessaria per controllare qualità del gesto, resa visiva, precisione dei rettangoli link/QR e prestazioni su PDF grandi, anche con pagine ruotate, PDF scannerizzati, annotazioni già presenti, rotazione schermo e pannello Appunti.
- `StatoLetturaLibro` esiste ed è testato, ma il lettore usa `StatoLettoreLibro`; il test copre un modello non collegato alla UI.
- In modalità libro `SessioneEditor` apre comunque `PdfSfondo` accanto a `MotorePdfLibro`. Il primo serve per la modalità foglio e come ripiego. Non è stato modificato in questa fase.
- Le annotazioni link incorporate nel PDF dipendono dalle API di sistema supportate da Android; URL stampati e QR restano il percorso di compatibilità.
- La cache delle bitmap è rigenerabile: PDF originali, tratti, oggetti e Appunti restano i dati persistenti.
