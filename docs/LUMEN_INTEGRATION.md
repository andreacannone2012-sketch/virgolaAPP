# Integrazione Lumen Learn in Virgola

## Decisione

Virgola resta un'app Android nativa Kotlin + Jetpack Compose. Lumen Learn diventa il motore didattico self-hosted sul NAS: generazione dei corsi, compilazione delle lezioni, protocollo Socratico, audio sincronizzato, domande, interruzioni e modello di apprendimento.

Non incorporiamo il client web di Lumen nell'app e non riscriviamo il motore didattico in Kotlin. Virgola implementa un client nativo del protocollo pubblico di Lumen.

## Provenienza e licenza

- Sorgente: https://github.com/fakechris/lumen-learn
- Licenza del repository: MIT (copyright notice da conservare nelle copie e nelle porzioni sostanziali).
- Il codice sorgente del motore non viene modificato nel repository dell'autore: l'accesso GitHub disponibile è in sola lettura.
- La cartella `examples/courses/course_demo` è una fixture sintetica, non il catalogo reale.
- L'autore indica che corsi, fonti, documentazione decisionale e dati di valutazione risiedono nel repository privato `fakechris/lumen-learn-class`. Non presumiamo di averne accesso e non copiamo contenuti di quel repository.

Prima di distribuire una build che includa codice Lumen, manterremo il file LICENSE MIT originale e attribuzione. La licenza dei pacchetti didattici e dei contenuti generati va verificata separatamente.

## Architettura obiettivo

```
Virgola Android (Kotlin / Compose)
  ├─ archivio lezioni, libri e appunti già esistenti
  ├─ client REST: catalogo, corsi, sessioni, esercizi, fonti
  ├─ client WebSocket: /api/v1/whiteboard/ws
  ├─ parser tipizzato delle azioni Lumen
  ├─ motore di riproduzione: audio clock, sottotitoli, reveal gates
  └─ lavagna Compose: board, graph, figure, quiz e annotazioni
                  │ HTTPS / WSS via LAN o VPN
                  ▼
NAS (Docker)
  └─ Lumen Learn / FastAPI
      ├─ pipeline ingest → plan → build → compile
      ├─ runtime WebSocket e tutor live
      ├─ TTS e audio temporaneo
      ├─ archivio corsi e documenti
      └─ SQLite / evidenze di apprendimento
```

Lavagna AI attuale non viene fusa alla cieca nel nuovo motore. La sua logica didattica viene messa in pausa come implementazione primaria; possiamo recuperare funzioni isolate solo se colmano lacune reali. Nessuna PR esistente viene unita o chiusa automaticamente.

## Protocollo verificato

Fonte di verità: `src/protocol/actions.py`.

### Server → client

- Controllo/sessione: `connection_established`, `session_ready`, `status`, `level_update`, `error`, `response_complete`, `pong`.
- Narrazione: `speak`, `tts_segment`.
- Lavagna: `board`, `graph`, `illustration`, `new_column`, `new_page`.
- Evidenziazioni: `highlight`, `circle`, `spotlight`.
- Interazione: `ask`, `reward_user`.
- Widget: `animation_pending`, `generated_animation`, `animation_failed`.
- Interruzioni: `interject_ready`, `interject_text`, `interject_audio`, `interject_done`.
- Fine passaggio: `done`.

Le azioni che richiedono conferma devono ricevere `action_step_complete`. In particolare, la riproduzione audio e il rendering delle schede non vanno considerati completati solo perché il JSON è stato ricevuto.

### Client → server

`start_session`, `action_step_complete`, `question_answers`, `interject_start`, `interject_question`, `interject_resume`, `set_tts_config`, `pause_session`, `resume_session`, `ping`, `skip_step`.

### Sincronizzazione

