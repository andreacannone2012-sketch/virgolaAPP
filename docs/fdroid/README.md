# Nota storica: pubblicazione F-Droid di Tratto

<aside>
Questo documento e il file `it.frumorn.tratto.yml` accanto **non sono una configurazione di pubblicazione di Virgola**. Sono materiale ereditato dal progetto originale Tratto e descrivono il repository, il pacchetto e i tag upstream di Frumorn12.
</aside>

Il file `it.frumorn.tratto.yml` è la ricetta storica usata dal progetto [Tratto](https://github.com/Frumorn12/tratto) per la versione libera. I riferimenti a repository, autore, package metadata e tag appartengono a quel progetto e non devono essere copiati in una richiesta di pubblicazione di Virgola.

Virgola deriva da Tratto, ma questa repository ha un proprio ciclo di sviluppo. L'identificativo applicazione attuale è `it.virgola.app`; `app.tratto.fork` è il vecchio identificativo dell'installazione precedente. La scelta di `it.virgola.app` è già stata applicata alla configurazione Gradle: non sostituirla con il package storico di Tratto.

Prima di preparare una pubblicazione F-Droid o su un altro store occorre:

1. Definire i canali di distribuzione e verificare quali flavor pubblicare.
2. Verificare che la variante libera non includa dipendenze o permessi non ammessi.
3. Preparare una chiave e una procedura di firma coerenti con lo store scelto.
4. Aggiornare metadati, changelog, icona, grafica e screenshot: gli asset storici in `fastlane/metadata/android/en-US/images` appartengono a Tratto e non sono materiale promozionale approvato per Virgola.
5. Verificare il trasferimento dei dati dalle installazioni precedenti e i controlli richiesti dallo store sulla versione esatta che si intende pubblicare.

Per il progetto Virgola, fare riferimento alla [guida di pubblicazione](../PUBBLICAZIONE.md). Non inviare il file YAML storico a fdroiddata per questa repository.
