package it.frumorn.tratto.editor

import androidx.ink.strokes.Stroke
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Oggetto
import it.frumorn.tratto.data.Pagina
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.data.Testo
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.ink.Pennelli
import java.util.concurrent.atomic.AtomicLong

/**
 * Una pagina aperta nell'editor: i tratti salvati piu' la loro geometria di Ink, calcolata una volta,
 * e gli oggetti (immagini e caselle di testo) che stanno sotto i tratti.
 */
class PaginaViva(var pagina: Pagina) {
    val tratti = ArrayList<Tratto>()
    /** Nell'ordine di disegno: il primo sta sotto. */
    val oggetti = ArrayList<Oggetto>()
    private val strokes = HashMap<Long, Stroke>()
    private val scatole = HashMap<Long, FloatArray>()
    /** Limiti di tutti i tratti, aggiornati a ogni aggiunta in coda e rifatti dopo una rimozione. */
    private var limitiTratti: FloatArray? = null
    private var limitiPronti = false
    @Volatile var caricata = false
    var sporca = false
    /** Gli oggetti vanno salvati (sono in un file a parte, i tratti non si riscrivono per questo). */
    var oggettiSporchi = false
    /** Cresce a ogni modifica: chi disegna la pagina sa quando rifare la cache. */
    var versione = 0
        private set
    /**
     * Cresce a ogni modifica che non sia un semplice tratto aggiunto in coda (rimozioni, inserimenti nel mezzo,
     * evidenziatori, oggetti): finche' non cambia, la cache grafica aggiunge i tratti nuovi senza rifare tutta la pagina.
     */
    var struttura = 0
        private set

    fun stroke(t: Tratto): Stroke? = strokes.getOrPut(t.id) { Pennelli.stroke(t) ?: return null }

    /** Riquadro [minX, minY, maxX, maxY] del tratto, allargato di mezzo spessore. */
    fun scatola(t: Tratto): FloatArray = scatole.getOrPut(t.id) {
        var a = Float.MAX_VALUE; var b = Float.MAX_VALUE; var c = -Float.MAX_VALUE; var d = -Float.MAX_VALUE
        val p = t.punti
        for (i in 0 until t.quanti) {
            val x = p[i * Tratto.CAMPI]; val y = p[i * Tratto.CAMPI + 1]
            if (x < a) a = x; if (y < b) b = y; if (x > c) c = x; if (y > d) d = y
        }
        val m = t.spessore * 1.6f
        floatArrayOf(a - m, b - m, c + m, d + m)
    }

    /** Riusa la geometria gia' calcolata da Ink per un tratto appena disegnato. */
    fun precarica(id: Long, s: Stroke) { strokes[id] = s }

    /** Calcola in anticipo la geometria di tutti i tratti (serve solo a chi la usa subito tutta). */
    fun preparaGeometria() {
        for (t in tratti) stroke(t)
    }

    /** I limiti di tutti i tratti ([minX, minY, maxX, maxY]), o null se non ce ne sono. */
    fun limitiTratti(): FloatArray? = synchronized(this) {
        if (!limitiPronti) {
            var a = Float.MAX_VALUE; var b = Float.MAX_VALUE
            var c = -Float.MAX_VALUE; var d = -Float.MAX_VALUE
            for (t in tratti) {
                val s = scatola(t)
                if (s[0] < a) a = s[0]; if (s[1] < b) b = s[1]
                if (s[2] > c) c = s[2]; if (s[3] > d) d = s[3]
            }
            limitiTratti = if (a > c || b > d) null else floatArrayOf(a, b, c, d)
            limitiPronti = true
        }
        return limitiTratti
    }

    /** Da chiamare quando l'elenco dei tratti viene cambiato fuori da [aggiungi] e [rimuovi]. */
    fun invalidaLimiti() {
        synchronized(this) { limitiPronti = false; limitiTratti = null }
    }

    fun aggiungi(t: Tratto, indice: Int = tratti.size, stroke: Stroke? = null) {
        val inCoda = indice >= tratti.size
        tratti.add(indice.coerceIn(0, tratti.size), t)
        if (stroke != null) strokes[t.id] = stroke
        if (limitiPronti) {
            val s = scatola(t)
            val l = limitiTratti
            if (l == null) {
                limitiTratti = s.copyOf()
            } else {
                if (s[0] < l[0]) l[0] = s[0]; if (s[1] < l[1]) l[1] = s[1]
                if (s[2] > l[2]) l[2] = s[2]; if (s[3] > l[3]) l[3] = s[3]
            }
        }
        modificata(strutturale = !inCoda || t.penna == it.frumorn.tratto.data.Penna.EVIDENZIATORE)
    }

