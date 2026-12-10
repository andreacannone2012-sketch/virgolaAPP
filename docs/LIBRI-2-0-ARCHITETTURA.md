# Virgola Libri 2.0 — architettura e migrazione

## Decisioni di prodotto

- Layout automatico in base alla larghezza realmente disponibile; scelta manuale singola/doppia disponibile per singolo libro.
- Copertina sempre singola. Le pagine successive si accoppiano: 2–3, 4–5, 6–7 (indici PDF da 0: 1–2, 3–4, 5–6).
- Appunti in un pannello laterale ridimensionabile, apribile e chiudibile; non sovrapposti alla pagina del libro.
- Annotazioni come livello indipendente sopra il rendering PDF.
- Anteprima annotata: PDF originale + oggetti + inchiostro.
- Importare un PDF non crea automaticamente Appunti.
- Stato di lettura persistente: pagina, zoom, centro della vista, apertura e larghezza del pannello.
- Iconografia semantica: ogni azione distinta nella UI Libri ha una risorsa drawable dedicata; nessun riutilizzo dello stesso drawable per azioni diverse. Niente emoji. Le azioni non immediatamente riconoscibili hanno anche un'etichetta.

## Riscontro sul codice esistente

L'implementazione attuale non è ancora un lettore indipendente:
- `LibroUi` presenta le pagine tramite `PannelloLibro` e `Pannello`, entrambi basati su `EditorView`.
- `LettoreLibro` delega la creazione delle superfici a `SuperficiLibro`, che crea ulteriori `EditorView` e collega le viste per sincronizzare zoom e scorrimento.
- `FoglioView` disegna il PDF come sfondo della stessa superficie che disegna carta, oggetti e tratti.
- Gli Appunti vengono rappresentati come superfici sovrapposte alle pagine del libro, non come un pannello laterale indipendente.
- `PdfSfondo` possiede un renderer e una coda per istanza; `Anteprima` ha anche un rendering diretto separato. Le due pipeline non condividono ancora un contratto di rendering/versionamento unico.

Questo spiega perché un semplice riordino di classi non basta: il confine tra lettore, editor e Appunti va cambiato a livello di superfici e stato.

## Architettura obiettivo

### 1. BookCoordinator
Possiede lo stato del libro aperto e coordina i motori. Non disegna pagine e non contiene logica di persistenza specifica.

### 2. PdfEngine
Un solo proprietario del documento PDF per sessione, con accesso serializzato a `PdfRenderer`, rendering asincrono, cache LRU con budget esplicito, prefetch limitato alle pagine vicine e rilascio deterministico delle risorse.

Contratto: richiesta di pagina identificata da libro, pagina, larghezza/scala e versione del PDF; risultato immutabile con dimensioni reali e bitmap. Il chiamante non ricicla bitmap possedute dalla cache.

### 3. AnnotationEngine
Disegna e modifica tratti e oggetti sopra la pagina PDF. Le coordinate sono coordinate logiche della pagina, mai coordinate del display. La trasformazione pagina-schermo è condivisa tra rendering e input. Il formato di persistenza attuale di tratti e oggetti viene riutilizzato inizialmente tramite adapter; nessuna conversione distruttiva durante la prima fase.

### 4. NotesPanel
Pannello Compose separato, ridimensionabile. Il suo stato non modifica la pagina PDF o le coordinate delle annotazioni. Gli Appunti sono un documento esistente collegato esplicitamente al libro; creazione soltanto su comando dell'utente.

### 5. LayoutEngine
Calcola la modalità a partire dalla larghezza effettiva assegnata al lettore dopo aver disposto il pannello Appunti. Non deve dedurre la modalità esclusivamente dall'orientamento. La copertina resta singola; le pagine seguenti formano coppie.

### 6. PreviewEngine
Usa lo stesso PdfEngine/contratto di rendering e lo stesso compositore delle annotazioni. Genera copertina e miniature in background. Cache identificata almeno da versione del PDF, versione degli oggetti/tratti, pagina, dimensione e versione del compositore. Scrittura atomica, validazione tramite decodifica, retry e deduplicazione delle richieste. Una preview incompleta non sostituisce mai una preview valida.

### 7. Storage
I file PDF originali, le annotazioni, gli Appunti, i collegamenti e lo stato lettura sono dati persistenti. Le bitmap di anteprima e le bitmap renderizzate sono cache rigenerabili. Nessuna migrazione elimina o riscrive i file originali.

## Strategia di migrazione

1. Inventario e test di caratterizzazione del formato esistente.
2. Introdurre modelli puri e testati per layout, spread e navigazione.
3. Introdurre PdfEngine indipendente senza collegarlo ancora alla UI esistente.
4. Introdurre AnnotationLayer con trasformazione comune e adapter verso Documento/Archivio.
5. Costruire la nuova schermata e il pannello Appunti separato.
6. Portare il PreviewEngine sul compositore comune.
7. Integrare strumenti, collegamenti e segnalibri.
8. Eseguire migrazione in sola lettura/verifica, test di regressione e prove su tablet.
9. Attivare il nuovo lettore dietro un punto di ingresso controllato; mantenere il vecchio percorso finché tutti i test non passano.

## Criteri di accettazione

- PDF verticali, orizzontali, scannerizzati, ruotati e con dimensioni pagina miste.
- Copertina singola e coppie corrette anche con numero dispari di pagine.
- Layout automatico che reagisce all'effettiva larghezza residua quando il pannello si apre/chiude o viene ridimensionato.
- Pagina, zoom e centro visivo conservati durante rotazione e cambio layout.
- Annotazioni allineate durante zoom, pan, ridimensionamento e cambio singola/doppia.
- Pannello Appunti indipendente; nessuna creazione automatica all'importazione.
- Anteprima completa e annotata, rigenerata dopo modifiche, mai bianca o obsoleta.
- Migrazione dei libri esistenti senza perdita di dati.
- Build dei flavor completa e libera, test JVM e prova su dispositivo reale.

## Regola di rilascio

Non eliminare il vecchio lettore, non convertire in massa i dati e non cambiare il formato persistente finché il nuovo percorso non ha superato i test e la verifica su tablet. La branch di lavoro resta separata da `main`.
