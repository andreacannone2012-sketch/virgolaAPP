# Project memory

## Product intent & audience

- App educativa con modulo "Lezioni": lezioni strutturate (passi → blocchi di lavagna: definizione, esempio, mappa concettuale, elenco), riproduzione animata, voce sintetica, quiz/ripasso, annotazioni a penna, riconoscimento scrittura a mano, esportazione PDF, salvataggio nel notebook, condivisione.
- Esiste un server esterno (sul NAS) con cui il client comunica; risposte "a flusso" (streaming).

## Brand personality & voice

- Tone in conversation with user: italiano, collaborativo, analitico; l'utente preferisce analisi prima di intervento ("prima analizza, poi costruiamo").

## Visual design & UX direction

- Lezione呈现 come scena animata (lavagna con blocchi, riproduzione passo-passo), con overlay di annotazione a penna.

## Decisions, constraints & rationale

- Piano approvato dall'utente per rifattorizzare il modulo Lezioni; si parte in modalità build da sessione e client di rete, non dalla parte server.
- **Da riscrivere**: `SessioneLezione` (~570 righe, "classe dio": riproduzione, voce, penna, quiz, PDF, salvataggio, condivisione, scrittura a mano) — da dividere per ruoli. `ClienteLezioni` — tre metodi HTTP quasi identici da unificare; metodo `chiedi` (non a flusso) ormai morto, da rimuovere.
- **Da ritoccare**: `ArchivioLezioni` legge/interpreta tutti i JSON per trovare la nota collegata — lento, serve un indice nota→lezione. Modello Lezione usa tipi di blocco come stringhe ("def", "ex", "map") — fragile, ma il formato JSON su disco va preservato. Logica di fallback voce neurale annidata nel loop di riproduzione, da estrarre. Lezioni parziali: il salvataggio a metà lezione avviene solo nel percorso di errore — da gestire esplicitamente.
- Le lezioni sono salvate come file JSON dentro l'albero del backup.
- La parte server servirà più avanti (per indice nota→lezione e salvataggio parziale lato server).

## Open questions & assumptions

- Si assume che il protocollo con il server NAS resti invariato nella prima fase di rifattorizzazione.
- Formato JSON su disco delle lezioni: da non rompere; eventuale migrazione da definire.
- Come salvare/gestire le lezioni parziali in modo esplicito è ancora da decidere.