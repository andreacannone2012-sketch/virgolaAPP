# Trasferimento completo dei dati di Virgola

## Obiettivo

Fornire un formato di migrazione indipendente da applicationId e certificato di firma. La vecchia installazione esporta i propri dati in una cartella scelta dall'utente; la nuova installazione importa il pacchetto dalla stessa cartella. Il formato resta disponibile per future migrazioni tra versioni.

## Interfaccia prevista

- **Trasferisci tutti i dati**: apre il selettore Android delle cartelle (Storage Access Framework), crea un pacchetto di migrazione nella cartella scelta e verifica la scrittura.
- **Ripristina da cartella**: l'utente sceglie la cartella contenente il pacchetto; l'app individua il backup valido più recente, ne verifica formato e integrità e prepara il ripristino.
- Prima di sostituire dati già presenti, mostra un riepilogo e richiede conferma esplicita. Un ripristino non deve mai cancellare l'unica copia dei dati.

## Contenuti da trasferire

- Archivio files/tratto completo, usando il formato .tratto esistente: note, libri PDF, pagine, annotazioni, immagini, cestino, cartelle, lezioni e relativi allegati/file.
- File utente esterni all'archivio, inclusi font personali e modello della voce offline, mantenendo percorsi relativi.
- Preferenze utente impostazioni e, quando presente, lezioni.
- Manifest con versione del formato, versione dell'app, data, elenco file, dimensioni e SHA-256.

Non trasferire autorizzazioni SAF, URI di cartelle, token Google/Drive, account Android o stato interno di WorkManager: sono legati all'installazione/dispositivo e devono essere riconfigurati nella nuova app. Non copiare database di sistema o cache.

## Sicurezza e integrità

- Pacchetto indipendente dal package name e dalla firma APK.
- Verifica di manifest, versione, dimensioni, checksum e percorsi prima di applicare qualsiasi dato.
- Rifiuto di archivi malformati, path traversal, file duplicati e versioni future non supportate.
- Preparazione completa in area temporanea; nessuna modifica ai dati esistenti se la verifica fallisce.
- Ripristino esplicito, con avviso se la nuova installazione contiene già dati.
- Il pacchetto non viene caricato su servizi cloud: viene scritto esclusivamente nella cartella scelta dall'utente.

## Firma APK: vincolo separato dal formato

Il formato può essere implementato e usato da qualunque applicationId. Per installare una versione di migrazione sopra l'app già presente con package app.tratto.fork, Android richiede però la stessa chiave privata che ha firmato l'app installata. Una nuova debug key generata da GitHub Actions non è equivalente alla vecchia debug key locale. Se la vecchia chiave non è recuperabile, l'APK di migrazione non può aggiornare l'installazione esistente; il pacchetto di migrazione potrà comunque essere importato nella nuova app una volta esportato dalla vecchia installazione.

## Compatibilità

Il formato deve essere versionato e mantenuto compatibile tra le varianti completa e libera, anche se la variante libera non può usare le funzioni specifiche delle lezioni. Le funzioni non disponibili nella variante di destinazione non devono cancellare i relativi file: devono restare conservati nell'archivio, pronti per un'eventuale installazione della variante completa.