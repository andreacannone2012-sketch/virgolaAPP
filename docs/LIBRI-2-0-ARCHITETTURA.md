# Virgola Libri 2.0 — architettura e stato

Questo documento descrive i componenti presenti nel repository. Le voci ancora aperte sono in "Stato e verifiche aperte".

## Decisioni di prodotto (verificate nel codice)

- Layout automatico in base alla larghezza realmente disponibile; scelta manuale singola/doppia per ogni PDF (`LibroUi.kt`, `LayoutLibro.risolvi`).
- Copertina sempre singola. Le pagine successive si accoppiano: PDF 2–3, 4–5, 6–7 (indici zero-based 1–2, 3–4, 5–6).
- Appunti in un pannello laterale ridimensionabile, apribile e chiudibile; non sovrapposti alla pagina (`LibroUi.kt`, `SessioneEditor.apriChiudiPannelloAppunti`).
- PDF originale e annotazioni su livelli separati; la stessa trasformazione pagina-schermo governa disegno e input (`LivelloPdfLibro` + `FoglioView`).
- Anteprime composte da PDF originale + oggetti + inchiostro (`Anteprima.crea`, `Anteprima.disegna`).
- Importare un PDF non crea automaticamente Appunti (`StatoApp.importaPdf`, `SessioneEditor.preparaAppunti`).
- Stato persistente: pagina, zoom relativo, centro della vista, apertura e larghezza del pannello (`Preferenze`, `StatoLettoreLibro`).
- Iconografia semantica e risorse distinte per azioni differenti; niente emoji (`IconeLibro.kt`).

## Componenti presenti nel codice

I nomi descrittivi usati in versioni precedenti di questo documento (`BookCoordinator`, `LayoutEngine`, `PdfEngine`, `AnnotationLayer`, `NotesPanel`, `PreviewEngine`, `LinkResolver`) non esistono come classi nel codice. I componenti reali sono i seguenti.

### Coordinamento e stato

- `SessioneEditor` (`ui/editor/SessioneEditor.kt`): sessione della nota aperta. Possiede `Documento`, strumenti, salvataggio, Appunti del libro, esportazione e ciclo di vita delle viste. Gestisce l'apertura e l'uscita dalla modalità libro (`entraInLibro`, `esciDaLibro`, `alternaLibro`).
- `LettoreLibro` (`ui/editor/LettoreLibro.kt`): confine del lettore. Coordina `StatoLettoreLibro` e `SuperficiLibro`; espone pagina, segnalibri, etichette, scarto numeri, salti, viste e motore.
- `StatoLettoreLibro` (`ui/editor/StatoLettoreLibro.kt`): stato di navigazione persistente tramite `Preferenze` (pagina, singola/doppia, segnalibri, etichette, scarto, salto precedente).
- `StatoLetturaLibro` (`ui/libri/model/StatoLetturaLibro.kt`): modello puro con normalizzazione dello stato. Ha un test (`StatoLetturaLibroTest`), ma non è usato dal lettore attuale.
- `LayoutLibro` (`ui/libri/model/LayoutLibro.kt`): policy pura per larghezza del pannello Appunti, scelta singola/doppia e sequenza degli spread.
- La modalità automatica usa la larghezza residua dopo la disposizione del pannello Appunti (`LibroUi.kt`).
- La prima superficie resta nella stessa posizione dell'albero Compose; la seconda è mantenuta montata e resa a larghezza zero fuori dagli spread (`LibroUi.kt`, `PannelloLibro`).
- `LibroUi` (`ui/editor/LibroUi.kt`) contiene anche la barra del lettore, il pannello Appunti, lo zoom unico per la doppia pagina e lo scorrimento per girare pagina.
- `SfogliaLibro` (`ui/editor/SfogliaLibro.kt`) mostra pagine, indice, segnalibri e segni. `PannelloPagine` (`ui/editor/PannelloPagine.kt`) è il pannello delle pagine in modalità foglio.

