# Virgola

**Virgola è un'app Android per scrivere a mano, organizzare appunti e studiare sui PDF.** È pensata soprattutto per tablet con penna attiva: un quaderno digitale in cui note, libri, annotazioni e materiali di studio convivono senza perdere la naturalezza della scrittura.

Il progetto è in sviluppo attivo. Questa repository contiene il codice sorgente e il lavoro in corso; non rappresenta ancora una release stabile destinata alla distribuzione generale.

[![Android CI](https://github.com/andreacannone2012-sketch/virgolaAPP/actions/workflows/android-libri.yml/badge.svg?branch=fix%2Fqualita-rendering-pdf-libro)](https://github.com/andreacannone2012-sketch/virgolaAPP/actions/workflows/android-libri.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
![Android](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

## Cosa puoi fare

### Scrivere e organizzare

- Creare note a mano libera e organizzarle in notebook e cartelle.
- Creare una **lavagna infinita** dal menu di «Nuova nota»: una tela senza bordi, dove ci si sposta e si zooma in ogni direzione e si scrive, si disegna e si aggiungono testi e immagini anche fuori dalla pagina.
- Usare penna, matita, pennarello ed evidenziatore, con supporto alla pressione e all'inclinazione della penna compatibile.
- Selezionare i tratti con il lazo per spostarli, ridimensionarli, copiarli e modificarne il colore.
- Aggiungere caselle di testo formattate e immagini alle pagine.
- Scegliere pagine bianche, a righe, a quadretti o puntinate.
- Annullare e ripetere le modifiche, usare la modalità scura e creare note rapide senza interrompere il lavoro nell'altra app.

### Studiare sui PDF

- Importare PDF e consultarli in una modalità lettore dedicata.
- Usare la visualizzazione a pagina singola o doppia, adattata allo spazio disponibile.
- Scrivere e annotare direttamente sopra le pagine, mantenendo separati il documento originale e le annotazioni.
- Aprire gli appunti collegati al libro quando servono, senza crearli automaticamente durante l'importazione.
- Ritrovare la posizione di lettura, consultare miniature, indice e segnalibri personalizzabili.
- Cercare il testo nella pagina corrente del PDF.
- Seguire i collegamenti presenti nel documento e leggere URL o QR code riconosciuti localmente.

### Strumenti di studio

- Nella versione completa, riconoscere espressioni matematiche scritte a mano e aggiungere il risultato alla pagina.
- Nella versione completa, trascrivere una selezione manoscritta in testo modificabile.
- Nella versione completa, usare la sezione Lezioni collegata a un proprio server: le lezioni possono essere trasformate in note e conservate nell'archivio.

## Versioni dell'app

Il progetto genera due varianti Android, con lo stesso identificativo applicazione:

| Variante | Caratteristiche |
| --- | --- |
| **Completa** | Include ML Kit Digital Ink, backup Google Drive, collegamento a Google Docs e funzioni Lezioni collegate al server configurato dall'utente. |
| **Libera** | Esclude le librerie Google proprietarie. Offre il backup in una cartella scelta dall'utente e non include le funzioni che dipendono da ML Kit o Google Drive. |

Le due varianti sono gestite dai product flavor Gradle `completa` e `libera`. Non sono due applicazioni con dati separati: condividono l'identificativo Android. Prima di passare da una variante firmata con una chiave diversa all'altra, esporta un backup e verifica la procedura di ripristino.

## Dati e backup

Le note vengono conservate nell'area privata dell'app sul dispositivo. L'archivio comprende pagine, tratti, immagini, caselle di testo, PDF allegati e anteprime.

Sono disponibili:

- **Backup locale `.tratto`**, esportabile e ripristinabile.
- **Backup automatico in una cartella**, nella variante libera.
- **Backup su Google Drive**, nella variante completa.
- **Collegamento a Google Docs**, nella variante completa: crea un documento specchio della nota, aggiornato da Virgola in una sola direzione.
- **Ripristino con unione**, pensato per conservare anche le note presenti soltanto sul dispositivo.

Le funzioni che comunicano con servizi esterni sono opzionali e dipendono dalla variante e dalla configurazione: per esempio Google Drive e le Lezioni. Il riconoscimento Digital Ink di ML Kit viene eseguito sul dispositivo dopo il download del relativo modello.

Per i dettagli tecnici e le regole di ripristino consulta [la documentazione del backup](docs/backup.md).

## Requisiti

- Android **14 o successivo**.
- Dispositivo Android con architettura **ARM64**.
- Per l'esperienza completa di scrittura, è consigliata una penna attiva compatibile con il dispositivo.
- Per le funzioni Lezioni è necessario configurare il server dedicato; non è un servizio cloud fornito da questa app.

L'interfaccia e la documentazione sono attualmente in italiano.

## Compilare il progetto

### Ambiente

- JDK 21
- Android SDK con Android platform 37 e Build Tools 37
- Gradle Wrapper incluso nel repository

Imposta il percorso dell'SDK, se necessario:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
```

### Test e build debug

Per eseguire i test JVM e compilare entrambe le varianti:

```sh
chmod +x gradlew
./gradlew \
  :app:testLiberaDebugUnitTest \
  :app:testCompletaDebugUnitTest \
  :app:assembleLiberaDebug \
  :app:assembleCompletaDebug
```

Gli APK vengono generati in:

- `app/build/outputs/apk/libera/debug/`
- `app/build/outputs/apk/completa/debug/`

Per compilare una singola variante:

```sh
./gradlew :app:assembleLiberaDebug
./gradlew :app:assembleCompletaDebug
```

La pipeline GitHub Actions esegue i test JVM e compila entrambe le varianti. Gli APK di debug vengono pubblicati come artefatti temporanei della relativa esecuzione CI.

### Lezioni e voce neurale

La funzione Lezioni della variante completa può usare un server configurato dall'utente. Per abilitare la sintesi vocale neurale locale è necessario aggiungere l'AAR di sherpa-onnx in `app/libs/sherpa-onnx.aar`; i dettagli e le altre dipendenze sono descritti in [docs/LEZIONI.md](docs/LEZIONI.md).

## Documentazione tecnica

- [Modalità Libro: utilizzo e comportamento](docs/LIBRO.md)
- [Guida alla pubblicazione e checklist release](docs/PUBBLICAZIONE.md)
- [Architettura di Libri 2.0](docs/LIBRI-2-0-ARCHITETTURA.md)
- [Backup e ripristino](docs/backup.md)
- [Lezioni e integrazione con il server](docs/LEZIONI.md)
- [Collegamento a Google Docs](docs/google-docs.md)
- [Licenza Allo](docs/OFL-Allo.txt), [licenza Manrope](docs/OFL-Manrope.txt) e [font Hershey](docs/Hershey-fonts.txt)

## Origini e licenza

Virgola è un progetto derivato dal lavoro open source **[Tratto](https://github.com/Frumorn12/tratto)**. La base di partenza, le librerie e i contributi originari restano riconosciuti ai rispettivi autori; il codice e le funzionalità evolvono in questa repository.

Il progetto è distribuito secondo la licenza [MIT](LICENSE). Le dipendenze e le risorse di terze parti mantengono le rispettive licenze, indicate nella documentazione e nei relativi progetti.
