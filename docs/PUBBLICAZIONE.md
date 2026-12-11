# Pubblicazione di Virgola

Questo documento descrive lo stato della repository rispetto alla distribuzione. **La compilazione CI di un APK debug non equivale a una release pronta per gli utenti.**

## Stato attuale

- Progetto Android in sviluppo attivo.
- Varianti Gradle: `completa` e `libera`.
- Entrambe condividono l'identificativo definitivo `it.virgola.app`.
- Il precedente identificativo `app.tratto.fork` resta quello delle installazioni esistenti: il nuovo package viene installato come app separata e non può aggiornare quella vecchia.
- La CI esegue i test JVM e compila entrambe le varianti debug con il nuovo identificativo; l'ultima esecuzione verificata sul branch di migrazione è verde.
- Gli APK CI sono artefatti temporanei di verifica, non release firmate per la distribuzione.
- L'interfaccia attuale è in italiano.

## Migrazione dell'identificativo

Il cambio a `it.virgola.app` è intenzionale e crea una nuova installazione Android. Non disinstallare `app.tratto.fork` per installare questa versione: Android le considera due applicazioni distinte e i dati privati non vengono trasferiti automaticamente.

Prima di considerare conclusa la migrazione:
- [ ] Installare la nuova app mantenendo installata la vecchia.
- [ ] Verificare un percorso affidabile per importare libri, appunti, lezioni, preferenze e allegati dal backup completo.
- [ ] Verificare i dati importati direttamente sul dispositivo, inclusi PDF, annotazioni, segnalibri e impostazioni.
- [ ] Conservare almeno una copia integra del backup originale.
- [ ] Non rimuovere la vecchia app finché il ripristino non è stato verificato integralmente.

## Prima di pubblicare

- [ ] Definire store e canali di distribuzione per ciascun flavor.
- [ ] Verificare minSdk, targetSdk, ABI, permessi, manifest e dipendenze transitive.
- [ ] Verificare la variante libera: assenza di dipendenze Google proprietarie, permessi non necessari e componenti non liberi.
- [ ] Configurare una chiave di firma di release conservata fuori dal repository e custodita con backup sicuro.
- [ ] Definire versionCode/versionName e una politica di aggiornamento compatibile con le installazioni del nuovo package.
- [ ] Eseguire test su dispositivi reali, inclusi tablet, penna, rotazione, split screen e ripristino backup.
- [ ] Sostituire gli screenshot e la grafica ereditati da Tratto con materiale aggiornato e verificato di Virgola.
- [ ] Controllare le schede Fastlane in italiano e inglese, i changelog e le traduzioni. La scheda inglese deve dichiarare che l'interfaccia dell'app è attualmente in italiano.
- [ ] Verificare licenze, attribuzioni, privacy policy e dichiarazioni richieste dallo store.
- [ ] Preparare una build release firmata e installarla come aggiornamento su una copia di test dei dati importati.
- [ ] Verificare esportazione e ripristino del backup prima di distribuire.

## Metadati e materiale ereditato

Le descrizioni Fastlane e i titoli sono stati aggiornati per presentare Virgola. I changelog numerati già presenti e le immagini in `fastlane/metadata/android/en-US/images` provengono invece dal progetto Tratto: non vanno pubblicati come cronologia o screenshot di release di Virgola. Prima della prima pubblicazione bisogna creare changelog nuovi, coerenti con il versionCode/versionName effettivo, e sostituire tutte le immagini.

La cartella `docs/fdroid` contiene una ricetta F-Droid storica di Tratto. Non è una ricetta valida per questa repository e non deve essere inviata a fdroiddata.

## Firma

La configurazione di firma release locale usa il file:

```
~/.config/tratto/firma.properties
```

Il nome della cartella è un dettaglio storico della configurazione locale. Il file contiene credenziali private e **non deve essere committato**. La CI usa una chiave debug dedicata esclusivamente per rendere installabili e confrontabili gli APK di test: non è una chiave di release.

## Rilascio

Quando la distribuzione sarà stata decisa, creare una checklist specifica per lo store scelto. Non riutilizzare automaticamente ricette, identificativi o istruzioni di Tratto.
