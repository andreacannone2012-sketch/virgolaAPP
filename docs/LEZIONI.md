# Lezioni — tutor interattivo

La sezione Lezioni viene riprogettata come uno spazio di apprendimento guidato. Il riferimento di prodotto è Ahaboard: il tutor conversa con lo studente e, mentre spiega, costruisce una lavagna leggibile e progressiva. Virgola mantiene la propria identità visiva e si integra con la libreria di appunti.

## I tre percorsi

- **Argomento** — spiega un concetto con ordine, esempi e schemi.
- **Compiti** — aiuta a risolvere un esercizio con domande e indizi, senza anticipare subito tutta la soluzione.
- **Esame** — organizza il ripasso e mette in evidenza concetti, collegamenti ed errori frequenti.

Il percorso selezionato viene passato al tutor anche nelle richieste successive, non è soltanto un'etichetta grafica.

## Esperienza

La home contiene la scelta del percorso, una richiesta testuale, l'allegato di una foto e le lezioni recenti.

Lo spazio di lavoro ha due pannelli coordinati:

- **Lavagna**: passaggi, definizioni, esempi, elenchi, mappe, riquadri ed evidenziazioni. I passaggi arrivano dal server in streaming e la lavagna scorre con il contenuto nuovo.
- **Conversazione**: messaggi dello studente e del tutor, richieste di chiarimento, suggerimenti successivi e allegati fotografici.

È possibile interrompere la risposta, disattivare la voce, chiedere un altro esempio o una spiegazione diversa, generare un quiz, creare appunti nella libreria ed esportare la lezione in PDF.

## Archiviazione e compatibilità

Le lezioni continuano a essere salvate come JSON nell'albero dell'archivio Virgola, quindi seguono il backup locale dell'archivio. Il formato dei blocchi e i nomi dei campi già esistenti restano invariati. Il campo opzionale `chat` conserva la conversazione completa; i JSON precedenti, che non lo contengono, vengono letti come prima.

La funzione «Crea appunti» riusa `LezioneInNota`: genera una nota vera della libreria. L'esportazione PDF usa lo stesso impaginatore della lezione. Non viene sostituito né modificato il renderer dei PDF dei libri.

## Collegamento al server

Il client usa il protocollo già presente sul NAS:

- `POST /api/lesson-stream` per la spiegazione a eventi;
- `POST /api/quiz` per il quiz;
- `GET /api/health` per il controllo della connessione nelle impostazioni.

Le foto vengono ridotte e inviate come JPEG data URL. Anche il ritaglio da selezione/lazo nell'editor continua a entrare da `StatoApp.richiestaLezione`.

**Limite attuale:** il protocollo client esistente non prevede ancora l'invio diretto di PDF, slide o documenti come fonti consultabili. In questa prima fase sono supportati testo e immagini; il caricamento di materiali di studio richiede un'estensione coordinata del server sul NAS e non viene simulato nell'interfaccia.

## Voce e privacy

La voce neurale offline viene usata quando è installata; se fallisce, il client ripiega sulla sintesi vocale Android. La voce può essere disattivata in qualsiasi momento.

La richiesta parte solo quando l'utente invia un messaggio e il server è configurato. Il client invia al server il testo e le immagini allegate necessari alla richiesta; non carica automaticamente gli altri notebook o i contenuti della libreria.

## Componenti

| Parte | File |
|---|---|
| Home, lavagna e conversazione | `ui/lezione/SchermataLezione.kt` |
| Sessione e stato del tutor | `lezione/SessioneTutor.kt` |
| Modello e JSON | `lezione/Lezione.kt` |
| Archivio | `lezione/ArchivioLezioni.kt` |
| Streaming, quiz e health | `lezione/ClienteLezioni.kt` |
| Foto | `lezione/ImmagineEsercizio.kt` |
| Voce | `lezione/Voce.kt`, `lezione/VoceNeurale.kt` |
| Nota e PDF | `lezione/LezioneInNota.kt` |
| Impostazioni | `ui/impostazioni/SezioneLezioni.kt`, `lezione/PreferenzeLezioni.kt` |

## Passi successivi

1. Verificare compilazione e comportamento della nuova esperienza su tablet.
2. Rifinire interazione e resa dei blocchi sulla lavagna.
3. Estendere il backend per PDF, slide e materiali di studio consultabili.
4. Aggiungere gestione dei materiali per la modalità Esame e scelta della lingua della lezione.
