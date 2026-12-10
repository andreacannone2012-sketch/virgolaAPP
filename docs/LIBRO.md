# Modalita' libro (fasi 1 e 2)

Menu «Altro» di una nota da PDF › **Leggi come libro** (di nuovo: «Esci dalla modalita' libro»).

## Cosa fa
- **Pagina singola o doppia**: il layout automatico usa la doppia pagina in orizzontale e la singola in verticale. Il pulsante nella barra permette di fissare singola o doppia per quel PDF; la scelta manuale viene ricordata anche dopo la rotazione.
- **Sfogliare**: frecce e cursore in basso; nella doppia pagina si avanza o arretra di due pagine. Con due dita si ingrandisce mantenendo sincronizzate le due pagine.
- **Scrivere e sottolineare**: gli strumenti di scrittura si usano direttamente sulla pagina.
- **Mano / Link**: trascina per spostare la pagina senza scrivere o cancellare; un tocco su un collegamento PDF incorporato lo segue. I link web chiedono conferma prima di aprire il browser. Sono riconosciuti i link inseriti come annotazioni nel PDF; URL stampati come semplice testo e codici QR non sono ancora attivi.
- **Miniature**: copertine e miniature di pagina sono memorizzate in WebP sul dispositivo. Per il PDF viene rasterizzata direttamente la pagina corretta e poi vengono sovrapposti tratti, immagini e testo: la miniatura non dipende dalla cache asincrona del lettore.
- **Appunti**: la nota «Appunti di <libro>» viene creata solo quando si sceglie esplicitamente «Crea gli appunti»; le aperture successive riutilizzano quella collegata.
  Il collegamento sta nell'indice: `NotaInfo.appuntiId` sul libro e `NotaInfo.libroId` sugli appunti (campi opzionali, i vecchi indici si leggono).

## Come e' fatto
- `FoglioView.soloPagina` (`mostraSoloPagina` / `mostraTuttePagine`): la vista mostra una sola pagina, scorre solo dentro di lei e ignora i tocchi sulle altre.
- `LettoreLibro`: confine della funzionalità Libri; possiede stato di navigazione, scelta del layout e ciclo di vita delle superfici.
- `StatoLettoreLibro`: pagina, segnalibri, numerazione stampata e preferenza singola/doppia, persistiti per PDF.
- `SuperficiLibro`: renderer PDF e viste secondarie per pagina destra e appunti; collega zoom e scorrimento soltanto in doppia pagina.
- `SessioneEditor`: conserva il documento annotabile e delega al lettore l'apertura, il layout e la chiusura.
- `LibroUi`: presenta una o due pagine; la vista principale resta nello stesso punto dell'albero Compose.

## Appunti sopra la pagina (fase 3)
- Su ogni pagina del libro c'e' una linguetta in basso, nell'angolo esterno: **«Appunti p. N»**, con un pallino se in quella pagina hai gia' scritto.
  Premendola il foglio di appunti si apre **sopra** la pagina e la copre (opaco, della stessa misura); la linguetta diventa **«Libro p. N»** e lo richiude.
- Girando pagina i fogli si richiudono. Annulla e ripeti agiscono sul documento in cui hai scritto per ultimo (libro o appunti).
- **Riferimenti nei due sensi**: nel menu del libro «Apri gli appunti»; nel menu degli appunti «Vai al libro (pag. N)», che apre il libro gia' in modalita' libro su quella pagina.
- Gli appunti sono una nota normale («Appunti di ...»): si aprono, si cercano, si esportano e finiscono nel backup come ogni altra.

## Esportare (fase 4)
Menu «Altro» › **Esporta con appunti a lato (PDF)**: un foglio per ogni pagina che ha appunti, con il libro a sinistra e gli appunti a destra.
Le pagine sono immagini (come le anteprime): il file pesa di piu' di un PDF normale, per questo si esportano solo le pagine con appunti.

## Schermo intero
In modalita' libro le barre di sistema si nascondono (si riaffacciano scorrendo dal bordo); la barra per sfogliare e' una pillola sopra la barra di navigazione.

## Limiti attuali
- Oggetti, caselle di testo, lazo, trascrizione automatica e calcoli agiscono sulla pagina/superficie attualmente mostrata.
- Girare pagina: frecce, cursore oppure scorrimento orizzontale con il dito quando la pagina e' interamente visibile.

## Libri sempre libri (fase 5)
- Ogni PDF importato si apre **direttamente in modalita' libro**, ripartendo dall'ultima pagina letta. In libreria porta l'etichetta «Libro».
- Se un PDF lo vuoi come foglio normale: menu «Altro» › «Esci dalla modalita' libro». La scelta resta per quella nota («Leggi come libro» la riattiva).
- Il layout segue l'orientamento se non è stata scelta una modalità manuale. La preferenza singola/doppia viene salvata separatamente per ogni PDF.

## Muoversi nel libro (fase 6)
Barra in basso: **elenco** (pagine, indice, segnalibri, segni), **segnalibro**, frecce, cursore, **numero di pagina** (toccandolo si apre «Vai a pagina»).
- **Segnalibri**: l'icona nella barra segna la pagina mostrata; si tolgono dall'icona o dalla scheda «Segnalibri».
- **Indice**: letto dai capitoli incorporati nel PDF (`IndicePdf`, con PDFBox, fuori dal thread principale). Se il PDF non ne ha, la scheda lo dice.
- **Pagine**: tutte in miniatura, con la stella sulle pagine segnate.
- **Segni**: le pagine su cui hai evidenziato, scritto o preso appunti, con i conteggi.
- **Vai a pagina**: si scrive il numero *stampato*. Se non coincide con quello del PDF (copertine, introduzione), nello stesso dialogo si scrive il numero stampato sulla pagina che stai guardando: da li' in poi barra, elenchi e «Vai a pagina» usano i numeri stampati (la barra mostra anche quello del PDF).
- **Girare col dito**: scorrimento orizzontale con un dito quando la pagina sta tutta nel pannello. Non toglie niente a penna e zoom; non vale se «Disegna con il dito» e' attivo.
- Segnalibri, scarto dei numeri e ultima pagina letta stanno nelle preferenze dell'app (per libro): per ora **non** finiscono nel backup delle note.
