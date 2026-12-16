# Virgola Reader (Docker)

Lettore PDF self-hosted pensato per il PC, con la stessa priorità del lettore Libri Android: nitidezza elevata, zoom fluido, rendering progressivo e annotazioni affidabili.

Stato: fondazione iniziale. Il progetto è isolato in questa cartella e non modifica il codice Android.

## Principi non negoziabili

- **Offline-first:** la lettura, l'importazione, la modifica e il salvataggio funzionano senza Internet. Il container non chiama servizi esterni e non invia telemetria.
- **Autonomia Android:** Virgola Android continua a funzionare esattamente come prima, anche senza NAS o rete. Questo progetto non è una dipendenza dell'app Android.
- **Nessuna sincronizzazione in questa fase:** il server è soltanto il backend locale del Reader. Non esistono endpoint di sync e non viene contattata l'app Android.
- **Nessuna cancellazione remota automatica:** annotazioni e revisioni sono conservate nel database locale; l'eliminazione è una tombstone locale, non una cancellazione fisica. Il modello registra dispositivo d'origine, revisioni ed eventi, per rendere possibile una futura sincronizzazione conservativa.
- **Separazione dei dati:** il PDF originale non viene modificato. Le annotazioni sono salvate separatamente e referenziano coordinate normalizzate della pagina.
- **Isolamento:** l'intero progetto vive in reader-docker/; nessun file dell'app Android viene alterato.

## Avvio rapido

Richiede Docker Engine e Docker Compose v2.

    cd reader-docker
    mkdir -p data
    docker compose up -d --build

Aprire http://IP-DEL-NAS:8787 dal PC.

I PDF e il database vengono conservati in reader-docker/data/. Per backup coerenti, arrestare il container prima di copiare il database SQLite e la cartella dei PDF:

    docker compose down
    cp -a data data-backup
    docker compose up -d

Per impostare una porta diversa:

    VIRGOLA_READER_PORT=8788 docker compose up -d --build

Non esporre la porta direttamente su Internet. Usare soltanto LAN/VPN o un reverse proxy con autenticazione e TLS.

## Architettura

- **Frontend:** React + TypeScript + Vite.
- **PDF:** Mozilla PDF.js; worker locale incluso nel bundle, quindi nessuna CDN runtime.
- **Rendering:** canvas ad alta densità, oversampling iniziale 1,25x, larghezza di rendering massima di 4096 px e budget massimo per evitare allocazioni eccessive. Le nuove rasterizzazioni vengono preparate fuori dal canvas visibile e sostituiscono la precedente solo quando sono pronte.
- **Annotazioni:** livello indipendente dal PDF, coordinate normalizzate, salvataggio per annotazione.
- **Backend:** FastAPI.
- **Persistenza:** SQLite + file PDF in volume Docker.

La prima base implementa importazione, libreria locale, apertura PDF, navigazione pagine, modalità pagina singola/doppia automatica o manuale, zoom, ricerca del testo nella pagina corrente, penna, evidenziatore, testo e gomma con salvataggio locale. È una base di sviluppo: qualità e compatibilità vanno ancora validate con una raccolta di PDF reali e confrontate visivamente con il tablet.

## Modello dati predisposto per il futuro

Ogni annotazione ha:
- UUID stabile;
- libro e indice pagina;
- tipo e payload separati;
- data di creazione/aggiornamento;
- dispositivo d'origine;
- numero di revisione;
- eventuale tombstone di eliminazione;
- ambito dell'eliminazione e indicatore di conferma esplicita.

Ogni modifica produce un evento append-only. Le cancellazioni correnti sono **solo locali al Reader** (device_only) e non sono mai candidate a una futura propagazione remota. Una futura cancellazione su tutti i dispositivi dovrà avere un flusso separato con conferma esplicita e registrazione della scelta dell'utente. Non implementare mai una strategia last-write-wins che possa perdere annotazioni concorrenti: i conflitti devono essere conservati e presentati all'utente.

## API locale (prima fase)

- GET /api/health
- GET /api/meta
- GET /api/books
- POST /api/books (importazione PDF)
- GET /api/books/{id}/file
- GET /api/books/{id}/reading-state
- PUT /api/books/{id}/reading-state
- GET /api/books/{id}/annotations
- PUT /api/books/{id}/annotations/{annotation_id}
- DELETE /api/books/{id}/annotations/{annotation_id} (tombstone locale, mai propagata)

Non esistono API di sincronizzazione. Non esiste un comando per eliminare libri o dati da un dispositivo remoto.

## Limiti da affrontare prima di un uso quotidiano

1. Test di qualità su PDF vettoriali, scansioni, pagine ruotate, font incorporati, trasparenze e documenti molto lunghi.
2. Verifica di memoria e prestazioni su PC e NAS.
3. Verifica di backup/ripristino con SQLite e file PDF.
4. Implementare protezione di accesso prima di esporre il Reader oltre la LAN/VPN fidata.
5. Aggiungere importazione/esportazione di backup delle annotazioni e strumenti di recupero.
6. Solo in una fase futura progettare il protocollo di sincronizzazione, senza renderlo obbligatorio per Android.
