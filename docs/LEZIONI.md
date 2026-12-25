# Lezioni di Virgola (versione completa)

Una sezione dove l'AI spiega un argomento: il testo si scrive sulla lavagna mentre una voce lo legge.
Quello che chiedi puoi scriverlo a mano (trascritto sul tablet con ML Kit) o con la tastiera.
Le lezioni si salvano e si rileggono dall'elenco. Nella versione libera non c'e' niente di tutto questo
(manca il permesso INTERNET): `Lezioni.DISPONIBILE` vale `false` e la libreria non mostra il pulsante.

## Come e' fatta

| Parte | File (in `src/completa`, salvo indicato) |
|---|---|
| Schermata | `ui/lezione/SchermataLezione.kt`, `ui/lezione/Caratteri.kt`, `ui/lezione/BlocchiRicchi.kt`, `ui/lezione/Formule.kt`, `ui/lezione/MappaZoom.kt` (mappe concettuali, definizioni, esempi, elenchi, quiz, penna) |
| Stato e riproduzione | `lezione/SessioneLezione.kt` |
| Lezione → notebook | `lezione/LezioneInNota.kt`: a fine lezione si chiede in quale notebook metterla; viene disegnata su pagine A4 di una nota nuova. Ogni blocco diventa un'immagine; le annotazioni a penna vanno nella nota e nel PDF insieme a `lezione-layout.json` (serve a «Riascolta la lezione») |
| Server (NAS) | `lezione/ClienteLezioni.kt` → `/api/lesson-stream`, `/api/quiz`, `/api/health`; solo HTTPS, redirect rifiutati |
| Voce | `lezione/Voce.kt` (ripiego Android), `lezione/VoceNeurale.kt` (sherpa-onnx) |
| Scrittura a mano | `lezione/PadScrittura.kt` (EditorView su un Documento solo in memoria), `lezione/ImmagineEsercizio.kt` (foto o ritaglio come data URL) |
| Annotazioni e mappe | `lezione/Annotazione.kt`, `lezione/MappaDisegno.kt` (stesso disegno in lavagna, nota e PDF) |
| Ripasso | `lezione/Ripasso.kt` (carte da definizioni, elenchi e mappe; stato in `files/tratto/lezioni/ripasso.stato`), `ui/lezione/SchermataRipasso.kt` |
| Riascolto dalla nota | `lezione/Riascolto.kt`: legge la lezione dalla nota creata da lei ed evidenzia il passo con `lezione-layout.json` |
| Salvataggio | `lezione/ArchivioLezioni.kt` (JSON in `files/tratto/lezioni`, dentro l'archivio; scrittura atomica) |
| Impostazioni | `ui/impostazioni/SezioneLezioni.kt`, `lezione/PreferenzeLezioni.kt` |
| Nella libera | tre file con stub vuoti: `Lezioni` (anche `Riascolto`), `SchermataLezione`, `SezioneLezioni` |

Toccati in `main`: `Schermata.Lezione` (StatoApp), `App.kt`, il pulsante in `Libreria.kt`, la sezione in `Impostazioni.kt`,
sei icone nuove (`ic_play_arrow`, `ic_pause`, `ic_volume_up`, `ic_volume_off`, `ic_send`, `ic_keyboard`, ognuna anche `_filled`).

## Funzioni aggiunte

- **Lezione a flusso**: il server manda un passo alla volta (`POST /api/lesson-stream`, righe JSON); la prima frase parte appena e' pronto
  il primo passo. `POST /api/lesson` resta per compatibilita'.
- **Non ho capito**: rispiega l'ultimo passo in modo piu' semplice e lo accoda alla lavagna (`append` nella richiesta); è attivo solo a lezione ferma.
- **Mettimi alla prova**: quiz di 5 domande a risposta multipla sulla lezione (`POST /api/quiz`), con spiegazione e punteggio.
- **Esercizio da una foto** (fotocamera o galleria) **o da una selezione col lazo** nell'editor: azione «Spiega» nella barra
  della selezione; il ritaglio della pagina va come immagine a `/api/lesson-stream`. Passa per `StatoApp.richiestaLezione`.
- **Nota con i disegni della lavagna**: in `LezioneInNota` titoli, definizioni, esempi, righe, elenchi e mappe diventano
  immagini sulla pagina, con gli stessi caratteri a mano; sopra si scrive e disegna con la penna come in ogni nota.
- **PDF**: `LezioneInNota.esportaPdf` disegna gli stessi blocchi della lavagna su pagine A4, comprese le annotazioni a penna.
- **Mappa a raggiera** (`MappaDisegno`) con zoom e spostamento a due dita (`MappaZoom`); lo stesso disegno va in nota e PDF.
- **Ripasso**: `Ripasso` ricava carte da definizioni, elenchi e mappe salvati; le risposte si salvano in `ripasso.stato`.
- **Riascolto dalla nota**: `Riascolto` legge la lezione senza aprire Lezioni e `LezioneInNota` salva `lezione-layout.json` per evidenziare il passo.
- **Backup**: le lezioni e `ripasso.stato` stanno in `files/tratto/lezioni`, dentro l'albero dell'archivio. Entrano nel file `.tratto` e nel backup in
  cartella; nell'unione tornano quelle che sul dispositivo mancano. **Il backup su Google Drive non le include ancora** (lavora per note).

## Per farla partire

1. **sherpa-onnx**: scarica l'AAR dalle release di `k2-fsa/sherpa-onnx` e salvalo come `app/libs/sherpa-onnx.aar`.
   Se la release non lo contiene, si costruisce con `android/SherpaOnnxAar` (vedi la documentazione del progetto).
   I nomi delle classi usati sono in `VoceNeurale.kt`: se la versione che scarichi li ha cambiati, si corregge solo li'.
2. **Caratteri**: `Caveat.ttf` e `PatrickHand-Regular.ttf` in `app/src/completa/assets/fonts/`.
3. **Server**: l'app per le lezioni sul NAS (Docker). In Impostazioni › Lezioni scrivi l'indirizzo https del tuo server
   (porta 8430), per esempio `https://nas.esempio:8430`, e premi «Prova la connessione». L'app accetta solo https e
   rifiuta gli indirizzi in chiaro: domande, foto e lezioni non devono viaggiare senza cifratura.
4. **Voce**: in Impostazioni › Lezioni, «Scarica la voce» (circa 64 MB, una volta sola). Finche' manca si usa la voce di Android.
5. Il microfono non serve: la domanda si scrive a mano o con la tastiera.

## Privacy

La funzione e' separata dal resto: senza un indirizzo del server non fa nessuna richiesta. Il testo della domanda esce dal
tablet verso il tuo server, che lo inoltra a Gemini. Le note non vengono mai inviate.

## Licenze da controllare prima di distribuire

- sherpa-onnx: Apache-2.0.
- Voce Piper «Paola»: il progetto Piper dichiara MIT; la licenza del singolo set di dati della voce va verificata.
- I dati di eSpeak NG che accompagnano il modello sono GPLv3. Non stanno nell'APK: li scarica l'utente, a parte.
  Se l'app si distribuisce in pubblico, conviene verificarlo con calma.
- Caveat e Patrick Hand: SIL OFL 1.1 (vedi `OFL-Caveat-PatrickHand.txt`).

## Rivedere la lezione dalla nota
Quando si mette una lezione in un notebook, la lezione ricorda l'id della nota (`Lezione.note`, nel suo JSON). Aprendo quella nota, il menu
«Altro» mostra **Rivedi la lezione**: apre la scheda Lezioni con la lezione gia' scritta (▶ la rilegge con la voce). La ricerca va per id
(`Lezioni.trovaPerNota`), quindi funziona anche dopo un ripristino da backup; se la lezione e' stata eliminata la voce non compare.
