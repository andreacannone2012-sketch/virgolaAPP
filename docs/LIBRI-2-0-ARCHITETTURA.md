# Virgola Libri 2.0 — architettura e stato

## Decisioni di prodotto

- Layout automatico in base alla larghezza realmente disponibile; scelta manuale singola/doppia per ogni PDF.
- Copertina sempre singola. Le pagine successive si accoppiano: PDF 2–3, 4–5, 6–7 (indici zero-based 1–2, 3–4, 5–6).
- Appunti in un pannello laterale ridimensionabile, apribile e chiudibile; non sovrapposti alla pagina.
- PDF originale e annotazioni su livelli separati; la stessa trasformazione pagina-schermo governa disegno e input.
- Anteprime composte da PDF originale + oggetti + inchiostro.
- Importare un PDF non crea automaticamente Appunti.
- Stato persistente: pagina, zoom relativo, centro della vista, apertura e larghezza del pannello.
- Iconografia semantica e risorse distinte per azioni differenti; niente emoji.

## Componenti effettivamente presenti

### BookCoordinator / LayoutEngine

- LettoreLibro coordina stato, superfici e renderer.
- LayoutLibro contiene la policy pura per pagina singola/doppia e la sequenza degli spread.
- La modalità automatica usa la larghezza residua dopo la disposizione del pannello Appunti.
- La prima superficie resta nella stessa posizione dell'albero Compose; la seconda è mantenuta montata e resa a larghezza zero fuori dagli spread.

### PdfEngine

MotorePdfLibro possiede il PdfRenderer della sessione: accesso serializzato, cache LRU, deduplicazione delle richieste, callback sul main thread e chiusura deterministica. La stessa funzione di rasterizzazione viene usata dalle anteprime che non hanno una sessione di lettura aperta.

SuperficiePaginaLibro ospita la vista di annotazione e il livello PDF. Se il nuovo motore non si apre, la schermata ripristina il renderer di compatibilità invece di restare bianca.

### AnnotationLayer

- La EditorView esistente non viene sostituita durante il cambio singola/doppia: conserva documento, cronologia e input.
- FoglioView.soloAnnotazioni rende trasparente il livello e non ridisegna il PDF sottostante.
- Tratti, immagini e caselle di testo usano ancora il formato dati esistente: nessuna migrazione distruttiva.
- Le viste vengono rilasciate solo alla chiusura definitiva della sessione, non a un detach temporaneo di Compose.

### NotesPanel

- Il pannello Appunti è una colonna laterale separata.
- Si apre soltanto su comando dell'utente; recupera il documento esistente o lo crea esplicitamente.
- Larghezza e stato aperto/chiuso sono salvati nelle preferenze per libro.
- Lo zoom e il centro della pagina sono salvati come valori normalizzati rispetto al fit della finestra.

### PreviewEngine

Anteprima delega il rendering PDF a MotorePdfLibro.renderizzaDiretta e compone lo sfondo con oggetti e tratti. Copertina e miniature conservano la cache WebP, la validazione della decodifica, la scrittura atomica, il retry e la deduplicazione.

### LinkResolver

RilevatoreCollegamentiPdf:
- estrae gli URL dal testo con PDFBox e mantiene le coordinate dei caratteri;
- se il tocco non coincide con un URL, rasterizza la pagina toccata e cerca tutti i QR presenti con ZXing; la scansione viene rinviata finché non è necessaria;
- riconosce URL HTTP/HTTPS; per un QR con testo non web presenta il contenuto da copiare;
- lavora offline e non invia pagine o contenuto a servizi esterni.

### Icone e accessibilità

IconeLibro definisce le azioni del lettore e il relativo drawable. IconeLibroTest impedisce il riuso della stessa risorsa fra due azioni differenti e verifica le descrizioni accessibili.

## Persistenza e compatibilità

File originali, annotazioni e Appunti restano nel formato archivio già esistente. Motore PDF, bitmap e anteprime sono risorse/cache rigenerabili. Non sono previste conversioni in massa dei dati durante l'attivazione del lettore.

La schermata mantiene un renderer PDF di compatibilità per i casi in cui il motore dedicato non riesca ad aprire un file.

## Test e criterio di rilascio

- Test JVM del layout e degli spread, stato di lettura normalizzato e icone univoche.
- CI verde al commit `0f3b8283fb232224652b49b03f7bdcd474b469e9` (workflow Android — Virgola, esecuzione 158): test JVM e build debug di entrambe le varianti completati.
- Gli APK debug vengono pubblicati come artefatti temporanei del workflow; non sono release firmate per la distribuzione.
- È necessaria una prova su tablet reale con PDF verticali/orizzontali, pagine ruotate, PDF scannerizzati, annotazioni già presenti, rotazione schermo, pannello Appunti e collegamenti testuali/QR.

Non modificare main e non rimuovere il percorso di compatibilità finché la nuova versione non è stata verificata sul dispositivo di destinazione.
