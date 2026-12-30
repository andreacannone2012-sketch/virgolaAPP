package it.frumorn.tratto.lezione

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.SuperscriptSpan
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.Cartella
import it.frumorn.tratto.data.Foglio
import it.frumorn.tratto.data.Frammento
import it.frumorn.tratto.data.Immagine
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Oggetto
import it.frumorn.tratto.data.Paragrafo
import it.frumorn.tratto.data.Pagina
import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.data.StileParagrafo
import it.frumorn.tratto.data.Testo
import it.frumorn.tratto.data.TestoRicco
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.data.UNITA_PER_PUNTO
import it.frumorn.tratto.data.scriviAtomico
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Mette una lezione in un notebook, su pagine A4 di una nota nuova. Ogni blocco viene disegnato come sulla
 * lavagna (caratteri a mano, riquadri, mappe) e resta un'immagine; sopra si puo' scrivere e disegnare con la penna.
 */
object LezioneInNota {
    private const val SCALA = 1.6f           // pixel per unita' di pagina
    private const val MARGINE = 70f
    private const val SPAZIO = 14f           // aria tra due blocchi
    private const val LARGHEZZA_UTILE = Foglio.LARGHEZZA - 2 * MARGINE
    private const val ALTEZZA_UTILE = Foglio.ALTEZZA - 2 * MARGINE

    private const val INCHIOSTRO = 0xFF26231B.toInt()
    private const val ACCENTO = INCHIOSTRO
    private const val VERDE = INCHIOSTRO
    private const val EVIDENZIATORE = 0xFFFFE08A.toInt()
    private const val SFONDO_SCHEDA = 0x18FFCA26

    /** Un pezzo di lavagna gia' misurato: si disegna a partire da y, nelle coordinate della pagina. */
    private class Pezzo(val altezza: Float, val disegna: (Canvas, Float) -> Unit)

    /** Un blocco piu' alto di una pagina si rimpicciolisce quanto basta per non essere tagliato. */
    private fun Pezzo.adatta(maxAltezza: Float = ALTEZZA_UTILE): Pezzo = if (altezza <= maxAltezza) this else {
        val k = maxAltezza / altezza
        Pezzo(maxAltezza) { c, y ->
            c.save()
            c.translate(MARGINE * (1f - k), 0f)
            c.scale(k, k)
            disegna(c, y / k)
            c.restore()
        }
    }

    private class Posto(val passo: Int, val e: Elem, val y: Float, val blocco: Int = 0)

    private sealed class Elem(val altezza: Float) {
        class Disegno(val pezzo: Pezzo) : Elem(pezzo.altezza)
    }

    /** Crea una lavagna infinita con la lezione (testi modificabili e tratti vettoriali) e la restituisce. */
    fun crea(@Suppress("UNUSED_PARAMETER") contesto: Context, archivio: Archivio, l: Lezione, cartellaId: String?): NotaInfo {
        archivio.caricaIndice()
        val info = archivio.nuovaNota(Sfondo.PUNTINI, cartellaId, l.titolo, lavagna = true)
        val pagina = archivio.pagine(info.id).firstOrNull() ?: return info
        val x = 80f; val y = 80f; val larghezza = 760f
        val (oggetti, voci) = oggettiDellaLezione(l, x, y, larghezza, pagina.id)
        val (tratti, ids) = trattiDaAnnotazioni(l.annotazioni, voci, 1L)
        archivio.salvaOggetti(info.id, pagina.id, oggetti)
        archivio.salvaTratti(info.id, pagina.id, tratti)
        aggiungiLayout(archivio, info.id, voci)
        val mappa = JSONObject().put(l.id, JSONArray(ids))
        scriviMappa(archivio, info.id, mappa)
        return info
    }