### Motore PDF e superfici

- `MotorePdfLibro` (`ui/libri/reader/MotorePdfLibro.kt`): motore del lettore. Una coda seriale possiede il `PdfRenderer`; apertura e rendering avvengono fuori dal thread UI; richieste uguali vengono unite; cache LRU con budget; callback sul main thread; chiusura deterministica. `renderizzaDiretta` è usata da anteprime, miniature e scansione QR quando non c'è una sessione di lettura aperta.
- `SuperficiLibro` (`ui/editor/SuperficiLibro.kt`): crea `MotorePdfLibro`, la vista destra e le viste Appunti; collega le viste attive in doppia pagina. Se il motore non si apre, nella vista destra viene impostato il `PdfSfondo` di ripiego fornito da `SessioneEditor`.
- `LivelloPdfLibro` (`ui/libri/reader/LivelloPdfLibro.kt`): disegna il PDF dietro la superficie interattiva. Usa la matrice pagina-schermo di `FoglioView`, tiene una cache locale di bitmap e richiede le pagine a `MotorePdfLibro`.
- `SuperficiePaginaLibro` (`ui/libri/reader/SuperficiePaginaLibro.kt`): ospita la `EditorView` stabile e aggiunge o toglie `LivelloPdfLibro`. In modalità libro imposta `soloAnnotazioni = true` e `disegnaPdf = false`.
- `PdfSfondo` (`pdf/PdfSfondo.kt`): renderer usato da `SessioneEditor` per il PDF in modalità foglio e come ripiego del lettore. Ha un esecutore dedicato, una cache statica condivisa di bitmap e `dimensioni(file)` per creare le pagine della nota.
- In una sessione libro `SessioneEditor.apri` apre `PdfSfondo` e `SuperficiLibro` apre `MotorePdfLibro`: i due oggetti coesistono.

### Livello annotazioni

- La `EditorView` esistente non viene sostituita durante il cambio singola/doppia: conserva documento, cronologia e input.
- `FoglioView.soloAnnotazioni` rende trasparente il livello e non ridisegna il PDF sottostante.
- Tratti, immagini e caselle di testo usano ancora il formato dati esistente: nessuna migrazione distruttiva.
- Le viste vengono rilasciate alla chiusura definitiva della sessione (`SessioneEditor.chiudi`, `SuperficiLibro.chiudi`), non a un detach temporaneo di Compose.

### Pannello Appunti

- Il pannello Appunti è una colonna laterale separata (`LibroUi.kt`).
- Si apre soltanto su comando dell'utente; `Archivio.appuntiDelLibro` recupera il documento esistente o lo crea su richiesta (`SessioneEditor.apriChiudiPannelloAppunti`).
- Larghezza e stato aperto/chiuso sono salvati nelle preferenze per libro (`Preferenze.pannelloAppuntiLibro`, `larghezzaAppuntiLibro`).
- Lo zoom è unico per libro e il centro della pagina è salvato come valore normalizzato rispetto al fit (`Preferenze.vistaLibro`, `salvaVistaLibro`).

### Anteprime e copertine

- `Anteprima.crea` compone PDF, oggetti e tratti e salva `anteprima.webp` in modo atomico, con validazione (`Anteprima.valida`).
- Per la pagina PDF, `Anteprima.crea` usa prima `MotorePdfLibro.renderizzaDiretta`. Se non basta, usa `PdfSfondo.immagineAttesa`. Se l'anteprima completa non riesce, `CopertinaPdf.crea` produce una copertina semplice dalla prima pagina.
- Le miniature delle pagine sono generate da `SessioneEditor.miniatura`: rasterizzazione diretta del PDF, composizione con oggetti e tratti, salvataggio WebP atomico per larghezza.
- Copertina e miniature conservano validazione della decodifica e deduplicazione (`StatoApp.richiediAnteprima`, `SessioneEditor.miniatura`).

