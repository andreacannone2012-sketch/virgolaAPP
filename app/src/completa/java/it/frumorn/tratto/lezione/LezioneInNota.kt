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
import it.frumorn.tratto.data.Elenco
import it.frumorn.tratto.data.Frammento
import it.frumorn.tratto.data.Oggetto
import it.frumorn.tratto.data.Paragrafo
import it.frumorn.tratto.data.StileParagrafo
import it.frumorn.tratto.data.Testo
import it.frumorn.tratto.data.TestoRicco
import it.frumorn.tratto.data.UNITA_PER_PUNTO
import it.frumorn.tratto.data.Cartella
import it.frumorn.tratto.data.Foglio
import it.frumorn.tratto.data.Immagine
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.data.Pagina
import it.frumorn.tratto.data.Sfondo
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Mette una lezione in un notebook, su pagine A4 di una nota nuova. Titoli, definizioni, esempi, righe ed elenchi
 * diventano caselle di testo vere (si correggono come ogni testo della nota); le mappe concettuali e i riquadri
 * restano disegni. Sopra si puo' scrivere e disegnare con la penna come su ogni pagina.
 */
object LezioneInNota {
    private const val SCALA = 1.6f           // pixel per unita' di pagina
    private const val MARGINE = 70f
    private const val SPAZIO = 14f           // aria tra due blocchi
    private const val LARGHEZZA_UTILE = Foglio.LARGHEZZA - 2 * MARGINE

    private const val INCHIOSTRO = 0xFF26231B.toInt()
    private const val ACCENTO = INCHIOSTRO
    private const val VERDE = INCHIOSTRO
    private const val EVIDENZIATORE = 0xFFFFE08A.toInt()
    private const val SFONDO_SCHEDA = 0x18FFCA26

    /** Un pezzo di lavagna gia' misurato: si disegna a partire da y, nelle coordinate della pagina. */
    private class Pezzo(val altezza: Float, val disegna: (Canvas, Float) -> Unit)

    private class Posto(val passo: Int, val e: Elem, val y: Float, val blocco: Int = 0)

    private sealed class Elem(val altezza: Float) {
        class Disegno(val pezzo: Pezzo) : Elem(pezzo.altezza)
        class Casella(val paragrafi: List<Paragrafo>, altezza: Float) : Elem(altezza)
    }

    /** Crea la nota nel notebook [cartellaId] (null = libreria, senza notebook) e la restituisce. */
    fun crea(contesto: Context, archivio: Archivio, l: Lezione, cartellaId: String?): NotaInfo {
        archivio.caricaIndice()
        val mano = carattere(contesto, "Caveat.ttf", Typeface.create(Typeface.SERIF, Typeface.BOLD))
        val etichette = carattere(contesto, "PatrickHand-Regular.ttf", Typeface.SANS_SERIF)
        val elementi = ArrayList<Triple<Int, Int, Elem>>()
        var nb = 0
        for ((pi, p) in l.passi.withIndex()) for (b in p.blocchi) { elementiDi(b, mano, etichette).forEach { elementi += Triple(pi, nb, it) }; nb++ }

        val pagine = ArrayList<MutableList<Posto>>()
        var corrente = ArrayList<Posto>().also { pagine += it }
        var y = MARGINE
        for ((pi, bk, e) in elementi) {
            if (y + e.altezza > Foglio.ALTEZZA - MARGINE && y > MARGINE) {
                corrente = ArrayList<Posto>().also { pagine += it }
                y = MARGINE
            }
            corrente += Posto(pi, e, y, bk)
            y += e.altezza + SPAZIO
        }

        val info = archivio.nuovaNota(Sfondo.BIANCO, cartellaId, l.titolo)
        val prima = archivio.pagine(info.id).first()
        val elenco = pagine.indices.map { i -> if (i == 0) prima else Pagina(Archivio.nuovoId(), Sfondo.BIANCO) }
        archivio.salvaPagine(info.id, elenco)
        for ((i, contenuto) in pagine.withIndex()) {
            val oggetti = ArrayList<Oggetto>()
            for (po in contenuto) when (val e = po.e) {
                is Elem.Casella -> oggetti += Testo(Archivio.nuovoId(), MARGINE, po.y, LARGHEZZA_UTILE, TestoRicco(e.paragrafi))
                is Elem.Disegno -> oggetti += immagineDi(archivio, info.id, e.pezzo, po.y)
            }
            archivio.salvaOggetti(info.id, elenco[i].id, oggetti)
        }
        // Dove sta ogni passo nella nota: serve a «Riascolta la lezione» per evidenziare quello che sta leggendo.
        val layout = org.json.JSONArray()
        for ((i, contenuto) in pagine.withIndex()) for (po in contenuto) {
            layout.put(org.json.JSONObject().put("passo", po.passo).put("pagina", elenco[i].id).put("y", po.y.toDouble()).put("h", po.e.altezza.toDouble()).put("blocco", po.blocco))
        }
        runCatching { java.io.File(archivio.cartellaNota(info.id), "lezione-layout.json").writeText(layout.toString()) }
        runCatching { annotaNota(archivio, info.id, l.annotazioni) }
        return info
    }