    fun rimuovi(t: Tratto): Int {
        val i = tratti.indexOfFirst { it.id == t.id }
        if (i >= 0) {
            tratti.removeAt(i)
            strokes.remove(t.id)
            scatole.remove(t.id)
            invalidaLimiti()
            modificata(strutturale = true)
        }
        return i
    }

    fun indiceOggetto(id: String): Int = oggetti.indexOfFirst { it.id == id }

    fun oggetto(id: String): Oggetto? = oggetti.find { it.id == id }

    fun aggiungiOggetto(o: Oggetto, indice: Int = oggetti.size) {
        oggetti.add(indice.coerceIn(0, oggetti.size), o)
        oggettiModificati()
    }

    fun rimuoviOggetto(id: String): Int {
        val i = indiceOggetto(id)
        if (i >= 0) {
            oggetti.removeAt(i)
            oggettiModificati()
        }
        return i
    }

    private fun modificata(strutturale: Boolean) {
        sporca = true
        versione++
        if (strutturale) struttura++
    }

    private fun oggettiModificati() {
        oggettiSporchi = true
        versione++
        struttura++
    }
}

/**
 * Una modifica annullabile: su una pagina si tolgono dei tratti e se ne aggiungono altri; lo stesso
 * per gli oggetti, con la loro posizione nell'ordine di disegno. Un oggetto spostato o cambiato e' tolto
 * e rimesso con lo stesso id, di solito allo stesso posto.
 */
class Modifica(
    val pagina: PaginaViva,
    val tolti: List<Pair<Int, Tratto>>,
    val aggiunti: List<Tratto>,
    val oggettiTolti: List<Pair<Int, Oggetto>> = emptyList(),
    /** Oggetti da inserire, con il posto (nell'elenco finale) in cui vanno. */
    val oggettiAggiunti: List<Pair<Int, Oggetto>> = emptyList(),
) {
    val vuota: Boolean get() = tolti.isEmpty() && aggiunti.isEmpty() && oggettiTolti.isEmpty() && oggettiAggiunti.isEmpty()
}

/** Aggiunta o rimozione di una pagina intera. */
class ModificaPagine(val indice: Int, val pagina: PaginaViva, val aggiunta: Boolean)

/** La nota aperta nell'editor, con la cronologia per annullare e ripetere. */
class Documento(private val archivio: Archivio, info: NotaInfo) {
    var info: NotaInfo = info
        private set
    val pagine = ArrayList<PaginaViva>()
    private val indietro = ArrayDeque<Any>()
    private val avanti = ArrayDeque<Any>()
    private val prossimoId = AtomicLong(System.currentTimeMillis() * 1000)
    var pagineSporche = false
        private set

    /** Chiamato quando cambia la possibilita' di annullare/ripetere o l'elenco delle pagine. */
    var alCambio: (() -> Unit)? = null

    val puoAnnullare get() = indietro.isNotEmpty()
    val puoRipetere get() = avanti.isNotEmpty()

    /** Legge l'elenco delle pagine (veloce). I tratti si caricano con [caricaTratti]. */
    fun apri() {
        pagine.clear()
        archivio.pagine(info.id).forEach { pagine += PaginaViva(it) }
        if (pagine.isEmpty()) {
            pagine += PaginaViva(Pagina(Archivio.nuovoId(), info.sfondo))
            pagineSporche = true
        }
    }

    /** Carica tratti e oggetti della pagina (se non l'ha gia' fatto). */
    fun caricaTratti(p: PaginaViva) {
        if (p.caricata) return
        val letti = archivio.tratti(info.id, p.pagina.id)
        val oggetti = archivio.oggetti(info.id, p.pagina.id)
        synchronized(p) {
            p.tratti.clear()
            p.tratti.addAll(letti)
            p.oggetti.clear()
            p.oggetti.addAll(oggetti)
            letti.maxOfOrNull { it.id }?.let { max -> prossimoId.updateAndGet { maxOf(it, max + 1) } }
            // La geometria di Ink si prepara alla prima visualizzazione, tratto per tratto: aprire
            // una lavagna molto grande non deve bloccare il caricamento di tutti i tratti fuori vista.
            p.invalidaLimiti()
            p.caricata = true
        }
    }

    fun nuovoIdTratto(): Long = prossimoId.incrementAndGet()

