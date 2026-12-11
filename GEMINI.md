# GEMINI.md — Guida alla revisione di Virgola

## Scopo

Stai lavorando al progetto Android **Virgola**, un'app per prendere appunti, scrivere a mano, organizzare notebook, leggere e annotare libri/PDF e, nella distribuzione completa, seguire lezioni e fare ripasso.

Questa guida serve a svolgere una **revisione critica e completa dell'esperienza**, non a rifare l'app da zero. Cerca problemi reali, incoerenze, occasioni di miglioramento e funzionalità utili che potrebbero mancare. Non limitarti a confermare le decisioni già prese: aggiungi osservazioni indipendenti e motivate.

## Repository e branch

- Repository: `andreacannone2012-sketch/virgolaAPP`
- Branch di lavoro: `migration/nuovo-application-id`
- Stack: Kotlin, Jetpack Compose, Material 3.
- Package/namespace: `it.frumorn.tratto`
- Application ID: `it.virgola.app`
- Due distribuzioni: `completa` e `libera`, entrambe da preservare.

Lavora sempre sul branch indicato. Non cambiare branch, non fare merge di pull request e non intervenire su altri branch. Non modificare la configurazione di firma, gli identificativi dell'app o le impostazioni di pubblicazione.

## Prima fase obbligatoria: audit, non modifiche

Prima di scrivere o modificare codice:

1. Esamina la struttura del progetto e leggi i file interessati, senza basarti soltanto sui nomi.
2. Avvia l'app, quando l'ambiente lo consente, e naviga realmente nelle schermate. Il solo esame del codice non basta per valutare spaziature, allineamenti, gerarchie e comportamento visivo.
3. Controlla tablet in orientamento verticale e orizzontale. Se disponibile, verifica anche più dimensioni e densità.
4. Esplora i flussi principali e quelli secondari: menu, dialoghi, moduli, selezioni multiple, conferme, errori, caricamenti, stati vuoti e operazioni completate.
5. Verifica sia la distribuzione completa sia quella libera, distinguendo correttamente le funzioni che non sono presenti in entrambe.
6. Raccogli le osservazioni in un rapporto prima di proporre modifiche.

Per ogni problema indica:
- schermata e percorso per riprodurlo;
- comportamento osservato e comportamento atteso;
- perché è un problema per l'utente;
- gravità (bloccante, alta, media o bassa);
- soluzione proposta;
- eventuali rischi tecnici e dipendenze da altri componenti.

Distingui sempre i difetti effettivamente verificati dalle ipotesi o dai miglioramenti soggettivi. Non inventare schermate, funzioni o problemi che non hai potuto verificare.

## Obiettivi della revisione

La revisione riguarda **l'intera interfaccia**, non soltanto la Libreria.

- Uniformare allineamenti, margini, spaziature, titoli, pulsanti, icone e gerarchie visive.
- Eliminare le centrature non necessarie: preferire contenuti ordinati e allineati; mantenere la centratura quando è giustificata, per esempio per alcuni stati vuoti o indicatori di caricamento.
- Rendere coerenti dialoghi, conferme, moduli, menu e pannelli.
- Tutti i controlli devono essere funzionali: niente pulsanti decorativi, azioni finte o controlli che sembrano attivi ma non lo sono.
- Curare caricamento, errore, riprova, completamento, disabilitazione, validazione e feedback delle operazioni.
- Preservare e uniformare le transizioni esistenti.
- Garantire una buona esperienza su tablet sia verticale sia orizzontale.
- Non introdurre emoji nell'interfaccia. Usare le icone vettoriali/drawable già presenti o icone coerenti con il sistema attuale.
- Cercare anche opportunità di miglioramento funzionale: scorciatoie, azioni contestuali, accessibilità, usabilità con penna e tastiera, navigazione e recupero dagli errori. Ogni nuova funzione deve risolvere un'esigenza concreta, non aggiungere complessità fine a sé stessa.

## Identità visiva da conservare

Virgola ha già una propria identità. Non sostituirla con un tema generico e non inventare una nuova palette.

- Colore di marca: giallo Virgola `#FFCA26`.
- Colore inchiostro: `#26231B`.
- Tipografia: Manrope, con i file già presenti in `app/src/main/res/font/`.
- Sistema: Material 3 con tema chiaro e scuro.
- Forme arrotondate già definite.
- Animazioni centralizzate in `ui/theme/Motion.kt`.

