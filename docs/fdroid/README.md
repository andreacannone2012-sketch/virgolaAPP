# Nota storica: pubblicazione F-Droid di Tratto

<aside>
Questo documento e il file `it.frumorn.tratto.yml` accanto **non sono una configurazione di pubblicazione di Virgola**. Sono materiale ereditato dal progetto originale Tratto e descrivono il repository, il pacchetto e i tag upstream di Frumorn12.
</aside>

Il file `it.frumorn.tratto.yml` è la ricetta storica usata dal progetto [Tratto](https://github.com/Frumorn12/tratto) per la versione libera. I riferimenti a repository, autore, package metadata e tag appartengono a quel progetto e non devono essere copiati in una richiesta di pubblicazione di Virgola.

Virgola deriva da Tratto, ma questa repository ha un proprio ciclo di sviluppo. Prima di preparare una pubblicazione F-Droid o su un altro store occorre:

1. Definire e verificare l'identificativo applicazione definitivo. L'attuale `applicationId` è `app.tratto.fork`: non cambiarlo senza una migrazione pianificata, perché identifica l'installazione e i dati esistenti.
2. Decidere quali flavor distribuire e verificare che la variante libera non includa dipendenze o permessi non ammessi.
3. Preparare una chiave e una procedura di firma coerenti con lo store scelto.
4. Aggiornare metadati, changelog, icona, grafica e screenshot: gli asset storici in `fastlane/metadata/android/en-US/images` appartengono a Tratto e non sono materiale promozionale approvato per Virgola.
5. Eseguire i controlli richiesti dallo store sulla versione esatta che si intende pubblicare.

Per il progetto Virgola, fare riferimento alla [guida di pubblicazione](../PUBBLICAZIONE.md). Non inviare il file YAML storico a fdroiddata per questa repository.