### Collegamenti, ricerca e indice

- `RilevatoreCollegamentiPdf` (`pdf/RilevatoreCollegamentiPdf.kt`):
  - i collegamenti incorporati nel PDF sono risolti da `PdfSfondo.collegamento` sulle API di sistema disponibili;
  - estrae gli URL dal testo con PDFBox e mantiene le coordinate dei caratteri;
  - se il tocco non coincide con un URL, rasterizza la pagina toccata e cerca i QR presenti con ZXing; la scansione avviene solo quando serve;
  - riconosce URL HTTP/HTTPS; per un QR con testo non web presenta il contenuto da copiare;
  - lavora offline e non invia pagine o contenuto a servizi esterni.
- `RicercaTestoPdf` cerca nel testo estraibile della pagina corrente del PDF.
- `IndicePdf` legge i capitoli incorporati nel PDF con PDFBox.

### Icone e accessibilità

`IconeLibro` (`ui/libri/ui/IconeLibro.kt`) definisce `IconaAzioneLibro`: per ogni azione una risorsa drawable e una descrizione. `IconeLibroTest` impedisce il riuso della stessa risorsa fra due azioni differenti e verifica le descrizioni accessibili.

## Persistenza e compatibilità

File originali, annotazioni e Appunti restano nel formato archivio già esistente (`files/tratto/note/<id>/...`, vedi `Archivio.kt`). Motore PDF, bitmap e anteprime sono risorse/cache rigenerabili. Non sono previste conversioni in massa dei dati durante l'attivazione del lettore.

## Stato e verifiche aperte

### Verificato nel codice e nei test JVM presenti

- Test JVM presenti: `LayoutLibroTest`, `LibroUiTest`, `StatoLetturaLibroTest`, `IconeLibroTest`, `GeometriaPdfTest`, `RicercaTestoPdfTest`, `ScrittorePdfTest`.
- Test del layout e degli spread: `LayoutLibroTest`, `LibroUiTest`.
- Test dello stato di lettura normalizzato: `StatoLetturaLibroTest` (modello `StatoLetturaLibro`, non usato dal lettore attuale).
- Test dell'unicità delle icone e delle descrizioni: `IconeLibroTest`.
- Pipeline `.github/workflows/android-libri.yml`: parte su push verso `main`, `miglioramento`, `feature/libri-2-0` e `fix/qualita-rendering-pdf-libro`, su pull request verso `main` e `miglioramento`, e su avvio manuale. Esegue i test JVM delle due varianti (`testLiberaDebugUnitTest`, `testCompletaDebugUnitTest`) e compila `assembleLiberaDebug` e `assembleCompletaDebug`; pubblica gli artifact `virgola-libri-2-0-libera-debug` e `virgola-libri-2-0-completa-debug` per 7 giorni.

### Da verificare su dispositivo (non ancora registrato come eseguito)

- Prova su tablet reale con PDF verticali/orizzontali, pagine ruotate, PDF scannerizzati, annotazioni già presenti, rotazione schermo, pannello Appunti e collegamenti testuali/QR.
- Qualità del gesto di zoom e scorrimento, resa visiva, prestazioni su PDF grandi.
- L'esito dell'ultima esecuzione CI va letto nella pagina GitHub Actions del commit relativo; questo documento non lo registra.

### Da fare

- `StatoLetturaLibro` non è collegato al lettore: lo stato attuale è in `StatoLettoreLibro`. Il test esistente copre il modello puro.
- In modalità libro restano aperti sia `PdfSfondo` sia `MotorePdfLibro`; non è stato modificato in questa fase.
- Le annotazioni link incorporate nel PDF dipendono dalle API di sistema supportate da Android; URL stampati e QR restano il percorso di compatibilità.
- La prova su tablet reale resta un requisito aperto prima di considerare stabile il lettore.