File del tema:
- `app/src/main/java/it/frumorn/tratto/ui/theme/Color.kt`
- `app/src/main/java/it/frumorn/tratto/ui/theme/Type.kt`
- `app/src/main/java/it/frumorn/tratto/ui/theme/Shape.kt`
- `app/src/main/java/it/frumorn/tratto/ui/theme/Motion.kt`
- `app/src/main/java/it/frumorn/tratto/ui/theme/Theme.kt`

Prima di proporre nuovi stili o componenti verifica se esiste già una soluzione riutilizzabile. Preferisci estendere il sistema esistente a moltiplicare varianti quasi identiche.

## Inventario iniziale delle aree da verificare

L'elenco è un punto di partenza: verifica il codice e scopri anche eventuali schermate, finestre o flussi non elencati.

### Libreria e navigazione
- `ui/App.kt`
- `ui/libreria/Libreria.kt`
- `ui/Componenti.kt`
- `ui/StatoApp.kt`

Controlla note, ricerca, filtri, preferite, libri, cestino, notebook, copertine, selezione multipla, ordinamento, importazione PDF, menu e creazione di nuovi contenuti. Valuta anche l'intestazione e la navigazione fra sezioni.

### Editor e scrittura
- `ui/editor/SchermataEditor.kt`
- `ui/editor/SessioneEditor.kt`
- `ui/editor/OggettiUi.kt`
- `ui/editor/OggettiSessione.kt`
- `editor/EditorView.kt`
- `editor/Strumenti.kt`

Controlla barra superiore, strumenti, penne, gomma, tavolozza, selezione, pannelli, trascrizione, azioni sulle pagine, menu, condivisione ed esportazione. La scrittura a mano deve restare immediata e avere spazio sufficiente.

### Libri e PDF
- `ui/editor/LibroUi.kt`
- `ui/editor/LettoreLibro.kt`
- `ui/editor/PannelloPagine.kt`
- `ui/editor/SfogliaLibro.kt`
- `ui/editor/SuperficiLibro.kt`
- `ui/libri/model/`
- `ui/libri/reader/`
- `ui/libri/ui/`

Controlla controlli, navigazione, pannello pagine, indice, segnalibri, ricerca, modalità a pagina singola/doppia, appunti affiancati e feedback di caricamento. La parte visiva può essere valutata, ma le modifiche al motore sono soggette alle protezioni sotto.

### Impostazioni, backup e cloud
- `ui/impostazioni/Impostazioni.kt`
- `ui/impostazioni/SezioneBackup.kt`
- `ui/impostazioni/SezioneNotaRapida.kt`
- `completa/.../ui/impostazioni/SezioneLezioni.kt`
- `completa/.../ui/impostazioni/SezioneCloud.kt`

Esamina tutte le sezioni, i selettori, gli interruttori, i campi, i permessi, le operazioni di backup e ripristino. Le conferme di ripristino e sostituzione dei dati devono essere inequivocabili.

### Lezioni e ripasso
Presenti nella distribuzione completa:
- `completa/.../ui/lezione/SchermataLezione.kt`
- `completa/.../ui/lezione/SchermataRipasso.kt)
- `completa/.../ui/lezione/BlocchiRicchi.kt`
- `completa/.../ui/lezione/MappaZoom.kt)

Verifica domanda, risposta, lavagna, annotazioni, voce, lezioni salvate, notebook, quiz, ripasso e relativi stati. Controlla il comportamento della versione libera senza presupporre che offra le stesse funzioni.

### Nota rapida e accessi
- `notarapida/Foglietto.kt`
- `notarapida/NotaRapidaActivity.kt`
- `ingressi/TileNotaRapida.kt`
- `ingressi/TileNuovaNota.kt`

Verifica coerenza con il resto dell'app, utilizzo con penna, comandi e ritorno all'app principale.

## Protezione assoluta di PDF, libri e prestazioni

L'utente ha già verificato che libri e PDF hanno **nitidezza ottima e poco lag**. Questo risultato non deve peggiorare.

