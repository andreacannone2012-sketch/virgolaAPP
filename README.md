# Virgola

**Virgola è un'app Android per scrivere a mano, organizzare appunti e studiare sui PDF.**

È pensata soprattutto per tablet con penna attiva: un quaderno digitale in cui note, libri, annotazioni e materiali di studio convivono in un unico ambiente, mantenendo la naturalezza della scrittura a mano.

Virgola nasce dal progetto open source Tratto e ne sviluppa l'idea in una direzione più ampia: uno spazio di lavoro per studiare, scrivere, disegnare e organizzare le proprie conoscenze.

Il progetto è in sviluppo attivo. Questa repository contiene il codice sorgente e il lavoro in corso; non rappresenta ancora una release stabile destinata alla distribuzione generale.

[![Android CI](https://github.com/andreacannone2012-sketch/virgolaAPP/actions/workflows/android-libri.yml/badge.svg?branch=main)](https://github.com/andreacannone2012-sketch/virgolaAPP/actions/workflows/android-libri.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
![Android](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

## Funzionalità

### Scrittura e organizzazione

- Creare note a mano libera e organizzarle in notebook e cartelle.
- Creare una **lavagna infinita** dal menu «Nuova nota»: una tela senza bordi, navigabile in ogni direzione, sulla quale scrivere, disegnare e aggiungere testi e immagini anche fuori dalla pagina.
- Utilizzare penna, matita, pennarello ed evidenziatore, con supporto alla pressione e all'inclinazione della penna, quando disponibili sul dispositivo.
- Riconoscere e raddrizzare linee, cerchi, ellissi e rettangoli mantenendo la penna ferma a fine tratto.
- Cancellare i tratti scarabocchiandoci sopra.
- Selezionare i tratti con il lazo per spostarli, ridimensionarli, copiarli e modificarne il colore.
- Aggiungere caselle di testo formattate e immagini alle pagine.
- Scegliere tra sfondi bianchi, a righe, a quadretti e puntinati.
- Aggiungere font personali per le caselle di testo.
- Annullare e ripetere le modifiche.
- Utilizzare l'interfaccia in modalità scura.
- Recuperare dal cestino le note eliminate, entro 30 giorni.
- Esportare e condividere le note come PDF o immagini; le caselle di testo possono essere esportate anche in formato `.txt`.

### Nota rapida e accesso veloce

- **Nota rapida:** un foglietto che rimane sopra l'app in uso, per annotare qualcosa senza interrompere quello che si sta facendo.
- Aprire una nuova nota dal launcher, dai riquadri delle impostazioni rapide o impostando Virgola come assistente digitale.
- Utilizzare il doppio clic del tasto laterale della penna S Pen, sui dispositivi compatibili.
- Aprire o condividere un PDF con Virgola direttamente da altre applicazioni.

### Lettura e annotazione dei PDF

La modalità Libro offre un ambiente dedicato alla lettura e allo studio dei documenti.

- Importare PDF nella libreria e consultarli in una modalità lettore dedicata.
- Utilizzare la visualizzazione a pagina singola o doppia, adattata allo spazio disponibile.
- Scrivere e annotare direttamente sulle pagine, mantenendo separati il documento originale e le annotazioni.
- Aprire gli appunti collegati a un libro quando necessario, senza crearli automaticamente durante l'importazione.
- Ritrovare la posizione di lettura e consultare miniature, indice e segnalibri personalizzabili.
- Cercare il testo nella pagina corrente del PDF.
- Esportare il libro in PDF con gli appunti a lato.
- Seguire i collegamenti presenti nel documento.
- Riconoscere localmente URL e QR code presenti nelle pagine.

### Strumenti di studio

Nella variante completa sono disponibili strumenti aggiuntivi:

- Riconoscimento di espressioni matematiche scritte a mano, con possibilità di inserire il risultato nella pagina.
- Trascrizione di selezioni manoscritte in testo modificabile.
- Riscrittura del testo trascritto in bella scrittura, corsivo o stampatello.

### Lezioni intelligenti

La variante completa include un sistema di lezioni interattive che combina generazione di contenuti, scrittura sulla lavagna e lettura vocale.

Attualmente la funzionalità utilizza un server dedicato configurato dall'utente, raggiungibile tramite HTTPS. Il server inoltra le richieste a Gemini.

È possibile:

- Fare domande scritte a mano o da tastiera, anche a partire da una fotografia o da una selezione della pagina.
- Ricevere spiegazioni accompagnate da contenuti organizzati sulla lavagna.
- Chiedere una spiegazione più semplice con «Non ho capito».
- Mettersi alla prova con quiz e carte di ripasso.
- Salvare una lezione in un notebook oppure esportarla in PDF.
- Riascoltare le lezioni dalla nota.
- Utilizzare una voce neurale offline, scaricabile una volta (circa 64 MB), oppure la voce di sistema Android.

L'integrazione con il server è attualmente parte dell'architettura in evoluzione del progetto. La direzione futura è ridurre la dipendenza da infrastrutture esterne, portando nell'app le funzionalità che possono essere eseguite localmente e mantenendo separati i servizi che richiedono elaborazione remota.

## Roadmap

La roadmap descrive le direzioni di sviluppo del progetto: non costituisce una promessa di rilascio né una pianificazione con scadenze fisse.

### In sviluppo e miglioramento

- **Esperienza di scrittura:** perfezionamento dell'interazione con la penna, degli strumenti e dei pannelli dell'interfaccia.
- **Lavagna infinita:** miglioramenti progressivi a prestazioni, navigazione e gestione dei contenuti.
- **Modalità Libro:** ulteriore attenzione a nitidezza del rendering, fluidità, annotazioni e strumenti di lettura.
- **Lezioni intelligenti:** evoluzione dell'esperienza didattica e della rappresentazione dei contenuti.

### Direzioni future

- **Lezioni più autonome:** portare nell'app le funzionalità che non richiedono necessariamente un server, riducendo la dipendenza dall'infrastruttura esterna.
- **Libreria di illustrazioni:** introdurre un catalogo curato di immagini e disegni riutilizzabili, selezionabili semanticamente durante la generazione delle lezioni.
- **Contenuti didattici più ricchi:** migliorare la composizione di schemi, mappe, riquadri, esempi e materiali visivi.
- **Continuità tra dispositivi:** esplorare strumenti per consultare e sincronizzare libri e annotazioni anche su altri dispositivi, senza rendere la sincronizzazione obbligatoria per utilizzare l'app.
- **Distribuzione:** consolidare le varianti, la documentazione e le procedure di compilazione e pubblicazione.

Le priorità possono cambiare durante lo sviluppo. La conservazione dei dati, l'affidabilità dell'archivio e la qualità della scrittura e della lettura rimangono aspetti fondamentali.

## Varianti dell'app

Il progetto genera due varianti Android tramite i product flavor Gradle `completa` e `libera`.

| Variante | Caratteristiche |
| --- | --- |
| **Completa** | Include ML Kit Digital Ink, backup Google Drive, collegamento a Google Docs e funzionalità Lezioni collegate al server configurato dall'utente. |
| **Libera** | Esclude le librerie Google proprietarie. Offre il backup in una cartella scelta dall'utente e non include le funzionalità che dipendono da ML Kit o Google Drive. |

Le due varianti condividono lo stesso identificativo applicazione Android. Non sono due applicazioni con archivi dati separati.

Prima di passare da una variante installata con una chiave di firma diversa all'altra, è consigliabile esportare un backup e verificare la procedura di ripristino.

## Dati e backup

Le note vengono conservate nell'area privata dell'app sul dispositivo. L'archivio comprende pagine, tratti, immagini, caselle di testo, PDF allegati e anteprime.

Sono disponibili:

- **Backup locale `.tratto`:** esportabile e ripristinabile.
- **Backup automatico in una cartella:** disponibile nella variante libera.
- **Backup su Google Drive:** disponibile nella variante completa.
- **Collegamento a Google Docs:** disponibile nella variante completa; crea un documento specchio della nota, aggiornato da Virgola in una sola direzione.
- **Ripristino con unione:** progettato per conservare anche le note presenti soltanto sul dispositivo.

Le comunicazioni con servizi esterni sono opzionali e dipendono dalla variante e dalla configurazione dell'utente.

Il riconoscimento Digital Ink di ML Kit viene eseguito sul dispositivo dopo il download del relativo modello.

**Limitazione nota:** il backup su Google Drive non include ancora le lezioni salvate. Per conservarle, utilizzare il backup `.tratto`.

Per maggiori dettagli consulta la [documentazione del backup](docs/backup.md).

## Requisiti

- Android **14 o successivo**.
- Dispositivo Android con architettura **ARM64**.
- Per sfruttare pienamente la scrittura a mano è consigliata una penna attiva compatibile con il dispositivo.
- Per le funzionalità Lezioni attualmente basate sul server è necessario configurare un proprio servizio HTTPS.

L'interfaccia e la documentazione sono attualmente in italiano.

## Struttura del progetto

Il codice principale si trova in `app/src/main/java/it/frumorn/tratto/`. Il package conserva il nome del progetto di origine; l'identificativo dell'applicazione è `it.virgola.app`.

| Cartella | Contenuto |
| --- | --- |
| `editor`, `ink` | Scrittura, pagine, oggetti e lavagna |
| `data`, `backup` | Archivio locale, backup e ripristino |
| `pdf` | Libri, ricerca, collegamenti ed esportazione |
| `calcolo`, `scrittura` | Calcoli a mano e bella scrittura |
| `notarapida`, `ingressi` | Nota rapida e integrazione con le funzioni di sistema |
| `ui` | Schermate e componenti Jetpack Compose |

Le cartelle `app/src/completa` e `app/src/libera` contengono il codice specifico delle due varianti.

## Compilare il progetto

### Ambiente

- JDK 21
- Android SDK con Android Platform 37 e Build Tools 37
- Gradle Wrapper incluso nel repository

Impostare il percorso dell'SDK, se necessario:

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

### Libreria per la voce neurale

La variante completa utilizza sherpa-onnx, incluso nel repository come `app/libs/sherpa-onnx.aar`.

Per maggiori dettagli consulta [docs/LEZIONI.md](docs/LEZIONI.md).

## Documentazione tecnica

- [Modalità Libro: utilizzo e comportamento](docs/LIBRO.md)
- [Guida alla pubblicazione e checklist release](docs/PUBBLICAZIONE.md)
- [Architettura di Libri 2.0](docs/LIBRI-2-0-ARCHITETTURA.md)
- [Backup e ripristino](docs/backup.md)
- [Lezioni e integrazione con il server](docs/LEZIONI.md)
- [Collegamento a Google Docs](docs/google-docs.md)
- [Licenza Allo](docs/OFL-Allo.txt)
- [Licenza Manrope](docs/OFL-Manrope.txt)
- [Font Hershey](docs/Hershey-fonts.txt)

## Origini e licenza

Virgola è un progetto derivato dal lavoro open source **[Tratto](https://github.com/Frumorn12/tratto)**.

La base di partenza, le librerie e i contributi originari restano riconosciuti ai rispettivi autori. Il codice e le funzionalità si sono evoluti e continuano a evolversi in questa repository.

Il progetto è distribuito secondo la licenza [MIT](LICENSE). Le dipendenze e le risorse di terze parti mantengono le rispettive licenze, indicate nella documentazione e nei relativi progetti.