    /** File di un'immagine della nota (percorso relativo salvato nell'oggetto). */
    fun fileImmagine(file: String) = archivio.fileImmagine(info.id, file)

    /** Salva nella nota un'immagine nuova: vedi [Archivio.salvaImmagine]. Da chiamare fuori dal thread principale. */
    fun salvaImmagine(estensione: String, scrivi: (java.io.OutputStream) -> Unit): String = archivio.salvaImmagine(info.id, estensione, scrivi)

    fun esegui(m: Modifica) {
        applica(m, inverso = false)
        indietro.addLast(m)
        if (indietro.size > 200) indietro.removeFirst()
        avanti.clear()
        alCambio?.invoke()
    }

    /** Registra una modifica gia' applicata a mano (gomma e lazo lavorano dal vivo). */
    fun registra(m: Modifica) {
        if (m.vuota) return
        indietro.addLast(m)
        if (indietro.size > 200) indietro.removeFirst()
        avanti.clear()
        alCambio?.invoke()
    }

    fun annulla(): PaginaViva? {
        val m = indietro.removeLastOrNull() ?: return null
        avanti.addLast(m)
        val p = when (m) {
            is Modifica -> { applica(m, inverso = true); m.pagina }
            is ModificaPagine -> { applicaPagine(m, inverso = true); null }
            else -> null
        }
        alCambio?.invoke()
        return p
    }

    fun ripeti(): PaginaViva? {
        val m = avanti.removeLastOrNull() ?: return null
        indietro.addLast(m)
        val p = when (m) {
            is Modifica -> { applica(m, inverso = false); m.pagina }
            is ModificaPagine -> { applicaPagine(m, inverso = false); null }
            else -> null
        }
        alCambio?.invoke()
        return p
    }

    private fun applica(m: Modifica, inverso: Boolean) {
        val p = m.pagina
        synchronized(p) {
            if (!inverso) {
                m.tolti.forEach { (_, t) -> p.rimuovi(t) }
                m.aggiunti.forEach { p.aggiungi(it) }
                m.oggettiTolti.forEach { (_, o) -> p.rimuoviOggetto(o.id) }
                m.oggettiAggiunti.sortedBy { it.first }.forEach { (i, o) -> p.aggiungiOggetto(o, i) }
            } else {
                m.aggiunti.forEach { p.rimuovi(it) }
                m.tolti.sortedBy { it.first }.forEach { (i, t) -> p.aggiungi(t, i) }
                m.oggettiAggiunti.forEach { (_, o) -> p.rimuoviOggetto(o.id) }
                m.oggettiTolti.sortedBy { it.first }.forEach { (i, o) -> p.aggiungiOggetto(o, i) }
            }
        }
    }

    fun aggiungiPagina(dopo: Int = pagine.lastIndex, sfondo: Sfondo? = null): PaginaViva {
        val base = pagine.getOrNull(dopo)?.pagina
        val nuova = PaginaViva(Pagina(Archivio.nuovoId(), sfondo ?: base?.sfondo ?: info.sfondo)).apply { caricata = true }
        val m = ModificaPagine(dopo + 1, nuova, aggiunta = true)
        applicaPagine(m, inverso = false)
        indietro.addLast(m)
        avanti.clear()
        alCambio?.invoke()
        return nuova
    }

    fun eliminaPagina(indice: Int) {
        if (pagine.size <= 1) return
        // Il salvataggio cancella i file delle pagine tolte: il contenuto deve restare in memoria per "annulla".
        caricaTratti(pagine[indice])
        val m = ModificaPagine(indice, pagine[indice], aggiunta = false)
        applicaPagine(m, inverso = false)
        indietro.addLast(m)
        avanti.clear()
        alCambio?.invoke()
    }

    fun cambiaSfondo(indice: Int, sfondo: Sfondo) {
        val p = pagine.getOrNull(indice) ?: return
        p.pagina = p.pagina.copy(sfondo = sfondo)
        pagineSporche = true
        alCambio?.invoke()
    }

    /** Stesso sfondo su tutte le pagine; quelle che mostrano una pagina di PDF restano com'erano. */
    fun cambiaSfondoTutte(sfondo: Sfondo) {
        var cambiato = false
        for (p in pagine) if (p.pagina.pdfPagina < 0 && p.pagina.sfondo != sfondo) { p.pagina = p.pagina.copy(sfondo = sfondo); cambiato = true }
        if (!cambiato) return
        pagineSporche = true
        alCambio?.invoke()
    }

