# Pubblicazione di Virgola

Questo documento descrive lo stato della repository rispetto alla distribuzione. **La compilazione CI di un APK debug non equivale a una release pronta per gli utenti.**

## Stato attuale

- Progetto Android in sviluppo attivo.
- Varianti Gradle: `completa` e `libera`.
- Entrambe condividono attualmente l'`applicationId` `it.virgola.app`.
- La CI esegue test JVM e build debug di entrambe le varianti.
- Gli APK CI sono artefatti temporanei di verifica, non release firmate per la distribuzione.
- L'interfaccia attuale è in italiano.

## Prima di pubblicare

- [ ] Confermare l'`applicationId` definitivo (`it.virgola.app`). Qualunque modifica richiede un piano di migrazione: non cambiarlo come semplice operazione di pulizia.
- [ ] Definire store e canali di distribuzione per ciascun flavor.
- [ ] Verificare minSdk, targetSdk, ABI, permessi, manifest e dipendenze transitive.
- [ ] Verificare la variante libera: assenza di dipendenze Google proprietarie, permessi non necessari e componenti non liberi.
- [ ] Configurare una chiave di firma di release conservata fuori dal repository e custodita con backup sicuro.
- [ ] Definire versionCode/versionName e una politica di aggiornamento compatibile con le installazioni esistenti.
- [ ] Eseguire test su dispositivi reali, inclusi tablet, penna, rotazione, split screen, ripristino backup e aggiornamento da versione precedente.
- [ ] Sostituire gli screenshot e la grafica ereditati da Tratto con materiale aggiornato e verificato di Virgola.
- [ ] Controllare le schede Fastlane in italiano e inglese, i changelog e le traduzioni. La scheda inglese deve dichiarare che l'interfaccia dell'app è attualmente in italiano.
- [ ] Verificare licenze, attribuzioni, privacy policy e dichiarazioni richieste dallo store.
- [ ] Preparare una build release firmata e installarla come aggiornamento su una copia di test dei dati esistenti.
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