    /**
     * Aggiunge la lezione a una lavagna infinita gia' creata: testi e tratti diventano parte della
     * sua unica tela, in basso sotto il contenuto che c'e' gia'.
     */
    fun aggiungiALavagna(@Suppress("UNUSED_PARAMETER") contesto: Context, archivio: Archivio, l: Lezione, notaId: String) {
        archivio.caricaIndice()
        val pagina = archivio.pagine(notaId).firstOrNull() ?: throw IllegalStateException("La lavagna non c'e' piu'.")
        val oggetti = archivio.oggetti(notaId, pagina.id).toMutableList()
        val tratti = archivio.tratti(notaId, pagina.id)
        var basso = 0f
        for (o in oggetti) {
            val h = when (o) {
                is Immagine -> o.y + o.altezza
                is Testo -> o.y + altezzaStimata(o.contenuto, o.larghezza)
                else -> o.y + 80f
            }
            if (h > basso) basso = h
        }
        for (t in tratti) {
            val p = t.punti
            for (i in 0 until t.quanti) {
                val y = p[i * Tratto.CAMPI + 1] + t.spessore
                if (y > basso) basso = y
            }
        }
        val baseY = if (oggetti.isEmpty() && tratti.isEmpty()) 80f else basso + 140f
        val (nuoviOggetti, voci) = oggettiDellaLezione(l, 80f, baseY, 760f, pagina.id)
        val idsEsistenti = if (tratti.isEmpty()) 0L else tratti.maxOf { it.id }.coerceAtMost(ID_MAX_ANNOTAZIONE - 1)
        val (nuoviTratti, ids) = trattiDaAnnotazioni(l.annotazioni, voci, idsEsistenti + 1)
        oggetti += nuoviOggetti
        tratti += nuoviTratti
        archivio.salvaOggetti(notaId, pagina.id, oggetti)
        archivio.salvaTratti(notaId, pagina.id, tratti)
        aggiungiLayout(archivio, notaId, voci)
        val mappa = leggiMappa(archivio, notaId)
        val vecchi = mappa.optJSONArray(l.id)
        val uniti = ArrayList<Long>()
        if (vecchi != null) for (i in 0 until vecchi.length()) uniti += vecchi.optLong(i)
        uniti += ids
        mappa.put(l.id, JSONArray(uniti))
        scriviMappa(archivio, notaId, mappa)
    }

    /** I tratti della lezione hanno id piccoli; quelli scritti nell'editor ne hanno di enormi (data * 1000). */
    private const val ID_MAX_ANNOTAZIONE = 1_000_000L
    private const val COLONNA = 760f

    private fun paragrafiDi(b: Blocco): List<Paragrafo> {
        val out = ArrayList<Paragrafo>()
        fun p(testo: String, stile: StileParagrafo = StileParagrafo.NORMALE) {
            if (testo.isBlank()) return
            out += Paragrafo(listOf(Frammento(testo)), stile)
        }
        when (b.tipo) {
            "title" -> p(b.testo, StileParagrafo.TITOLO)
            "def" -> {
                p(b.testo, StileParagrafo.INTESTAZIONE1)
                b.corpo?.let { p(it) }
                b.esempio?.let { p("Esempio: $it", StileParagrafo.SOTTOTITOLO) }
            }
            "ex" -> p("Esempio: ${b.corpo.orEmpty()}", StileParagrafo.SOTTOTITOLO)
            "list" -> {
                p(b.testo, StileParagrafo.INTESTAZIONE2)
                b.voci.forEach { p("• $it") }
            }
            "map" -> {
                p(b.testo, StileParagrafo.INTESTAZIONE2)
                fun nodo(n: NodoMappa, livello: Int) {
                    val legame = if (n.legame.isNotBlank()) "${n.legame}: " else ""
                    p("  ".repeat(livello) + legame + n.testo)
                    n.figli.forEach { nodo(it, livello + 1) }
                }
                b.nodi.forEach { nodo(it, 0) }
            }
            "box", "hl" -> {
                p(b.testo, StileParagrafo.INTESTAZIONE3)
                b.nota?.takeIf { it.isNotBlank() }?.let { p("← $it", StileParagrafo.SOTTOTITOLO) }
            }
            "small" -> p(b.testo, StileParagrafo.SOTTOTITOLO)
            else -> {
                p(b.testo)
                b.nota?.takeIf { it.isNotBlank() }?.let { p("← $it", StileParagrafo.SOTTOTITOLO) }
            }
        }
        if (out.isEmpty()) out += Paragrafo()
        return out
    }