    /** I tratti della lezione hanno id piccoli; quelli scritti nell'editor ne hanno di enormi (data * 1000). */
    private const val ID_MAX_ANNOTAZIONE = 1_000_000L

    /**
     * Scrive nella nota [notaId] i tratti di penna della lavagna, ognuno al posto del suo blocco (si legge dove sta
     * ogni blocco da lezione-layout.json). Sostituisce quelli messi in precedenza e lascia intatto cio' che hai scritto tu.
     */
    fun annotaNota(archivio: Archivio, notaId: String, ann: List<Annotazione>) {
        val f = java.io.File(archivio.cartellaNota(notaId), "lezione-layout.json")
        if (!f.exists()) return
        class Voce(val pagina: String, val y: Float, val h: Float, val blocco: Int)
        val j = org.json.JSONArray(f.readText())
        val voci = (0 until j.length()).mapNotNull { j.optJSONObject(it) }.filter { it.has("blocco") }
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

    /** Scrive la lezione in un PDF A4, con lo stesso aspetto della lavagna (caratteri a mano, mappe, riquadri). */
    fun esportaPdf(contesto: Context, l: Lezione, uscita: OutputStream) {
        val mano = carattere(contesto, "Caveat.ttf", Typeface.create(Typeface.SERIF, Typeface.BOLD))
        val etichette = carattere(contesto, "PatrickHand-Regular.ttf", Typeface.SANS_SERIF)
        val pezzi = l.passi.flatMap { p -> p.blocchi.flatMap { b -> pezziDi(b, mano, etichette) } }
        val k = 595f / Foglio.LARGHEZZA
        val pdf = PdfDocument()
        var numero = 0
        var pagina: PdfDocument.Page? = null
        var tela: Canvas? = null
        var y = MARGINE
        fun nuova() {
            pagina?.let { pdf.finishPage(it) }
            numero++
            val p = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, numero).create())
            pagina = p
            tela = p.canvas.apply { drawColor(android.graphics.Color.WHITE); scale(k, k) }
            y = MARGINE
        }
        try {
            nuova()
            for (p in pezzi) {
                if (y + p.altezza > Foglio.ALTEZZA - MARGINE && y > MARGINE) nuova()
                p.disegna(tela!!, y)
                y += p.altezza + SPAZIO
            }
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

    // ------------------------------------------------------------------ caselle di testo

    private val TESTUALI = setOf("title", "text", "small", "hl", "def", "ex", "list")

    /**
     * Ogni blocco finisce nella nota disegnato come sulla lavagna: stessi caratteri a mano (Caveat, Patrick Hand),
     * stessi riquadri, schede ed esempi. Le caselle di testo vere ([casella]) non si usano piu': i caratteri
     * delle note non includono quelli della lezione. Sopra le immagini si scrive e disegna con la penna.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun elementiDi(b: Blocco, mano: Typeface, etichette: Typeface): List<Elem> =
        pezziDi(b, mano, etichette).map { Elem.Disegno(it) }

    private fun fr(testo: String, grassetto: Boolean = false, corsivo: Boolean = false, colore: Int? = null, evidenziato: Int? = null) =
        Frammento(pulisci(testo), grassetto = grassetto, corsivo = corsivo, colore = colore, evidenziato = evidenziato)

    private fun casella(b: Blocco): Elem.Casella {
        val par: List<Paragrafo> = when (b.tipo) {
            "title" -> listOf(Paragrafo(listOf(fr(b.testo, grassetto = true)), StileParagrafo.TITOLO))
            "hl" -> listOf(Paragrafo(listOf(fr(b.testo, grassetto = true, colore = INCHIOSTRO, evidenziato = EVIDENZIATORE)), StileParagrafo.INTESTAZIONE3))
            "def" -> buildList {
                add(Paragrafo(listOf(fr(b.testo, grassetto = true, colore = ACCENTO)), StileParagrafo.INTESTAZIONE2))
                b.corpo?.takeIf { it.isNotBlank() }?.let { add(Paragrafo(listOf(fr(it)))) }
                b.esempio?.takeIf { it.isNotBlank() }?.let { add(Paragrafo(listOf(fr("Esempio  ", grassetto = true, colore = VERDE), fr(it, corsivo = true)))) }
            }
            "ex" -> listOf(Paragrafo(listOf(fr("Esempio  ", grassetto = true, colore = VERDE), fr(b.corpo.orEmpty(), corsivo = true))))
            "list" -> buildList {
                if (b.testo.isNotBlank()) add(Paragrafo(listOf(fr(b.testo, grassetto = true, colore = ACCENTO)), StileParagrafo.INTESTAZIONE2))
                b.voci.forEach { add(Paragrafo(listOf(fr(it)), elenco = Elenco.PUNTATO)) }
            }
            else -> { // text e small, con l'etichetta dopo la freccia
                val frammenti = ArrayList<Frammento>()
                frammenti += fr(b.testo, colore = if (b.colore == "pu") ACCENTO else null)
                b.nota?.takeIf { it.isNotBlank() }?.let { frammenti += fr("   ←  $it", colore = 0xFF666666.toInt()) }
                listOf(Paragrafo(frammenti, if (b.tipo == "small") StileParagrafo.NORMALE else StileParagrafo.INTESTAZIONE3))
            }
        }
        return Elem.Casella(par, stimaAltezza(par))
    }

    /** L'altezza che avra' il testo: una stima prudente, per non sovrapporre le caselle (poi si spostano a mano). */
    private fun stimaAltezza(par: List<Paragrafo>): Float {
        var h = 0f
        for (p in par) {
            val rientro = if (p.elenco != Elenco.NESSUNO) 40f else 0f
            val pen = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = p.stile.punti * UNITA_PER_PUNTO
                typeface = if (p.frammenti.any { it.grassetto }) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            val t = p.testo.ifEmpty { " " }
            val l = StaticLayout.Builder.obtain(t, 0, t.length, pen, (LARGHEZZA_UTILE - rientro).toInt()).build()
            h += l.height * 1.2f + (p.stile.prima + p.stile.dopo) * UNITA_PER_PUNTO
        }
        return h + 10f
    }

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

    private val ALTI = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    /** "3x^2" diventa "3x²": nelle immagini non c'e' il formato con gli apici. */
    private fun pulisci(s: String): String =
        Regex("\\^(-?[0-9]+)").replace(s) { m -> m.groupValues[1].map { if (it == '-') '⁻' else ALTI[it - '0'] }.joinToString("") }

    /**
     * Come [pulisci] ma con l'apice vero (piu' piccolo e alzato): nei disegni e nel PDF i caratteri a mano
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
        val s = SpannableStringBuilder("Esempio  ").append(testo)
        s.setSpan(ForegroundColorSpan(VERDE), 0, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(RelativeSizeSpan(1.35f), 0, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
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