Non modificare per motivi estetici, e non riscrivere senza una necessità dimostrata:
- `ui/libri/reader/MotorePdfLibro.kt`
- `ui/libri/reader/LivelloPdfLibro.kt`
- `ui/libri/reader/SuperficiePaginaLibro.kt`
- `pdf/GeometriaPdf.kt`
- `pdf/PdfSfondo.kt`
- `pdf/ScrittorePdf.kt`
- `editor/EditorView.kt`
- gestione delle viste `AndroidView`, bitmap, cache, rendering, gesture e zoom.

Non introdurre effetti, ombre, animazioni o ricalcoli costosi sulle superfici PDF. Non alterare risoluzione, antialiasing, cache, caricamento delle anteprime, livelli di zoom o gestione delle pagine per ottenere un cambiamento grafico.

Se individui un problema nel lettore:
1. descrivilo e riproducilo;
2. separa il problema dei controlli/interfaccia da quello del rendering;
3. proponi prima una soluzione che tocchi soltanto i controlli o il contenitore Compose;
4. chiedi esplicita autorizzazione prima di modificare il motore o la pipeline PDF.

Ogni modifica che possa influenzare il lettore richiede una verifica prima/dopo di nitidezza, anteprime, zoom, fluidità, memoria e tempi di caricamento.

## Architettura e prudenza tecnica

- Mantieni Kotlin e Jetpack Compose.
- Mantieni Material 3 e i due flavor `completa` e `libera`.
- Non spostare funzionalità tra flavor senza una ragione e senza verificare le dipendenze.
- Non duplicare logica o componenti tra le due distribuzioni: quando appropriato, usa il codice condiviso.
- Non riscrivere componenti funzionanti soltanto per uniformare lo stile.
- Non modificare archiviazione, migrazione, serializzazione, backup o identificativi durante questa fase grafica, salvo bug direttamente collegati e autorizzati.
- Non introdurre dipendenze esterne senza motivazione, valutazione di dimensione/manutenzione e compatibilità con entrambi i flavor.
- Rispetta accessibilità, dimensioni minime dei target touch, descrizioni delle icone, ordine del focus e supporto a tastiera/stylus.
- Evita di cambiare contemporaneamente molte schermate: interventi piccoli e verificabili sono preferibili.

## Procedura dopo l'audit

Presenta prima un rapporto ordinato in queste sezioni:

1. Problemi verificati nell'app in esecuzione.
2. Problemi individuati soltanto dal codice, da verificare sul dispositivo.
3. Incoerenze visive trasversali.
4. Problemi funzionali e flussi incompleti.
5. Miglioramenti aggiuntivi suggeriti, con beneficio per l'utente.
6. Rischi e componenti da proteggere.
7. Piano di intervento suddiviso in piccoli gruppi, con priorità.

Per le proposte aggiuntive, indica sempre beneficio, costo/complessità, rischio di regressione e se sono adatte a tablet. Separa le correzioni necessarie dalle nuove idee: non trasformare ogni suggerimento in una nuova funzione da implementare.

**Non iniziare un refactoring massivo e non apportare modifiche al codice durante la prima ricognizione.** Attendi una richiesta esplicita per implementare le proposte. Quando autorizzato, modifica un gruppo alla volta, mostra i file interessati, esegui le verifiche e riferisci chiaramente eventuali limiti.

## Verifiche di compilazione

La pipeline del repository controlla entrambi i flavor. Dopo gli interventi esegui, quando l'ambiente Android/Gradle è disponibile:

```bash
./gradlew :app:testLiberaDebugUnitTest :app:testCompletaDebugUnitTest
./gradlew :app:assembleLiberaDebug :app:assembleCompletaDebug
```

Per una verifica completa, usa anche il workflow GitHub Actions già configurato. Non dichiarare una compilazione riuscita se non è stata realmente eseguita.

## Vincoli di collaborazione

- L'utente decide quali proposte approvare.
- Non fare merge di PR senza autorizzazione esplicita.
- Non eliminare, sostituire o migrare dati dell'utente.
- Non rimuovere funzionalità esistenti solo perché complicano il layout.
- Non nascondere regressioni o dubbi: documentali.
- Non presentare un mockup come funzionalità implementata.
- Quando un requisito non è verificabile, chiedi o segnala cosa manca invece di supporre.

**Priorità generale:** un Virgola più coerente, ordinato e completo, senza perdere le funzionalità, la qualità di scrittura e le prestazioni che già funzionano.