    private fun altezzaStimata(t: TestoRicco, larghezza: Float): Float {
        var h = 0f
        for (p in t.paragrafi) {
            val punti = p.stile.punti
            val altRiga = punti * UNITA_PER_PUNTO * 1.32f
            val perRiga = (larghezza / (punti * UNITA_PER_PUNTO * 0.52f)).coerceAtLeast(8f)
            val righe = max(1, ceil(p.testo.length / perRiga).toInt()) + p.testo.count { it == '\n' }
            h += righe * altRiga + (p.stile.prima + p.stile.dopo) * UNITA_PER_PUNTO
        }
        return h.coerceAtLeast(32f)
    }

    /** Un testo per blocco, piu' le voci di layout che dicono dove sta ogni blocco nella lavagna. */
    private fun oggettiDellaLezione(l: Lezione, x: Float, yIniziale: Float, larghezza: Float, pagina: String): Pair<List<Testo>, List<JSONObject>> {
        val oggetti = ArrayList<Testo>()
        val voci = ArrayList<JSONObject>()
        var y = yIniziale
        var nb = 0
        for (p in l.passi) for (b in p.blocchi) {
            val contenuto = TestoRicco(paragrafiDi(b))
            val h = altezzaStimata(contenuto, larghezza)
            oggetti += Testo(Archivio.nuovoId(), x, y, larghezza, contenuto)
            voci += JSONObject().put("lezione", l.id).put("pagina", pagina).put("blocco", nb)
                .put("y", y.toDouble()).put("h", h.toDouble()).put("x", x.toDouble())
                .put("larghezza", larghezza.toDouble()).put("assoluta", true)
            y += h + 36f
            nb++
        }
        // Segno di riferimento per i tratti liberi: l'angolo in alto a sinistra della lavagna della lezione.
        voci += JSONObject().put("lezione", l.id).put("pagina", pagina).put("blocco", -1)
            .put("y", yIniziale.toDouble()).put("h", 0.0).put("x", x.toDouble())
            .put("larghezza", larghezza.toDouble()).put("assoluta", true)
        return oggetti to voci
    }

    private fun trattiDaAnnotazioni(ann: List<Annotazione>, voci: List<JSONObject>, primoId: Long): Pair<List<Tratto>, List<Long>> {
        val perBlocco = voci.filter { it.optInt("blocco", -1) >= 0 }.associateBy { it.optInt("blocco", -1) }
        val riferimento = voci.firstOrNull { it.optInt("blocco", -1) < 0 }
        val baseX = riferimento?.optDouble("x", 80.0)?.toFloat() ?: 80f
        val baseY = riferimento?.optDouble("y", 80.0)?.toFloat() ?: 80f
        val tratti = ArrayList<Tratto>()
        val ids = ArrayList<Long>()
        var id = primoId
        for (a in ann) {
            val n = a.punti.size / 2
            if (n < 1) continue
            if (!a.libera && a.blocco !in perBlocco) continue
            val pt = FloatArray(n * Tratto.CAMPI)
            for (i in 0 until n) {
                val px = a.punti[2 * i]
                val py = a.punti[2 * i + 1]
                val k = i * Tratto.CAMPI
                if (a.libera) {
                    pt[k] = baseX + px
                    pt[k + 1] = baseY + py
                } else {
                    val v = perBlocco[a.blocco] ?: continue
                    val vx = v.optDouble("x", MARGINE.toDouble()).toFloat()
                    val vy = v.optDouble("y", MARGINE.toDouble()).toFloat()
                    val vw = v.optDouble("larghezza", COLONNA.toDouble()).toFloat().coerceAtLeast(1f)
                    val vh = v.optDouble("h", 1.0).toFloat().coerceAtLeast(1f)
                    pt[k] = vx + px * vw
                    pt[k + 1] = vy + py * vh
                }
                pt[k + 2] = 0.5f
                pt[k + 5] = (i * 8).toFloat()
            }
            tratti += Tratto(id, if (a.evidenziatore) Penna.EVIDENZIATORE else Penna.STILOGRAFICA, a.colore, if (a.evidenziatore) 26f else 3.2f, pt)
            ids += id
            id++
        }
        return tratti to ids
    }

    private fun fileLayout(archivio: Archivio, notaId: String) = java.io.File(archivio.cartellaNota(notaId), "lezione-layout.json")
    private fun fileMappa(archivio: Archivio, notaId: String) = java.io.File(archivio.cartellaNota(notaId), "lezioni-tratti.json")