Il client deve usare il tempo effettivo dell'audio per:
- mostrare progressivamente il testo della narrazione usando `marks`;
- aprire le schede legate a `reveal_gate_step`;
- eseguire decorazioni e controlli dei widget al loro offset;
- inviare l'ACK solo quando il passaggio richiesto è davvero terminato.

Su Android l'orologio deve essere basato su ExoPlayer/Media3 (o un player equivalente già verificato), non su timer Compose. Pausa, ripresa, seek, skip, interruzioni e cambio velocità devono mantenere coerente lo stato.

## Endpoint principali

- WebSocket: `/api/v1/whiteboard/ws`.
- Corsi: `GET /api/v1/courses`, `GET /api/v1/courses/{course_id}`.
- Sessione compilata: `GET /api/v1/courses/{course_id}/sessions/{session_id}`.
- Esercizi: `GET /api/v1/courses/{course_id}/sessions/{session_id}/exercises`.
- Diagnosi d'ingresso: `GET /api/v1/courses/{course_id}/sessions/{session_id}/entry`.
- Valutazione: `POST /api/v1/grade`.
- Generazione e gestione contenuti: gli endpoint di job e ingest vanno censiti e documentati prima di integrarli nell'interfaccia.

L'endpoint WebSocket accetta la connessione e invia subito `connection_established`; il client poi invia `start_session` con `course_id` e `session_id`.

## Adattamenti obbligatori per Virgola

1. **Lingua:** i prompt, le etichette, i fallback e i messaggi didattici sono in parte cinesi. Serve una revisione sistematica per italiano e inglese misto, non una semplice traduzione della UI.
2. **Identità studente:** il runtime crea un identificativo cookie/connessione. Va definita una strategia stabile e privata per collegarlo all'account locale Virgola senza esporre identificativi personali.
3. **Rete:** supportare LAN e VPN, HTTPS/WSS preferiti, timeout e riconnessione esplicita. Nessun servizio pubblico o account cloud obbligatorio.
4. **Sicurezza contenuti:** `generated_animation.html` è HTML generato. Non va eseguito in una WebView privilegiata; inizialmente sarà disabilitato o reso tramite un renderer isolato e limitato.
5. **Audio:** gli URL `/live` sono relativi al server. Virgola deve risolverli rispetto all'host configurato e gestire audio mancante senza bloccare la lezione.
6. **PDF:** il parser Lumen usa PyMuPDF e conserva pagine e figure; la qualità del renderer PDF dei libri di Virgola non va toccata.
7. **Offline:** il runtime live richiede rete. L'app deve almeno conservare localmente corso, progressi e stato di ripresa; non promettere lezioni live offline.
8. **Licenze:** MIT copre il codice del repository, non automaticamente corsi, libri, figure, fonti o contenuti del repository privato.

## Fasi d'implementazione

- [x] Ispezionati struttura, licenza, protocollo, runtime e client di riferimento.
- [x] Creato un branch di integrazione separato da `main`.
- [ ] Implementare parser Kotlin e test del protocollo.
- [ ] Implementare trasporto WebSocket e REST con gestione lifecycle/reconnect.
- [ ] Implementare audio clock e ACK affidabili.
- [ ] Mappare board/graph/ask/illustration sulla lavagna Compose.
- [ ] Preparare immagine Docker e storage persistente per il NAS.
- [ ] Tradurre e verificare prompt, contenuti e test italiani/inglesi.
- [ ] Test end-to-end con il corso demo e poi con contenuti propri autorizzati.

## Criteri di accettazione

- Nessuna modifica al renderer PDF dei libri.
- Nessun merge su `main` e nessun deploy NAS senza approvazione.
- Le vecchie lezioni restano leggibili e l'archivio non viene migrato distruttivamente.
- Un ACK non viene inviato prima della fine effettiva di audio/rendering.
- Un'interruzione riprende la lezione dal punto corretto.
- Gli errori di rete non cancellano contenuti o progressi locali.
- Il client non esegue HTML generato con privilegi dell'app.