    fun cambiaColore(indice: Int, colore: Int) {
        val p = pagine.getOrNull(indice) ?: return
        p.pagina = p.pagina.copy(colore = colore)
        pagineSporche = true
        alCambio?.invoke()
    }

    /** Copia la pagina [indice] subito dopo di se' (tratti e oggetti compresi). Si annulla come l'aggiunta di una pagina. */
    fun duplicaPagina(indice: Int): PaginaViva? {
        val src = pagine.getOrNull(indice) ?: return null
        caricaTratti(src)
        val nuova = PaginaViva(src.pagina.copy(id = Archivio.nuovoId())).apply { caricata = true }
        synchronized(src) {
            for (t in src.tratti) nuova.tratti += Tratto(t.id, t.penna, t.colore, t.spessore, t.punti.copyOf())
            nuova.oggetti.addAll(src.oggetti)
        }
        nuova.invalidaLimiti()
        nuova.sporca = true
        nuova.oggettiSporchi = true
        val m = ModificaPagine(indice + 1, nuova, aggiunta = true)
        applicaPagine(m, inverso = false)
        indietro.addLast(m)
        avanti.clear()
        alCambio?.invoke()
        return nuova
    }

    /** Sposta la pagina [da] nella posizione [a]. La cronologia dell'annulla si azzera: ricorda le pagine per posizione. */
    fun spostaPagina(da: Int, a: Int) {
        if (da !in pagine.indices || a !in pagine.indices || da == a) return
        pagine.add(a, pagine.removeAt(da))
        pagineSporche = true
        indietro.clear(); avanti.clear()
        alCambio?.invoke()
    }

    private fun applicaPagine(m: ModificaPagine, inverso: Boolean) {
        val aggiungi = m.aggiunta != inverso
        if (aggiungi) {
            // La pagina puo' tornare dopo che i suoi file sono stati cancellati: vanno riscritti.
            synchronized(m.pagina) {
                m.pagina.sporca = true
                m.pagina.oggettiSporchi = true
            }
            pagine.add(m.indice.coerceIn(0, pagine.size), m.pagina)
        } else {
            pagine.remove(m.pagina)
        }
        pagineSporche = true
    }

    val modificato: Boolean get() = pagineSporche || pagine.any { it.sporca || it.oggettiSporchi }

    /**
     * Il testo delle caselle di testo della nota aperta (anche non ancora salvate), come
     * [Archivio.testoNota]: pagina per pagina, caselle separate da una riga vuota.
     */
    fun testoCaselle(): String = pagine
        .flatMap { p -> synchronized(p) { p.oggetti.filterIsInstance<Testo>() } }
        .map { it.contenuto.testoSemplice.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")

    /** Salva su disco le pagine cambiate. Da chiamare fuori dal thread principale. */
    fun salva() {
        // Tutto il salvataggio tiene il lock dell'archivio: un ripristino di backup non puo' scambiare
        // la cartella tra la scrittura dei tratti e l'aggiornamento dell'indice (i blocchi sono rientranti).
        synchronized(archivio) {
            salvaBloccato()
        }
    }

    private fun salvaBloccato() {
        // Una pagina si segna "pulita" solo se la scrittura riesce: se fallisce (disco pieno...) resta da salvare
        // e il prossimo tentativo la riscrive. L'errore si rilancia alla fine, dopo aver provato tutto il resto.
        var errore: Exception? = null
        for (p in pagine.filter { it.sporca }) {
            val copia = synchronized(p) { p.sporca = false; ArrayList(p.tratti) }
            try { archivio.salvaTratti(info.id, p.pagina.id, copia) } catch (e: Exception) { p.sporca = true; errore = e }
        }
        for (p in pagine.filter { it.oggettiSporchi }) {
            val copia = synchronized(p) { p.oggettiSporchi = false; ArrayList(p.oggetti) }
            try { archivio.salvaOggetti(info.id, p.pagina.id, copia) } catch (e: Exception) { p.oggettiSporchi = true; errore = e }
        }
        if (pagineSporche) {
            try {
                val elenco = pagine.map { it.pagina }
                archivio.salvaPagine(info.id, elenco)
                // I file delle pagine tolte si cancellano solo se tutto il resto e' stato scritto.
                if (errore == null) archivio.pagineOrfane(info.id, elenco.map { it.id }.toSet())
                pagineSporche = false
            } catch (e: Exception) { errore = e }
        }
        errore?.let { throw it }
    }
}