    private fun leggiMappa(archivio: Archivio, notaId: String): JSONObject {
        val f = fileMappa(archivio, notaId)
        if (!f.isFile) return JSONObject()
        return runCatching { JSONObject(f.readText()) }.getOrElse { JSONObject() }
    }

    private fun scriviMappa(archivio: Archivio, notaId: String, mappa: JSONObject) {
        runCatching { scriviAtomico(fileMappa(archivio, notaId), mappa.toString().toByteArray(Charsets.UTF_8)) }
    }

    private fun aggiungiLayout(archivio: Archivio, notaId: String, voci: List<JSONObject>) {
        val f = fileLayout(archivio, notaId)
        val tutto = if (f.isFile) runCatching { JSONArray(f.readText()) }.getOrElse { JSONArray() } else JSONArray()
        voci.forEach { tutto.put(it) }
        runCatching { scriviAtomico(f, tutto.toString().toByteArray(Charsets.UTF_8)) }
    }

    /**
     * Scrive nella nota [notaId] i tratti di penna della lavagna. Per le lavagne nuove sostituisce solo
     * i tratti della lezione [lezioneId] (vettori), lasciando intatto cio' che hai scritto tu. Per le
     * note A4 delle versioni precedenti usa il vecchio formato a blocchi.
     */
    fun annotaNota(archivio: Archivio, notaId: String, ann: List<Annotazione>, lezioneId: String? = null) {
        val f = fileLayout(archivio, notaId)
        if (!f.exists()) return
        val j = runCatching { JSONArray(f.readText()) }.getOrNull() ?: return
        val tutte = (0 until j.length()).mapNotNull { j.optJSONObject(it) }.filter { it.has("blocco") }
        val dellaLezione = if (lezioneId != null) tutte.filter { it.optString("lezione") == lezioneId } else emptyList()
        if (lezioneId != null && dellaLezione.isNotEmpty() && dellaLezione.any { it.optBoolean("assoluta", false) || it.has("x") }) {
            val pagine = dellaLezione.map { it.getString("pagina") }.distinct()
            val mappa = leggiMappa(archivio, notaId)
            val vecchiIds = HashSet<Long>()
            mappa.optJSONArray(lezioneId)?.let { a -> for (i in 0 until a.length()) vecchiIds += a.optLong(i) }
            var massimo = 0L
            for (pg in pagine) for (t in runCatching { archivio.tratti(notaId, pg) }.getOrDefault(mutableListOf())) {
                if (t.id < ID_MAX_ANNOTAZIONE && t.id > massimo) massimo = t.id
            }
            val (nuovi, ids) = trattiDaAnnotazioni(ann, dellaLezione, massimo + 1)
            val tuttePagine = pagine.distinct()
            val paginaDiDefault = pagine.first()
            val gruppi = nuovi.groupBy { paginaDiDefault }
            for (pg in tuttePagine) {
                val vecchi = runCatching { archivio.tratti(notaId, pg) }.getOrDefault(mutableListOf())
                val tenuti = vecchi.filter { it.id !in vecchiIds }
                val aggiunti = gruppi[pg].orEmpty()
                if (tenuti.size == vecchi.size && aggiunti.isEmpty()) continue
                archivio.salvaTratti(notaId, pg, tenuti + aggiunti)
            }
            mappa.put(lezioneId, JSONArray(ids))
            scriviMappa(archivio, notaId, mappa)
            return
        }
        class Voce(val pagina: String, val y: Float, val h: Float, val blocco: Int)
        val voci = tutte
            .map { Voce(it.getString("pagina"), it.getDouble("y").toFloat(), it.getDouble("h").toFloat(), it.getInt("blocco")) }
        if (voci.isEmpty() && ann.isEmpty()) return
        val perBlocco = voci.groupBy { it.blocco }
        val nuovi = HashMap<String, MutableList<Tratto>>()
        var id = 0L
        for (a in ann) {
            val vs = perBlocco[a.blocco] ?: continue
            val tot = vs.sumOf { it.h.toDouble() }.toFloat().coerceAtLeast(1f)
            val n = a.punti.size / 2
            val y0 = a.punti[1] * tot
            var cum = 0f
            var scelta = vs.last(); var prima = 0f
            for (v in vs) { if (y0 < cum + v.h) { scelta = v; prima = cum; break }; cum += v.h }
            val pt = FloatArray(n * Tratto.CAMPI)
            for (i in 0 until n) {
                val k = i * Tratto.CAMPI
                pt[k] = (MARGINE + a.punti[2 * i] * LARGHEZZA_UTILE).coerceIn(0f, Foglio.LARGHEZZA)
                pt[k + 1] = (scelta.y + a.punti[2 * i + 1] * tot - prima).coerceIn(0f, Foglio.ALTEZZA)
                pt[k + 2] = 0.5f
                pt[k + 5] = (i * 8).toFloat()
            }
            nuovi.getOrPut(scelta.pagina) { ArrayList() } +=
                Tratto(++id, if (a.evidenziatore) Penna.EVIDENZIATORE else Penna.STILOGRAFICA, a.colore, if (a.evidenziatore) 26f else 3.2f, pt)
        }
        for (pg in (voci.map { it.pagina } + nuovi.keys).distinct()) {
            val vecchi = runCatching { archivio.tratti(notaId, pg) }.getOrDefault(mutableListOf())
            val tenuti = vecchi.filter { it.id >= ID_MAX_ANNOTAZIONE }
            if (tenuti.size == vecchi.size && pg !in nuovi) continue
            archivio.salvaTratti(notaId, pg, tenuti + (nuovi[pg] ?: emptyList()))
        }
    }

