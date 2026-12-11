# Piano di lavoro — Virgola

Questo documento raccoglie le priorità concordate per portare avanti Virgola dopo la separazione dalla vecchia installazione. Il lavoro procede per fasi verificabili: nessun merge o rilascio viene dato per scontato.

## Stato iniziale

- Identificativo della nuova app: `it.virgola.app`.
- La vecchia app `app.tratto.fork` resta separata e va conservata finché il trasferimento non è verificato.
- Branch di lavoro: `migration/nuovo-application-id`.
- Branch da mantenere: `main`, `migration/nuovo-application-id`, `feature/trasferimento-vecchia-app`.
- I cinque branch obsoleti sono stati eliminati da remoto. La rimozione delle copie locali va ancora verificata.
- La chiave JKS di release e `firma.properties` devono restare fuori dal repository.
- La PR #4, relativa all'esportazione dalla vecchia app, resta in bozza fino al collaudo del trasferimento.

## Fase 1 — Migrazione completa e sicura

- [ ] Esportare un pacchetto completo dalla vecchia installazione con il comando di trasferimento dedicato.
- [ ] Importarlo nella nuova app senza disinstallare la vecchia e senza cancellare il backup originale.
- [ ] Verificare note, pagine, notebook, libri PDF, annotazioni, immagini, caselle di testo, cestino, segnalibri e posizione di lettura.
- [ ] Verificare lezioni e relativi allegati, file personali, font e preferenze, quando presenti.
- [ ] Chiudere e riaprire Virgola e controllare che dati e impostazioni siano ancora disponibili.
- [ ] Ripetere il controllo con un archivio non valido o incompleto: l'importazione deve rifiutarlo senza danneggiare i dati già presenti.
- [ ] Solo dopo il collaudo, valutare la chiusura/integrazione della PR #4 e conservare una copia verificata del backup.

## Fase 2 — Libri e PDF sul tablet

Decisioni già definite:
- Layout automatico in base allo spazio disponibile, con possibilità di scelta manuale per singolo libro.
- Copertina singola; pagine successive in doppia pagina quando lo spazio lo consente.
- Appunti affiancati al PDF in un pannello laterale ridimensionabile, mai sovrapposti alla pagina.
- Annotazioni su un livello separato sopra il PDF originale.
- Importare un PDF non deve creare automaticamente un documento Appunti.
- Icone semantiche, niente emoji.

Verifiche da completare su un tablet reale:
- [ ] PDF verticali, orizzontali, ruotati e scannerizzati.
- [ ] File grandi e pagine complesse: nitidezza, tempi di apertura, memoria e fluidità.
- [ ] Zoom e pan, gesto di sfoglio, cambio pagina singola/doppia e rotazione schermo.
- [ ] Miniature, copertina, indice, segnalibri e ripristino della posizione.
- [ ] Annotazioni preesistenti, Appunti affiancati, esportazione e collegamenti/QR.
- [ ] Verificare il renderer di compatibilità: non rimuoverlo finché il nuovo percorso non è affidabile.

La qualità originale del rendering e delle anteprime PDF è un requisito di regressione: non deve peggiorare.

## Fase 3 — Interfaccia coerente in tutte le schermate

- [ ] Rivedere Libreria, notebook, Libri, Editor, Impostazioni, Backup, Esportazione e Lezioni.
- [ ] Uniformare gerarchia dei titoli, spaziature, allineamenti, dimensioni e stati dei pulsanti.
- [ ] Usare vere finestre di dialogo per conferme e operazioni distruttive; usare moduli con etichette, validazione e feedback chiari.
- [ ] Evitare centrature non motivate di contenuti e controlli; mantenere la composizione tablet ordinata e leggibile.
- [ ] Controllare accessibilità: descrizioni delle icone, aree tattili, contrasto e stati selezionati/disabilitati.
- [ ] Conservare Material 3, tipografia Manrope e animazioni di transizione già presenti.

## Fase 4 — Stabilità, prestazioni e manutenzione

- [ ] Eseguire i test JVM e compilare entrambe le varianti (`libera` e `completa`) dopo ogni tranche.
- [ ] Verificare backup, ripristino, importazione PDF, salvataggi durante il cambio schermata e ripresa dopo interruzioni.
- [ ] Controllare memoria e prestazioni su sessioni lunghe e PDF grandi.
- [ ] Separare gradualmente i componenti troppo grandi; evitare riscritture radicali senza necessità.
- [ ] Mantenere README, documentazione tecnica e CI allineati al codice realmente verificato.

## Fase 5 — Preparazione al rilascio

- [ ] Scegliere i canali di distribuzione per le varianti libera e completa.
- [ ] Sostituire immagini e schermate ereditate dal progetto d'origine con materiale attuale di Virgola.
- [ ] Rivedere descrizioni, changelog, versioni, licenze, attribuzioni e informativa privacy.
- [ ] Preparare una release firmata e verificare l'aggiornamento su una copia di test con dati già importati.
- [ ] Conservare in modo sicuro la chiave di firma e una copia di recupero.

## Lavori già avviati

- Pulizia dei branch remoti obsoleti.
- Aggiornamento di README, riferimenti CI e documentazione del lettore.
- Esclusione di `firma.properties` da Git.
- Sostituzione nella Libreria delle conferme di eliminazione/svuotamento con finestre `AlertDialog`.

Le modifiche al codice vanno considerate completate soltanto dopo una build verde e, dove richiesto, una verifica sul tablet.