    /** Scrive la lezione in un PDF A4, con lo stesso aspetto della lavagna (caratteri a mano, mappe, riquadri, annotazioni). */
    fun esportaPdf(contesto: Context, l: Lezione, uscita: OutputStream) {
        val mano = carattere(contesto, "Caveat.ttf", Typeface.create(Typeface.SERIF, Typeface.BOLD))
        val etichette = carattere(contesto, "PatrickHand-Regular.ttf", Typeface.SANS_SERIF)
        val pezzi = ArrayList<Pair<Int, Pezzo>>()
        var indiceBlocco = 0
        for (p in l.passi) for (b in p.blocchi) {
            pezziDi(b, mano, etichette).forEach { pezzi += indiceBlocco to it.adatta() }
            indiceBlocco++
        }
        class PostoPdf(val pagina: Int, val blocco: Int, val y: Float, val h: Float)
        val postiPdf = ArrayList<PostoPdf>()
        val k = 595f / Foglio.LARGHEZZA
        val pdf = PdfDocument()
        var numero = 0
        var pagina: PdfDocument.Page? = null
        var tela: Canvas? = null
        var y = MARGINE
        fun disegnaAnnotazioni(paginaCorrente: Int) {
            val c = tela ?: return
            val perBlocco = postiPdf.filter { it.pagina == paginaCorrente }.groupBy { it.blocco }
            if (perBlocco.isEmpty()) return
            for (a in l.annotazioni) {
                val n = a.punti.size / 2
                if (n < 2) continue
                val path = android.graphics.Path()
                if (a.libera) {
                    // Tratto vettoriale libero sulla lavagna: nel PDF finisce nella prima pagina.
                    if (paginaCorrente != 0) continue
                    val kx = LARGHEZZA_UTILE / COLONNA
                    for (i in 0 until n) {
                        val x = MARGINE + a.punti[2 * i] * kx
                        val yy = MARGINE + a.punti[2 * i + 1] * kx
                        if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
                    }
                } else {
                val vs = perBlocco[a.blocco] ?: continue
                val tot = vs.sumOf { it.h.toDouble() }.toFloat().coerceAtLeast(1f)
                val y0 = a.punti[1] * tot
                var cum = 0f
                var scelta = vs.last(); var prima = 0f
                for (v in vs) { if (y0 < cum + v.h) { scelta = v; prima = cum; break }; cum += v.h }
                for (i in 0 until n) {
                    val x = MARGINE + a.punti[2 * i] * LARGHEZZA_UTILE
                    val yy = scelta.y + a.punti[2 * i + 1] * tot - prima
                    if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
                }
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = a.colore
                    alpha = if (a.evidenziatore) 102 else 255
                    strokeWidth = if (a.evidenziatore) 26f else 3.2f
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                c.drawPath(path, paint)
            }
        }
        fun nuova() {
            tela?.let { disegnaAnnotazioni(numero) }
            pagina?.let { pdf.finishPage(it) }
            numero++
            val p = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, numero).create())
            pagina = p
            tela = p.canvas.apply { drawColor(android.graphics.Color.WHITE); scale(k, k) }
            y = MARGINE
        }
        try {
            nuova()
            for ((blocco, pz) in pezzi) {
                if (y + pz.altezza > Foglio.ALTEZZA - MARGINE && y > MARGINE) nuova()
                pz.disegna(tela!!, y)
                postiPdf += PostoPdf(numero, blocco, y, pz.altezza)
                y += pz.altezza + SPAZIO
            }
            tela?.let { disegnaAnnotazioni(numero) }
            pagina?.let { pdf.finishPage(it) }
            pdf.writeTo(uscita)
        } finally {
            pdf.close()
        }
    }

    private fun immagineDi(archivio: Archivio, notaId: String, p: Pezzo, y: Float): Immagine {
        val bmp = Bitmap.createBitmap((Foglio.LARGHEZZA * SCALA).toInt(), (p.altezza * SCALA).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        try {
            p.disegna(Canvas(bmp).apply { scale(SCALA, SCALA) }, 0f)
            val file = archivio.salvaImmagine(notaId) { out -> bmp.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, out) }
            return Immagine(Archivio.nuovoId(), file, 0f, y, Foglio.LARGHEZZA, p.altezza)
        } finally {
            bmp.recycle()
        }
    }

    // ------------------------------------------------------------------ disegni

    /**
     * Ogni blocco finisce nella nota disegnato come sulla lavagna: stessi caratteri a mano (Caveat, Patrick Hand),
     * stessi riquadri, schede ed esempi. Sopra le immagini si scrive e disegna con la penna.
     */
    private fun elementiDi(b: Blocco, mano: Typeface, etichette: Typeface): List<Elem> =
        pezziDi(b, mano, etichette).map { Elem.Disegno(it.adatta()) }

    /** Un notebook nuovo, con la sua copertina come fa la libreria. */
    fun nuovoNotebook(archivio: Archivio, nome: String): Cartella {
        archivio.caricaIndice()
        val c = archivio.nuovaCartella(nome.trim(), 0xFFFFCA26.toInt())
        archivio.nuovaNota(Sfondo.BIANCO, c.id, "Copertina", copertina = true)
        return c
    }

    private fun carattere(c: Context, file: String, ripiego: Typeface): Typeface {
        val presente = runCatching { c.assets.list("fonts")?.contains(file) == true }.getOrDefault(false)
        return if (presente) runCatching { Typeface.createFromAsset(c.assets, "fonts/$file") }.getOrDefault(ripiego) else ripiego
    }

    // ------------------------------------------------------------------ blocchi

    /**
     * Apice vero (piu' piccolo e alzato): nei disegni e nel PDF i caratteri a mano
     * non hanno i numeri in alto, e uscirebbero come segni strani. Regge anche gli esponenti negativi ("10^-3").
     */
    private fun sup(s: String): SpannableStringBuilder {
        val out = SpannableStringBuilder()
        var ultimo = 0
        for (m in Regex("\\^(-?[0-9a-zA-Z]+)").findAll(s)) {
            out.append(s, ultimo, m.range.first)
            val da = out.length
            out.append(m.groupValues[1])
            out.setSpan(SuperscriptSpan(), da, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(RelativeSizeSpan(0.65f), da, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ultimo = m.range.last + 1
        }
        out.append(s, ultimo, s.length)
        return out
    }

    private fun pennello(f: Typeface, dim: Float, colore: Int) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = f; textSize = dim; color = colore }

    private fun layout(t: CharSequence, p: TextPaint, larghezza: Float, allineamento: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, p, max(1f, larghezza).toInt())
            .setAlignment(allineamento).setLineSpacing(0f, 1.05f).build()

    private fun larghezzaMassima(l: StaticLayout): Float {
        var m = 0f
        for (i in 0 until l.lineCount) m = max(m, l.getLineWidth(i))
        return m
    }

    private fun tratto(colore: Int, spessore: Float) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = colore; strokeWidth = spessore; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    private fun testoIn(c: Canvas, l: StaticLayout, x: Float, y: Float) {
        c.save(); c.translate(x, y); l.draw(c); c.restore()
    }

    private fun pezziDi(b: Blocco, mano: Typeface, etichette: Typeface): List<Pezzo> = when (b.tipo) {
        "title" -> {
            val l = layout(sup(b.testo), pennello(mano, 62f, INCHIOSTRO), LARGHEZZA_UTILE)
            listOf(Pezzo(l.height + 22f) { c, y ->
                testoIn(c, l, MARGINE, y)
                c.drawLine(MARGINE, y + l.height + 10f, MARGINE + larghezzaMassima(l), y + l.height + 10f, tratto(ACCENTO, 5f))
            })
        }
        "box" -> {
            // Prima si misura il testo, poi lo si impagina nella sua larghezza esatta: centrarlo in uno spazio largo
            // come la pagina e disegnarlo dal bordo del riquadro lo spingeva fuori, lasciando il riquadro vuoto.
            val testo = sup(b.testo)
            val pen = pennello(etichette, 30f, INCHIOSTRO)
            val larghezzaTesto = ceil(larghezzaMassima(layout(testo, pen, LARGHEZZA_UTILE - 80f))) + 2f
            val l = layout(testo, pen, larghezzaTesto, Layout.Alignment.ALIGN_CENTER)
            val freccia = if (b.freccia) 34f else 0f
            val w = larghezzaTesto + 56f
            val h = l.height + 28f
            listOf(Pezzo(freccia + h) { c, y ->
                val x = (Foglio.LARGHEZZA - w) / 2
                if (b.freccia) {
                    val t = tratto(INCHIOSTRO, 3f); val cx = Foglio.LARGHEZZA / 2
                    c.drawLine(cx, y + 2f, cx, y + 28f, t)
                    c.drawLine(cx - 9f, y + 19f, cx, y + 29f, t); c.drawLine(cx + 9f, y + 19f, cx, y + 29f, t)
                }
                c.drawRoundRect(RectF(x, y + freccia, x + w, y + freccia + h), 16f, 16f, tratto(INCHIOSTRO, 3f))
                testoIn(c, l, x + 28f, y + freccia + 14f)
            })
        }
        "hl" -> {
            val l = layout(sup(b.testo), pennello(mano, 44f, INCHIOSTRO), LARGHEZZA_UTILE - 30f)
            listOf(Pezzo(l.height + 12f) { c, y ->
                val sfondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = EVIDENZIATORE }
                c.drawRoundRect(RectF(MARGINE, y, MARGINE + larghezzaMassima(l) + 30f, y + l.height + 12f), 10f, 10f, sfondo)
                testoIn(c, l, MARGINE + 15f, y + 6f)
            })
        }
        "def" -> listOf(def(b, mano, etichette))
        "ex" -> listOf(esempio(sup(b.corpo.orEmpty()), LARGHEZZA_UTILE, mano, etichette, conCornice = false))
        "list" -> listOf(elenco(b, mano, etichette))
        "map" -> mappaRaggiera(b, mano, etichette)
        else -> { // text e small, con l'etichetta dopo la freccia
            val dim = if (b.tipo == "small") 34f else 44f
            val colore = if (b.colore == "pu") ACCENTO else INCHIOSTRO
            val s = sup(b.testo)
            s.setSpan(ForegroundColorSpan(colore), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            b.nota?.takeIf { it.isNotBlank() }?.let { n ->
                val da = s.length
                s.append("   ←  ").append(sup(n))
                s.setSpan(RelativeSizeSpan(0.62f), da, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(ForegroundColorSpan(INCHIOSTRO), da, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val l = layout(s, pennello(mano, dim, colore), LARGHEZZA_UTILE)
            listOf(Pezzo(l.height + 6f) { c, y -> testoIn(c, l, MARGINE, y) })
        }
    }

    private fun scheda(altezza: Float, disegna: (Canvas, Float, Float) -> Unit): Pezzo = Pezzo(altezza) { c, y ->
        val r = RectF(MARGINE, y, MARGINE + LARGHEZZA_UTILE, y + altezza)
        c.drawRoundRect(r, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SFONDO_SCHEDA })
        c.drawRoundRect(r, 20f, 20f, tratto(INCHIOSTRO, 3.5f))
        disegna(c, MARGINE + 28f, y + 18f)
    }

    private fun def(b: Blocco, mano: Typeface, etichette: Typeface): Pezzo {
        val dentro = LARGHEZZA_UTILE - 56f
        val titolo = layout(sup(b.testo), pennello(mano, 52f, ACCENTO), dentro)
        val corpo = b.corpo?.takeIf { it.isNotBlank() }?.let { layout(sup(it), pennello(etichette, 31f, INCHIOSTRO), dentro) }
        val es = b.esempio?.takeIf { it.isNotBlank() }?.let { esempio(sup(it), dentro, mano, etichette, conCornice = true) }
        val altezza = 18f + titolo.height + (corpo?.let { 8f + it.height } ?: 0f) + (es?.let { 14f + it.altezza } ?: 0f) + 20f
        return scheda(altezza) { c, x, y0 ->
            var y = y0
            testoIn(c, titolo, x, y); y += titolo.height
            corpo?.let { y += 8f; testoIn(c, it, x, y); y += it.height }
            es?.let { y += 14f; it.disegna(c, y) }
        }
    }

    /**
     * Il riquadro tratteggiato verde con "Esempio". Con [conCornice] false occupa tutta la larghezza
     * utile a partire dal margine; con true sta dentro una scheda, che lo allinea a x = margine + 28.
     */
    private fun esempio(testo: CharSequence, larghezza: Float, mano: Typeface, etichette: Typeface, conCornice: Boolean): Pezzo {
        val already = testo.toString().trimStart().startsWith("Esempio", ignoreCase = true)
        val s = if (already) SpannableStringBuilder(testo) else SpannableStringBuilder("Esempio  ").append(testo)
        if (!already) {
            s.setSpan(ForegroundColorSpan(VERDE), 0, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(RelativeSizeSpan(1.35f), 0, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val l = layout(s, pennello(etichette, 29f, INCHIOSTRO), larghezza - 36f)
        val h = l.height + 22f
        return Pezzo(h) { c, y ->
            val x = if (conCornice) MARGINE + 28f else MARGINE
            val tr = tratto(VERDE, 3f).apply { pathEffect = DashPathEffect(floatArrayOf(16f, 10f), 0f) }
            c.drawRoundRect(RectF(x, y, x + larghezza, y + h), 14f, 14f, tr)
            testoIn(c, l, x + 18f, y + 11f)
        }
    }

    private fun elenco(b: Blocco, mano: Typeface, etichette: Typeface): Pezzo {
        val dentro = LARGHEZZA_UTILE - 56f
        val titolo = b.testo.takeIf { it.isNotBlank() }?.let { layout(sup(it), pennello(mano, 52f, ACCENTO), dentro) }
        val voci = b.voci.map { layout(sup(it), pennello(etichette, 31f, INCHIOSTRO), dentro - 34f) }
        val altezza = 18f + (titolo?.height ?: 0) + voci.sumOf { it.height + 6 } + 18f
        return scheda(altezza) { c, x, y0 ->
            var y = y0
            titolo?.let { testoIn(c, it, x, y); y += it.height }
            for (v in voci) {
                y += 6f
                c.drawCircle(x + 8f, y + 20f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENTO })
                testoIn(c, v, x + 34f, y)
                y += v.height
            }
        }
    }

    // ------------------------------------------------------------------ mappa concettuale

    /** La mappa a raggiera, rimpicciolita se serve per stare nella larghezza della pagina. */
    private fun mappaRaggiera(b: Blocco, mano: Typeface, etichette: Typeface): List<Pezzo> {
        val d = MappaDisegno.prepara(b, mano, etichette, INCHIOSTRO, ACCENTO, ::sup)
        val k = min(1f, LARGHEZZA_UTILE / d.larghezza)
        return listOf(Pezzo(d.altezza * k) { c, y ->
            c.save()
            c.translate(MARGINE + (LARGHEZZA_UTILE - d.larghezza * k) / 2, y)
            c.scale(k, k)
            d.disegna(c)
            c.restore()
        })
    }
}
