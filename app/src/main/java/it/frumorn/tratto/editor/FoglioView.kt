package it.frumorn.tratto.editor

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.RenderNode
import android.graphics.Shader
import android.view.View
import android.view.animation.PathInterpolator
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import it.frumorn.tratto.BuildConfig
import it.frumorn.tratto.R
import it.frumorn.tratto.data.Oggetto
import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Segnalibro
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.pdf.PdfSfondo
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Disegna le pagine della nota una sotto l'altra, con scorrimento e zoom.
 *
 * Coordinate "mondo": ogni pagina e' larga 1000 unita'; le pagine sono impilate in verticale con
 * uno spazio di [SPAZIO] unita'. Lo schermo si ottiene con x * scala + tx, y * scala + ty.
 *
 * I tratti finiti di ogni pagina sono registrati in un RenderNode alla scala corrente: durante lo
 * scorrimento si ridisegna solo il nodo (costo quasi nullo), e il nodo si rifa' quando la pagina
 * cambia o quando lo zoom si ferma su una scala diversa.
 */
data class VistaPaginaSalvata(val zoomRelativo: Float, val centroX: Float, val centroY: Float)

/** Contenuto e porzione visibile della lavagna in coordinate della tela: serve alla mini-mappa. */
data class QuadroLavagna(
    val contenutoSinistra: Float, val contenutoAlto: Float, val contenutoDestra: Float, val contenutoBasso: Float,
    val vistaSinistra: Float, val vistaAlto: Float, val vistaDestra: Float, val vistaBasso: Float,
    /** Zoom corrente rispetto alla scala che adatta la pagina alla larghezza (1 = 100%). */
    val zoom: Float = 1f,
)

class FoglioView(context: Context) : View(context) {
    var documento: Documento? = null
        set(v) { field = v; cache.clear(); cacheLavagna?.valida = false; areaLavagnaCache = null; requestLayout(); invalidate() }
    var pdf: PdfSfondo? = null
    
    /** Flag per disattivare temporaneamente il rendering del PDF durante la scrittura. */
    var disegnaPdf = true

    /**
     * Modalità livello annotazioni: la vista resta responsabile di input, tratti e oggetti, ma non
     * disegna scrivania, carta, righe o PDF. Il livello PDF sottostante usa la stessa trasformazione.
     * È disattivata per tutti gli editor normali.
     */
    var soloAnnotazioni = false
        set(valore) {
            if (field == valore) return
            field = valore
            cache.clear()
            invalidate()
        }

    /** Riquadro evidenziato (indice della pagina, rettangolo in unita' di pagina): «Riascolta la lezione». */
    var evidenziato: Pair<Int, RectF>? = null
        set(v) { field = v; invalidate() }
    private val pEvidenzia = Paint(Paint.ANTI_ALIAS_FLAG)

    var scala = 1f
        private set
    var tx = 0f
        private set
    var ty = 0f
        private set
    /** Spazio in pixel coperto dalle barre in alto: la prima pagina parte sotto. */
    var spazioSopra = 0f
        set(v) {
            val prima = field
            field = v
            if (soloPagina >= 0) {
                // Un cambio di toolbar/insets sposta il foglio, ma non deve annullare lo zoom scelto.
                ty += v - prima
            } else if (ty == prima || ty == -0f) ty = v
            limita()
            invalidate()
            avvisaMiniMappa()
        }

    /**
     * Pixel in basso coperti da qualcosa (tastiera e barra del testo mentre si scrive in una casella):
     * si puo' scorrere oltre la fine della nota di altrettanto, cosi' anche l'ultima riga resta visibile.
     */
    var spazioSotto = 0f
        set(v) { field = v; limita(); invalidate() }

    var pizzicando = false
        set(v) { field = v; if (!v) invalidate() }

    var colorePagina = Color.WHITE
        set(v) {
            if (field == v) return
            field = v
            cacheLavagna?.valida = false
            invalidate()
        }
    var coloreScrivania = Color.rgb(217, 216, 206)
    var coloreRighe = Color.rgb(224, 221, 210)
        set(v) {
            if (field == v) return
            field = v
            cacheLavagna?.valida = false
            invalidate()
        }
    var coloreAccento = Color.rgb(255, 202, 38)

    /** Gli Appunti nel pannello laterale usano carta piatta, senza ombra esterna. */
    var mostraOmbraCarta = true

    /** Vero se sulla lavagna si disegna il riquadro tratteggiato dell'area A4 di riferimento. */
    var mostraRiquadroA4 = true
        set(v) { field = v; cacheLavagna?.valida = false; invalidate() }

    /** Segnalibri della lavagna: entrano nell'area del contenuto, nella mini-mappa e si disegnano sulla tela. */
    var segnalibri: List<Segnalibro> = emptyList()
        set(v) {
            if (field == v) return
            field = v
            areaLavagnaCache = null
            areaLavagnaVersione = -1
            invalidate()
        }

    /**
     * Pixel di cui il foglio e' tirato oltre la fine dell'ultima pagina: sotto compare una pagina
     * tratteggiata, che diventa vera se si rilascia oltre [sogliaTirata].
     */
    var tirata = 0f
        set(v) { field = v; invalidate() }
    var sogliaTirata = 1f
    /** Vero mentre il dito sta tirando: al rilascio la pagina tratteggiata sparisce subito. */
    var paginaFantasma = false
        set(v) { field = v; invalidate() }

    /** Tratti da non disegnare perche' li sta mostrando qualcun altro (es. il lazo mentre li sposta). */
    var nascosti: Set<Long> = emptySet()
        set(v) { field = v; rifaiCache() }

    /** Oggetti da non disegnare: spostati dalla selezione o in modifica nel campo di testo. */
    var oggettiNascosti: Set<String> = emptySet()
        set(v) { if (field != v) { field = v; rifaiCache() } }

    /** Le immagini delle note, decodificate in sottofondo: quando una e' pronta si ridisegnano le pagine. */
    val immagini = ImmaginiEditor { rifaiCache() }

    /** Le pagine registrate nei RenderNode vanno ridisegnate (e' cambiato qualcosa fuori dalla pagina). */
    fun rifaiCache() {
        cache.values.forEach { it.daRifare = true }
        cacheLavagna?.valida = false
        invalidate()
    }

    /** Libera le risorse native (PdfRenderer, cache bitmap, executor). Da chiamare quando la vista non serve piu'. */
    fun release() {
        pdf?.close()
        pdf = null
        cache.values.forEach { it.nodo.discardDisplayList(); it.recente.discardDisplayList() }
        cache.clear()
        cacheLavagna?.let { it.nodo.discardDisplayList(); it.recente.discardDisplayList() }
        cacheLavagna = null
        areaLavagnaCache = null
        tasselloBitmap?.recycle()
        tasselloBitmap = null; tasselloShader = null; tasselloSfondo = null
        pTassello.shader = null
        immagini.svuota()
        documento = null
        evidenziato = null
    }

    /** Dopo il layout avvisa la mini-mappa, se la nota e' una lavagna. */
    private fun avvisaMiniMappa() {
        if (lavagna) post { if (lavagna) alMovimento?.invoke() }
    }

    /** Chiamato quando cambia la pagina visibile o la trasformazione. */
    var alMovimento: (() -> Unit)? = null

    private val renderer = CanvasStrokeRenderer.create()
    private val densita = resources.displayMetrics.density
    /** Typeface dell'interfaccia, riutilizzato dagli overlay senza ricaricare il font. */
    private val alloUiTypeface by lazy {
        runCatching {
            val font = android.graphics.fonts.Font.Builder(resources, R.font.allo_variable)
                .setWeight(500)
                .setFontVariationSettings("'wght' 500, 'ROND' 82, 'opsz' 12")
                .build()
            val family = android.graphics.fonts.FontFamily.Builder(font).build()
            Typeface.CustomFallbackBuilder(family)
                .setSystemFallback("sans-serif")
                .build()
        }.getOrDefault(Typeface.SANS_SERIF)
    }
    private val pCarta = Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(10f * densita, 0f, 2f * densita, Color.argb(40, 31, 23, 71)) }
    /** La carta senza ombra: quando la pagina riempie la vista (zoom) i suoi bordi non si vedono e l'ombra sfocata sarebbe lavoro inutile per la GPU. */
    private val pCartaPiatta = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pRighe = Paint().apply { strokeWidth = 0f }
    private val pPunti = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    /** Bordo tratteggiato del riquadro A4 di riferimento sulla lavagna. */
    private val pA4 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.4f * densita
        pathEffect = DashPathEffect(floatArrayOf(9f * densita, 7f * densita), 0f)
    }
    private val pTestoA4 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f * densita
        typeface = runCatching { alloUiTypeface }.getOrNull()
    }
    private val pBitmap = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pCaricamentoPdf = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * densita
        strokeCap = Paint.Cap.ROUND
    }
    private val pTestoCaricamentoPdf = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12f * densita
        typeface = runCatching { alloUiTypeface }.getOrNull()
    }
    private val rett = RectF()
    private val rettEvidenzia = RectF()
    private val rettPdf = RectF()
    private val m = Matrix()
    private val pFantasma = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.6f * densita
        pathEffect = DashPathEffect(floatArrayOf(10 * densita, 7 * densita), 0f)
    }
    private val pFantasmaPieno = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pSegno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * densita; strokeCap = Paint.Cap.ROUND }
    private val pTesto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; textSize = 15 * densita
        typeface = runCatching { alloUiTypeface }.getOrNull()
    }
    private val pSegnalibro = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pSegnalibroBordo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val pSegnalibroFondo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pSegnalibroTesto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f * densita
        typeface = runCatching { alloUiTypeface }.getOrNull()
    }
    private val rSegnalibro = RectF()

    /**
     * Cache grafica di una pagina: [nodo] ha sfondo, oggetti e i tratti fino a [inBase]; [recente] ha i tratti
     * aggiunti dopo. Scrivendo si rifa' solo [recente] (pochi tratti), non tutta la pagina a ogni tratto.
     */
    private class CachePagina(val nodo: RenderNode, val recente: RenderNode) {
        var versione = -1
        var struttura = -1
        var inBase = 0
        var scala = 0f
        var sfondo: Sfondo? = null
        var conSfondo = false
        var haRecente = false
        var daRifare = true
    }
    private val cache = HashMap<PaginaViva, CachePagina>()

    /**
     * Cache grafica del contenuto della lavagna: un RenderNode registrato su una finestra di tela
     * (la parte visibile piu' un margine), riusato finche' si scorre dentro la finestra. Si rifa'
     * quando cambia il contenuto, la scala o qualcosa fuori dalla pagina (selezione, immagini caricate).
     */
    private class CacheLavagna(val nodo: RenderNode, val recente: RenderNode) {
        var valida = false
        var versione = -1
        var struttura = -1
        var inBase = 0
        var haRecente = false
        var scala = 0f
        var sinistra = 0f; var alto = 0f; var destra = 0f; var basso = 0f
        var sfondo: Sfondo? = null
        var carta = 0
    }
    private var cacheLavagna: CacheLavagna? = null

    /** Area del contenuto della lavagna (con margine) e versione a cui si riferisce: si rifa' solo se il contenuto cambia. */
    private var areaLavagnaCache: FloatArray? = null
    private var areaLavagnaVersione = -1

    private fun areaContenutoLavagna(p: PaginaViva): FloatArray {
        val salvata = areaLavagnaCache
        if (salvata != null && areaLavagnaVersione == p.versione) return salvata
        val limiti = p.limitiTratti()
        val scatole = if (limiti == null) emptyList() else listOf(limiti)
        val oggetti = synchronized(p) { ArrayList(p.oggetti) }
        val riquadri = oggetti.map { o -> DisegnoOggetti.riquadro(o).let { r -> floatArrayOf(r.left, r.top, r.right, r.bottom) } } +
            segnalibri.map { b -> floatArrayOf(b.x - 1f, b.y - 1f, b.x + 1f, b.y + 1f) }
        val nuova = Lavagna.areaContenuto(scatole, riquadri)
        areaLavagnaCache = nuova
        areaLavagnaVersione = p.versione
        return nuova
    }

    /** Vero se la nota e' una lavagna infinita: una sola tela senza bordi, dove ci si sposta liberamente. */
    val lavagna: Boolean get() = documento?.info?.lavagna == true

    /** Posizione verticale (in unita' mondo) dell'inizio di ogni pagina. */
    fun cimaPagina(i: Int): Float {
        val d = documento ?: return 0f
        // Nella lavagna la tela non ha inizio ne' fine: l'origine e' quella dello schermo all'apertura.
        if (d.info.lavagna) return 0f
        var y = MARGINE_ALTO
        for (k in 0 until i) y += d.pagine[k].pagina.altezza + SPAZIO
        return y
    }

    fun altezzaTotale(): Float {
        val d = documento ?: return 0f
        return MARGINE_ALTO + d.pagine.sumOf { (it.pagina.altezza + SPAZIO).toDouble() }.toFloat() + MARGINE_BASSO
    }

    /** Scala che fa entrare la pagina in larghezza, con un piccolo margine. */
    fun scalaAdatta(larghezza: Int = width, altezza: Int = height): Float {
        if (larghezza == 0) return 1f
        val margine = if (larghezza > altezza) 0.18f else 0.035f
        return larghezza * (1f - 2 * margine) / LARGHEZZA
    }

    /** Fit effettivo del libro: tiene conto sia della larghezza sia dell'altezza visibile. */
    private fun scalaAdattaPagina(larghezza: Int = width, altezza: Int = height): Float {
        if (larghezza == 0 || altezza == 0) return scalaAdatta(larghezza, altezza)
        val d = documento ?: return scalaAdatta(larghezza, altezza)
        val p = d.pagine.getOrNull(soloPagina) ?: return scalaAdatta(larghezza, altezza)
        val disponibile = (altezza - spazioSopra - spazioSotto).toFloat().coerceAtLeast(1f)
        val largoUtile = if (dorso != 0) larghezza - margineDorso - 6 * densita else larghezza * 0.92f
        val altezzaPagina = if (unito) {
            val altra = compagno?.let { it.documento?.pagine?.getOrNull(it.soloPagina)?.pagina?.altezza } ?: p.pagina.altezza
            max(p.pagina.altezza, altra)
        } else p.pagina.altezza
        return min(largoUtile / LARGHEZZA, disponibile / altezzaPagina).coerceAtLeast(0.001f)
    }

    fun scalaMin() = when {
        // Nella lavagna lo zoom minimo scende quanto serve per vedere tutto il contenuto.
        lavagna -> min(scalaAdatta() * 0.2f, scalaVediTutto() * 0.9f)
        soloPagina >= 0 -> scalaAdattaPagina()
        else -> scalaAdatta() * 0.5f
    }
    fun scalaMax() = if (soloPagina >= 0) scalaAdattaPagina() * 5f else scalaAdatta() * 5f

    /** Scala che fa entrare tutto il contenuto della lavagna nello spazio visibile. */
    private fun scalaVediTutto(larghezza: Int = width, altezza: Int = height): Float {
        if (larghezza <= 0 || altezza <= 0) return scalaAdatta(larghezza, altezza)
        val p = documento?.pagine?.getOrNull(0) ?: return scalaAdatta(larghezza, altezza)
        val a = areaContenutoLavagna(p)
        val w = (a[2] - a[0]).coerceAtLeast(1f)
        val h = (a[3] - a[1]).coerceAtLeast(1f)
        val disponibile = (altezza - spazioSopra - spazioSotto).coerceAtLeast(1f)
        return min(larghezza / w, disponibile / h).coerceAtLeast(0.001f)
    }

    /** Inquadra tutto il contenuto della lavagna infinita. */
    fun vediTutto() {
        val d = documento ?: return
        if (!d.info.lavagna || width == 0 || height == 0) return
        val p = d.pagine.getOrNull(0) ?: return
        val a = areaContenutoLavagna(p)
        val s = scalaVediTutto().coerceIn(scalaMin(), scalaMax())
        val disponibile = (height - spazioSopra - spazioSotto).toFloat()
        impostaVista(s, width / 2f - (a[0] + a[2]) / 2f * s, spazioSopra + disponibile / 2f - (a[1] + a[3]) / 2f * s)
    }

    /** Porta al centro dello spazio visibile il punto ([x], [y]) della tela della lavagna (dalla mini-mappa). */
    fun vaiAlPunto(x: Float, y: Float) {
        if (!lavagna || width == 0 || height == 0) return
        annullaAnimVai()
        val disponibile = (height - spazioSopra - spazioSotto).toFloat()
        tx = width / 2f - x * scala
        ty = spazioSopra + disponibile / 2f - y * scala
        limita(); invalidate(); alMovimento?.invoke()
    }

    /** Punto centrale della parte visibile della tela (sotto la barra in alto), in coordinate mondo. */
    fun centroVista(): FloatArray = floatArrayOf(
        (width / 2f - tx) / scala,
        (spazioSopra + (height - spazioSopra - spazioSotto) / 2f - ty) / scala,
    )

    /** Converte un punto dello schermo ([x], [y]) in coordinate della tela della lavagna. */
    fun puntoSchermoInTela(x: Float, y: Float): FloatArray = floatArrayOf((x - tx) / scala, (y - ty) / scala)

    private var animVaiSegnalibro: ValueAnimator? = null

    private fun annullaAnimVai() {
        animVaiSegnalibro?.cancel()
        animVaiSegnalibro = null
    }

    /** Porta al centro il punto ([x], [y]) della tela con un movimento morbido; se si e' lontani, avvicina a una scala leggibile. */
    fun vaiAlSegnalibro(x: Float, y: Float) {
        if (!lavagna || width == 0 || height == 0) return
        val minima = scalaAdatta() * 0.6f
        if (scala < minima) scala = minima.coerceIn(scalaMin(), scalaMax())
        annullaAnimVai()
        val disponibile = (height - spazioSopra - spazioSotto).toFloat()
        val tx1 = width / 2f - x * scala
        val ty1 = spazioSopra + disponibile / 2f - y * scala
        val tx0 = tx; val ty0 = ty
        if (abs(tx1 - tx0) < 0.5f && abs(ty1 - ty0) < 0.5f) { vaiAlPunto(x, y); return }
        pizzicando = true
        animVaiSegnalibro = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener {
                val f = it.animatedValue as Float
                tx = tx0 + (tx1 - tx0) * f
                ty = ty0 + (ty1 - ty0) * f
                invalidate()
                alMovimento?.invoke()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animVaiSegnalibro = null
                    if (pizzicando) pizzicando = false
                }
                override fun onAnimationCancel(animation: Animator) { animVaiSegnalibro = null }
            })
            start()
        }
    }

    /** Contenuto e porzione visibile della lavagna, per la mini-mappa; null se la nota non e' una lavagna. */
    fun quadroLavagna(): QuadroLavagna? {
        val d = documento ?: return null
        if (!d.info.lavagna || width == 0 || height == 0 || scala <= 0f) return null
        val p = d.pagine.getOrNull(0) ?: return null
        val a = areaContenutoLavagna(p)
        val zoom = scala / scalaAdatta().coerceAtLeast(0.001f)
        return QuadroLavagna(a[0], a[1], a[2], a[3], -tx / scala, -ty / scala, (width - tx) / scala, (height - ty) / scala, zoom)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (BuildConfig.DEBUG) android.util.Log.d("TrattoAppunti", "onSizeChanged w=$w h=$h old=$oldw/$oldh soloPagina=$soloPagina dorso=$dorso doc=${documento != null}")
        if (oldw == 0 || oldh == 0 || scala <= 0f) {
            scala = if (soloPagina >= 0) scalaAdattaPagina(w, h) else scalaAdatta(w, h)
            tx = (w - LARGHEZZA * scala) / 2f
            ty = spazioSopra
            if (soloPagina >= 0) adattaPagina() else limita()
            avvisaMiniMappa()
            return
        }
        // Mantiene sia il punto osservato sia il livello di zoom relativo al fit precedente.
        // Nella lavagna lo zoom puo' stare sotto il fit (per vedere tutto): si conserva com'e'.
        val fitPrecedente = if (soloPagina >= 0) scalaAdattaPagina(oldw, oldh) else scalaAdatta(oldw, oldh)
        val rapportoZoom = if (fitPrecedente > 0f) (scala / fitPrecedente).coerceAtLeast(if (lavagna) 0.0001f else 1f) else 1f
        val centroXPagina = (oldw / 2f - tx) / scala
        val centroSchermoY = spazioSopra + (oldh - spazioSopra - spazioSotto) / 2f
        val centroYPagina = (centroSchermoY - ty) / scala
        val fitNuovo = if (soloPagina >= 0) scalaAdattaPagina(w, h) else scalaAdatta(w, h)
        scala = (fitNuovo * rapportoZoom).coerceIn(scalaMin(), scalaMax())
        tx = w / 2f - centroXPagina * scala
        val nuovoCentroSchermoY = spazioSopra + (h - spazioSopra - spazioSotto) / 2f
        ty = nuovoCentroSchermoY - centroYPagina * scala
        limita()
        avvisaMiniMappa()
    }

    fun trasla(dx: Float, dy: Float) {
        annullaAnimVai()
        tx += dx; ty += dy
        limita()
        invalidate()
        alMovimento?.invoke()
        alleaMovimento()
    }

    fun zoom(fattore: Float, fx: Float, fy: Float, spostaX: Float = 0f, spostaY: Float = 0f) {
        annullaAnimVai()
        val nuova = (scala * fattore).coerceIn(scalaMin(), scalaMax())
        val f = nuova / scala
        // Il centro e lo spostamento arrivano dal contenitore dell'intera doppia pagina:
        // fx puo' quindi cadere anche oltre il bordo di questa singola vista.
        tx = fx + spostaX - (fx - tx) * f
        ty = fy + spostaY - (fy - ty) * f
        scala = nuova
        limita()
        invalidate()
        alMovimento?.invoke()
        alleaMovimento()
    }

    /** Zoom [fattore] attorno al centro della parte visibile (pulsanti piu' e meno della lavagna). */
    fun zooma(fattore: Float) {
        if (!lavagna || width == 0 || height == 0) return
        val cy = spazioSopra + (height - spazioSopra - spazioSotto) / 2f
        zoom(fattore, width / 2f, cy)
    }

    fun impostaVista(s: Float, x: Float, y: Float) {
        annullaAnimVai()
        scala = s.coerceIn(scalaMin(), scalaMax()); tx = x; ty = y
        limita(); invalidate(); alMovimento?.invoke()
        alleaMovimento()
    }

    /** Modalita' libro: la vista mostra solo questa pagina, intera nel pannello (-1 = tutte le pagine, come sempre). */
    var soloPagina = -1
        private set

    /** Vero se la pagina sta tutta in larghezza nel pannello (zoom normale): allora non c'e' niente da scorrere di lato. */
    fun paginaIntera(): Boolean = soloPagina >= 0 && width > 0 && LARGHEZZA * scala <= width + 1f

    /**
     * Doppia pagina: da che parte sta il dorso del libro rispetto a questo pannello.
     * 1 = a destra (pannello di sinistra), -1 = a sinistra (pannello di destra), 0 = nessuno (pagina al centro).
     * Cosi' le due pagine si toccano quasi al centro, come in un libro vero, e non restano staccate.
     */
    var dorso = 0
        set(v) {
            if (field == v) return
            field = v
            if (soloPagina >= 0) { adattaPagina(); invalidate(); alMovimento?.invoke() }
        }

    /**
     * L'altra vista della doppia pagina (libro con libro, appunti con appunti): zoom e scorrimento sono uniti,
     * le due pagine si muovono insieme come un unico foglio largo due pannelli.
     */
    var compagno: FoglioView? = null

    private val unito get() = soloPagina >= 0 && dorso != 0 && compagno?.let { it.soloPagina >= 0 && it.dorso == -dorso } == true

    /**
     * Nel foglio unito, vero se il punto [x] (coordinata di questa vista) cade sulla pagina della vista compagna
     * (la sua parte sconfinata oltre il dorso) e non sulla pagina di questa vista.
     */
    fun cadeSullaPaginaCompagna(x: Float): Boolean {
        if (!unito) return false
        return if (dorso > 0) x > tx + LARGHEZZA * scala + margineDorso else x < tx - margineDorso
    }

    /** Il distacco tra la pagina di destra e quella di sinistra, nel foglio unito. */
    private fun scartoDestra(largo: Float) = largo + 2 * margineDorso - width

    /** Il [tx] che questa vista deve avere perche' la pagina di sinistra stia in [txSx] (e viceversa). */
    private fun txDaSinistra(txSx: Float, largo: Float) = if (dorso > 0) txSx else txSx + scartoDestra(largo)
    private fun txSinistra(largo: Float) = if (dorso > 0) tx else tx - scartoDestra(largo)

    /** Copia la trasformazione dall'altra vista (la sua pagina e' dall'altra parte del dorso). */
    private fun copiaDa(o: FoglioView) {
        if (!unito || width == 0) return

        // Le due viste condividono lo stesso sistema di coordinate dello schermo, ma non
        // quello verticale del documento: ogni pagina ha una propria cima nel documento.
        // Copiare ty direttamente fa quindi saltare la pagina compagna quando si zooma.
        // Manteniamo invece allineate le cime delle due pagine, trasferendo la trasformazione
        // dalla coordinata documento della pagina sorgente a quella della pagina destinazione.
        val scalaComune = o.scala
        val cimaOrigine = o.cimaPagina(o.soloPagina)
        val cimaDestinazione = cimaPagina(soloPagina)

        scala = scalaComune
        ty = o.ty + (cimaOrigine - cimaDestinazione) * scalaComune
        tx = txDaSinistra(o.txSinistra(LARGHEZZA * scalaComune), LARGHEZZA * scalaComune)
        limita(); invalidate(); alMovimento?.invoke()
    }

    private fun alleaMovimento() { if (unito) compagno?.copiaDa(this) }

    /** Distanza tra la pagina e il dorso (ciascuna delle due pagine ne lascia la meta'). */
    private val margineDorso get() = 1.5f * densita

    /** Posizione orizzontale di una pagina che sta tutta nel pannello: al centro, oppure contro il dorso. */
    private fun xPaginaIntera(largo: Float): Float = when {
        soloPagina >= 0 && dorso > 0 -> width - largo - margineDorso
        soloPagina >= 0 && dorso < 0 -> margineDorso
        else -> (width - largo) / 2f
    }

    fun mostraSoloPagina(i: Int) {
        if (BuildConfig.DEBUG) android.util.Log.d("TrattoAppunti", "mostraSoloPagina i=$i w=$width h=$height dorso=$dorso doc=${documento != null}")
        soloPagina = i
        adattaPagina()
        invalidate(); alMovimento?.invoke()
        // Quando entrambe le pagine sono pronte, la seconda adatta una volta sola
        // la trasformazione della coppia e la condivide con la prima.
        alleaMovimento()
    }

    fun mostraTuttePagine() {
        // Se la modalita' libro non e' attiva non cambia nulla: niente callback ne' ridisegno inutili.
        if (soloPagina < 0) return
        soloPagina = -1
        limita(); invalidate(); alMovimento?.invoke()
    }

    /** Fa entrare tutta la pagina mostrata nel pannello, al centro. */
    private fun adattaPagina() {
        val d = documento ?: return
        val p = d.pagine.getOrNull(soloPagina) ?: return
        if (width == 0 || height == 0) return
        val disponibile = (height - spazioSopra - spazioSotto).toFloat().coerceAtLeast(1f)
        // Con il dorso la pagina puo' occupare quasi tutta la larghezza del pannello; da sola resta un po' staccata dai bordi.
        val largoUtile = if (dorso != 0) width - margineDorso - 6 * densita else width * 0.92f
        val altezzaDoppia = if (unito) {
            val altra = compagno?.let { vistaAltra ->
                vistaAltra.documento?.pagine?.getOrNull(vistaAltra.soloPagina)?.pagina?.altezza
            } ?: p.pagina.altezza
            max(p.pagina.altezza, altra)
        } else p.pagina.altezza
        scala = min(largoUtile / LARGHEZZA, disponibile / altezzaDoppia).coerceIn(scalaMin(), scalaMax())
        tx = xPaginaIntera(LARGHEZZA * scala)
        ty = spazioSopra - cimaPagina(soloPagina) * scala
        limita()
    }

    /** Porta in vista l'inizio della pagina [i]. */
    fun vaiAPagina(i: Int) {
        ty = -cimaPagina(i) * scala + spazioSopra
        limita(); invalidate(); alMovimento?.invoke()
    }

    /** Salva zoom relativo al fit e punto centrale della pagina, per riprendere la lettura dopo un cambio schermata. */
    fun salvaVistaPagina(): VistaPaginaSalvata? {
        if (soloPagina < 0 || width == 0 || height == 0 || scala <= 0f) return null
        val p = documento?.pagine?.getOrNull(soloPagina) ?: return null
        val centroVisibileY = spazioSopra + (height - spazioSopra - spazioSotto) / 2f
        val fit = scalaAdattaPagina().coerceAtLeast(0.001f)
        return VistaPaginaSalvata(
            zoomRelativo = (scala / fit).coerceIn(1f, 5f),
            centroX = ((width / 2f - tx) / scala).coerceIn(0f, LARGHEZZA),
            centroY = ((centroVisibileY - ty) / scala - cimaPagina(soloPagina)).coerceIn(0f, p.pagina.altezza),
        )
    }

    /** Ripristina la stessa porzione della pagina, adattando il rapporto di zoom alla nuova finestra. */
    fun ripristinaVistaPagina(i: Int, salvata: VistaPaginaSalvata) {
        val d = documento ?: return
        val p = d.pagine.getOrNull(i) ?: return
        if (width == 0 || height == 0) return
        soloPagina = i
        val fit = scalaAdattaPagina().coerceAtLeast(0.001f)
        scala = (fit * salvata.zoomRelativo).coerceIn(fit, fit * 5f)
        tx = width / 2f - salvata.centroX.coerceIn(0f, LARGHEZZA) * scala
        val centroVisibileY = spazioSopra + (height - spazioSopra - spazioSotto) / 2f
        ty = centroVisibileY - (cimaPagina(i) + salvata.centroY.coerceIn(0f, p.pagina.altezza)) * scala
        limita()
        invalidate()
        alMovimento?.invoke()
        alleaMovimento()
    }

    /** Porta al centro della finestra il punto di destinazione di un link PDF, conservando lo zoom corrente. */
    fun vaiAllaPosizione(i: Int, x: Float, y: Float) {
        val d = documento ?: return
        val p = d.pagine.getOrNull(i) ?: return
        // Un link puo' puntare a un'altra pagina rispetto a quella attualmente mostrata nel lettore.
        if (soloPagina >= 0 && soloPagina != i) {
            soloPagina = i
            adattaPagina()
        }
        if (width == 0 || height == 0) { vaiAPagina(i); return }
        val px = x.coerceIn(0f, LARGHEZZA)
        val py = y.coerceIn(0f, p.pagina.altezza)
        val centroX = tx + px * scala
        val centroY = ty + (cimaPagina(i) + py) * scala
        val centroVisibileY = spazioSopra + (height - spazioSopra - spazioSotto) / 2f
        tx += width / 2f - centroX
        ty += centroVisibileY - centroY
        limita()
        invalidate()
        alMovimento?.invoke()
        alleaMovimento()
    }

    /** Impedisce di perdere di vista le pagine. Nella lavagna infinita non si limita nulla. */
    fun limita() {
        if (width == 0 || lavagna) return
        val largo = LARGHEZZA * scala
        if (unito) {
            // Foglio unito: le due pagine insieme sono larghe 2 pannelli; si limita il bordo sinistro del foglio, non quello di una pagina.
            val totale = 2 * largo + 2 * margineDorso
            val sx = if (totale <= 2 * width) width - largo - margineDorso
            else txSinistra(largo).coerceIn(2 * width - totale - 24 * densita, 24 * densita)
            tx = txDaSinistra(sx, largo)
        } else {
            tx = if (largo <= width) xPaginaIntera(largo) else tx.coerceIn(width - largo - 24 * densita, 24 * densita)
        }
        val doc = documento
        if (unito && doc != null && soloPagina in doc.pagine.indices) {
            // Il limite verticale appartiene alla coppia: se le due pagine hanno altezze diverse,
            // si usa quella piu' alta. In questo modo il dorso resta allineato anche ai bordi.
            val altra = compagno
            val paginaAltra = altra?.let { vistaAltra ->
                vistaAltra.documento?.pagine?.getOrNull(vistaAltra.soloPagina)
            }
            val altezzaLocale = doc.pagine[soloPagina].pagina.altezza
            val altezzaAltra = paginaAltra?.pagina?.altezza ?: altezzaLocale
            val altaPagina = max(altezzaLocale, altezzaAltra) * scala
            val cima = cimaPagina(soloPagina) * scala
            val bordoAlto = ty + cima
            // I margini verticali possono differire tra le due viste (es. la barra in basso e' registrata
            // solo su una): per la coppia si usano i piu' grandi, cosi' i due limiti coincidono.
            val sopra = max(spazioSopra, altra?.spazioSopra ?: 0f)
            val sotto = max(spazioSotto, altra?.spazioSotto ?: 0f)
            val disponibile = (height - sopra - sotto).toFloat()
            val minimo = min(sopra, height - sotto - altaPagina)
            val nuovoBordoAlto = if (altaPagina <= disponibile) {
                sopra + (disponibile - altaPagina) / 2f
            } else {
                bordoAlto.coerceIn(minimo, sopra)
            }
            ty = nuovoBordoAlto - cima
            return
        }
        if (soloPagina >= 0 && doc != null && soloPagina < doc.pagine.size) {
            // Modalita' pagina singola: si scorre solo dentro la pagina mostrata; se ci sta tutta, resta al centro.
            val cima = cimaPagina(soloPagina) * scala
            val altaPagina = doc.pagine[soloPagina].pagina.altezza * scala
            val disponibile = (height - spazioSopra - spazioSotto).toFloat()
            ty = if (altaPagina <= disponibile) spazioSopra + (disponibile - altaPagina) / 2f - cima
            else (spazioSopra - cima).let { massimo -> ty.coerceIn(min(massimo, height - spazioSotto - cima - altaPagina), massimo) }
            return
        }
        val alto = altezzaTotale() * scala
        val minTy = min(spazioSopra, height - spazioSotto - alto)
        ty = ty.coerceIn(minTy, spazioSopra)
    }

    val limiteTy: ClosedFloatingPointRange<Float>
        get() {
            if (lavagna) return LIBERO
            val doc = documento
            if (soloPagina >= 0 && doc != null && soloPagina < doc.pagine.size) {
                val cima = cimaPagina(soloPagina) * scala
                val altezzaLocale = doc.pagine[soloPagina].pagina.altezza
                val altezzaAltra = if (unito) {
                    compagno?.let { vistaAltra ->
                        vistaAltra.documento?.pagine?.getOrNull(vistaAltra.soloPagina)?.pagina?.altezza
                    } ?: altezzaLocale
                } else altezzaLocale
                val altaPagina = max(altezzaLocale, altezzaAltra) * scala
                val disponibile = (height - spazioSopra - spazioSotto).toFloat()
                if (altaPagina <= disponibile) return (spazioSopra + (disponibile - altaPagina) / 2f - cima).let { it..it }
                val massimo = spazioSopra - cima
                return min(massimo, height - spazioSotto - cima - altaPagina)..massimo
            }
            return min(spazioSopra, height - spazioSotto - altezzaTotale() * scala)..spazioSopra
        }
    val limiteTx: ClosedFloatingPointRange<Float>
        get() {
            if (lavagna) return LIBERO
            val largo = LARGHEZZA * scala
            if (unito) {
                val totale = 2 * largo + 2 * margineDorso
                if (totale <= 2 * width) return txDaSinistra(width - largo - margineDorso, largo).let { it..it }
                return txDaSinistra(2 * width - totale - 24 * densita, largo)..txDaSinistra(24 * densita, largo)
            }
            return if (largo <= width) xPaginaIntera(largo).let { it..it } else (width - largo - 24 * densita)..(24 * densita)
        }

    /** Indice della pagina sotto un punto dello schermo, o -1. */
    fun paginaSotto(x: Float, y: Float, tolleranza: Float = 0f): Int {
        val d = documento ?: return -1
        // Nella lavagna ogni punto dello schermo e' tela: la pagina e' sempre la prima.
        if (d.info.lavagna) return if (d.pagine.isEmpty()) -1 else 0
        val wy = (y - ty) / scala
        val wx = (x - tx) / scala
        if (wx < -tolleranza || wx > LARGHEZZA + tolleranza) return -1
        var cima = MARGINE_ALTO
        for ((i, p) in d.pagine.withIndex()) {
            if (wy >= cima - tolleranza && wy <= cima + p.pagina.altezza + tolleranza) return if (soloPagina < 0 || i == soloPagina) i else -1
            cima += p.pagina.altezza + SPAZIO
        }
        return -1
    }

    /** Pagina piu' vicina al centro dello schermo. */
    fun paginaCorrente(): Int {
        val d = documento ?: return 0
        if (d.info.lavagna) return 0
        if (soloPagina >= 0 && soloPagina < d.pagine.size) return soloPagina
        val cy = (height / 2f - ty) / scala
        var cima = MARGINE_ALTO
        for ((i, p) in d.pagine.withIndex()) {
            if (cy < cima + p.pagina.altezza + SPAZIO / 2) return i
            cima += p.pagina.altezza + SPAZIO
        }
        return d.pagine.lastIndex
    }

    /** Matrice schermo -> coordinate della pagina [i]. */
    fun schermoAPagina(i: Int, out: Matrix = Matrix()): Matrix {
        out.setTranslate(-tx, -ty)
        out.postScale(1f / scala, 1f / scala)
        out.postTranslate(0f, -cimaPagina(i))
        return out
    }

    /** Matrice coordinate della pagina [i] -> schermo. */
    fun paginaASchermo(i: Int, out: Matrix = Matrix()): Matrix {
        out.setTranslate(0f, cimaPagina(i))
        out.postScale(scala, scala)
        out.postTranslate(tx, ty)
        return out
    }

    fun pagineVisibili(): IntRange {
        val d = documento ?: return IntRange.EMPTY
        if (d.info.lavagna) return if (d.pagine.isEmpty()) IntRange.EMPTY else 0..0
        if (soloPagina >= 0 && soloPagina < d.pagine.size) return soloPagina..soloPagina
        val alto = -ty / scala
        val basso = (height - ty) / scala
        var primo = -1; var ultimo = -1
        var cima = MARGINE_ALTO
        for ((i, p) in d.pagine.withIndex()) {
            val fine = cima + p.pagina.altezza
            if (fine >= alto && cima <= basso) { if (primo < 0) primo = i; ultimo = i }
            cima = fine + SPAZIO
        }
        return if (primo < 0) IntRange.EMPTY else primo..ultimo
    }

    private fun nomePerf() = if (dorso > 0) "SX" else if (dorso < 0) "DX" else "1P"

    override fun onDraw(canvas: Canvas) {
        val t0 = System.nanoTime()
        try { disegnaTutto(canvas) } finally {
            val ms = (System.nanoTime() - t0) / 1_000_000.0
            if (BuildConfig.DEBUG && ms > 6.0) android.util.Log.d("TrattoPerf", "draw ${nomePerf()} %.1f ms (tratti pagina: ${documento?.pagine?.getOrNull(soloPagina)?.tratti?.size}, hw=${canvas.isHardwareAccelerated})".format(ms))
        }
    }

    private fun disegnaTutto(canvas: Canvas) {
        if (!soloAnnotazioni) canvas.drawColor(coloreScrivania)
        val d = documento ?: return
        // Lavagna infinita: niente pagine, niente bordi. Carta, puntini e contenuto ovunque si guardi.
        if (d.info.lavagna) {
            disegnaLavagna(canvas, d)
            return
        }
        val salvato = canvas.save()
        if (tirata > 0f) canvas.translate(0f, -tirata)
        pCarta.color = colorePagina
        pRighe.color = coloreRighe
        pPunti.color = coloreRighe
        disegnaPagine(canvas, d)
        // Foglio unico: la pagina compagna puo' sconfinare oltre il dorso, quindi la si disegna
        // anche qui, spostata di un pannello; il ritaglio sui bordi della vista fa il resto.
        if (unito) compagno?.let { c ->
            val cd = c.documento
            // Solo se la pagina compagna entra davvero in questa vista (a zoom basso resta tutta nel suo pannello).
            val entra = if (dorso > 0) c.tx < 0f else c.tx + LARGHEZZA * c.scala > width
            if (cd != null && entra) {
                val k = canvas.save()
                canvas.translate(if (dorso > 0) width.toFloat() else -width.toFloat(), 0f)
                c.disegnaPagine(canvas, cd)
                canvas.restoreToCount(k)
            }
        }
        if (paginaFantasma && tirata > 0f) disegnaPaginaNuova(canvas, d)
        canvas.restoreToCount(salvato)
    }

    /**
     * Disegna la lavagna infinita: carta piena, sfondo scelto allineato alla tela, riquadro A4 di
     * riferimento e, sopra, oggetti e tratti senza ritaglio di pagina. Si disegna solo cio' che cade
     * nello schermo, e il contenuto resta in una cache grafica finche' la finestra non cambia.
     */
    private fun disegnaLavagna(canvas: Canvas, d: Documento) {
        val p = d.pagine.getOrNull(0)
        val carta = if (p != null && p.pagina.colore != 0) p.pagina.colore else colorePagina
        canvas.drawColor(carta)
        val sfondo = Lavagna.sfondoValido(p?.pagina?.sfondo ?: Sfondo.PUNTINI)
        if (p == null || !p.caricata) {
            disegnaSfondoLavagna(canvas, sfondo)
            if (mostraRiquadroA4) disegnaRiquadroA4(canvas, carta)
            disegnaSegnalibri(canvas)
            return
        }
        val finestra = floatArrayOf(-tx / scala, -ty / scala, (width - tx) / scala, (height - ty) / scala)
        // Durante il pizzico la scala cambia a ogni fotogramma: si disegna direttamente e la cache
        // si rifa' una volta sola quando le dita si fermano. Sfondo e riquadro A4 fanno parte del
        // nodo grafico del contenuto (vedi sotto), quindi qui si disegnano solo senza cache.
        if (!canvas.isHardwareAccelerated) {
            disegnaSfondoLavagna(canvas, sfondo)
            if (mostraRiquadroA4) disegnaRiquadroA4(canvas, carta)
            disegnaContenutoDiretto(canvas, p, finestra)
            disegnaSegnalibri(canvas)
            return
        }
        val c = cacheLavagna ?: CacheLavagna(RenderNode("lavagna"), RenderNode("lavagna-recenti")).also { cacheLavagna = it }
        val tratti = synchronized(p) { p.tratti.size }
        val stessaScala = abs(c.scala - scala) <= 0.0005f
        val nellaFinestra = finestra[0] >= c.sinistra && finestra[1] >= c.alto &&
            finestra[2] <= c.destra && finestra[3] <= c.basso
        val baseValida = c.valida && c.struttura == p.struttura && c.sfondo == sfondo && c.carta == carta &&
            nellaFinestra && c.nodo.hasDisplayList()

        // Durante il pizzico, se la porzione visibile e' gia' dentro la cache, si riusa il RenderNode
        // scalato dalla GPU invece di ridisegnare tutti i tratti a ogni fotogramma. Alla fine del
        // pizzico (pizzicando = false) la cache si rifa' una volta sola alla scala definitiva.
        if (baseValida && !stessaScala && pizzicando && tratti == c.inBase && c.versione == p.versione) {
            val salvato = canvas.save()
            canvas.translate(tx + c.sinistra * scala, ty + c.alto * scala)
            canvas.scale(scala / c.scala, scala / c.scala)
            canvas.drawRenderNode(c.nodo)
            if (c.haRecente) canvas.drawRenderNode(c.recente)
            canvas.restoreToCount(salvato)
            disegnaSegnalibri(canvas)
            return
        }

        if (baseValida && stessaScala) {
            val soloNuovi = c.versione != p.versione && c.struttura == p.struttura && tratti >= c.inBase
            if (soloNuovi && tratti - c.inBase > MAX_TRATTI_RECENTI) {
                // Troppi tratti nuovi: si fondono nella cache principale.
                c.valida = false
            } else if (soloNuovi) {
                // Solo tratti aggiunti in coda: si registrano nel nodo "recenti", il resto resta com'e'.
                val w = ((c.destra - c.sinistra) * c.scala).toInt().coerceAtLeast(1)
                val h = ((c.basso - c.alto) * c.scala).toInt().coerceAtLeast(1)
                c.recente.setPosition(0, 0, w, h)
                val rc = c.recente.beginRecording(w, h)
                m.setScale(c.scala, c.scala)
                m.postTranslate(-c.sinistra * c.scala, -c.alto * c.scala)
                disegnaTrattiDa(rc, p, m, c.inBase, floatArrayOf(c.sinistra, c.alto, c.destra, c.basso))
                c.recente.endRecording()
                c.haRecente = true
                c.versione = p.versione
            }
            if (c.valida) {
                val salvato = canvas.save()
                canvas.translate(tx + c.sinistra * scala, ty + c.alto * scala)
                canvas.drawRenderNode(c.nodo)
                if (c.haRecente) canvas.drawRenderNode(c.recente)
                canvas.restoreToCount(salvato)
                disegnaSegnalibri(canvas)
                return
            }
        }

        // Durante il pizzico, se la cache non si puo' riusare, si disegna direttamente senza ricostruirla.
        if (pizzicando) {
            disegnaSfondoLavagna(canvas, sfondo)
            if (mostraRiquadroA4) disegnaRiquadroA4(canvas, carta)
            disegnaContenutoDiretto(canvas, p, finestra)
            disegnaSegnalibri(canvas)
            return
        }

        // Cache non valida o fuori finestra/scala: si registra tutto il contenuto visibile.
        // Il margine attorno alla parte visibile e' ampio, cosi' scorrendo la cache si riusa a lungo.
        val margineX = (finestra[2] - finestra[0]) * 0.6f
        val margineY = (finestra[3] - finestra[1]) * 0.6f
        val sx = finestra[0] - margineX; val sy = finestra[1] - margineY
        val dx = finestra[2] + margineX; val dy = finestra[3] + margineY
        val w = ((dx - sx) * scala).toInt().coerceAtLeast(1)
        val h = ((dy - sy) * scala).toInt().coerceAtLeast(1)
        c.nodo.setPosition(0, 0, w, h)
        val rc = c.nodo.beginRecording(w, h)
        // Sfondo e riquadro A4 in coordinate locali del nodo (origine = angolo in alto a sinistra
        // della finestra in pixel schermo): a ogni fotogramma si disegna un solo nodo.
        disegnaSfondoLavagna(rc, sfondo, -sx * scala, -sy * scala, w.toFloat(), h.toFloat())
        if (mostraRiquadroA4) disegnaRiquadroA4(rc, carta, tx + sx * scala, ty + sy * scala)
        m.setScale(scala, scala)
        m.postTranslate(-sx * scala, -sy * scala)
        val finestraCache = floatArrayOf(sx, sy, dx, dy)
        disegnaOggetti(rc, oggettiVisibili(p, finestraCache), m, oggettiNascosti)
        synchronized(p) {
            c.inBase = p.tratti.size
            disegnaTrattiSu(rc, p, m, finestraCache)
        }
        c.nodo.endRecording()
        if (c.haRecente) { c.recente.discardDisplayList(); c.haRecente = false }
        c.valida = true; c.versione = p.versione; c.struttura = p.struttura; c.scala = scala
        c.sinistra = sx; c.alto = sy; c.destra = dx; c.basso = dy
        c.sfondo = sfondo; c.carta = carta
        val salvato = canvas.save()
        canvas.translate(tx + c.sinistra * c.scala, ty + c.alto * c.scala)
        canvas.drawRenderNode(c.nodo)
        canvas.restoreToCount(salvato)
        disegnaSegnalibri(canvas)
    }

    /** Disegna sulla tela i segnalibri: un segno colorato con il nome accanto. */
    private fun disegnaSegnalibri(canvas: Canvas) {
        if (segnalibri.isEmpty()) return
        val r = 7f * densita
        val alto = 10f * densita
        val pad = 5f * densita
        pSegnalibro.color = coloreAccento
        pSegnalibroFondo.color = Color.argb(238, Color.red(coloreAccento), Color.green(coloreAccento), Color.blue(coloreAccento))
        pSegnalibroTesto.color = Color.rgb(30, 30, 30)
        for (b in segnalibri) {
            val x = tx + b.x * scala
            val y = ty + b.y * scala
            if (x < -200 * densita || x > width + 200 * densita || y < -60 * densita || y > height + 60 * densita) continue
            canvas.drawCircle(x, y, r + 2f * densita, pSegnalibroBordo)
            canvas.drawCircle(x, y, r, pSegnalibro)
            val nome = if (b.nome.length > 26) b.nome.take(25) + "…" else b.nome
            val w = pSegnalibroTesto.measureText(nome)
            val sinistra = x + r + 5f * densita
            rSegnalibro.set(sinistra, y - alto, sinistra + w + 2 * pad, y + alto)
            canvas.drawRoundRect(rSegnalibro, 6f * densita, 6f * densita, pSegnalibroFondo)
            canvas.drawText(nome, sinistra + pad, y + pSegnalibroTesto.textSize * 0.36f, pSegnalibroTesto)
        }
    }

    /** Tassello ripetuto dello sfondo della lavagna: una sola drawRect invece di centinaia di disegni. */
    private var tasselloBitmap: Bitmap? = null
    private var tasselloShader: BitmapShader? = null
    private var tasselloSfondo: Sfondo? = null
    private var tasselloColore = 0
    private var tasselloPeriodo = 0f
    private val pTassello = Paint()
    private val mTassello = Matrix()

    /** Periodo in pixel di un elemento dello sfondo al tassello corrente, o 0 se non c'e' tassello. */
    private fun periodoElemento(sfondo: Sfondo): Float = when (sfondo) {
        Sfondo.PUNTINI -> Lavagna.PASSO
        Sfondo.RIGHE -> Lavagna.PASSO_RIGHE
        Sfondo.QUADRETTI -> Lavagna.PASSO_QUADRETTI
        else -> 0f
    }

    /**
     * Prepara il tassello dello sfondo alla scala corrente. Si rifa' solo se cambia lo sfondo, il colore
     * o la scala di molto: durante il pizzico il tassello si scala dalla GPU, senza nuove bitmap.
     * Restituisce false se lo sfondo va disegnato direttamente (pochi elementi o tassello non usabile).
     */
    private fun preparaTassello(sfondo: Sfondo, lato: Float): Boolean {
        val b = tasselloBitmap
        val stessaSerie = b != null && tasselloSfondo == sfondo && tasselloColore == coloreRighe
        if (stessaSerie && (pizzicando || (lato <= tasselloPeriodo * 1.25f && lato >= tasselloPeriodo * 0.8f))) return true
        // La vecchia bitmap non si ricicla subito: puo' essere ancora usata dal nodo grafico
        // registrato in precedenza. La libera il garbage collector quando non serve piu'.
        pTassello.shader = null
        tasselloBitmap = null; tasselloShader = null; tasselloSfondo = null
        val px = lato.roundToInt().coerceIn(2, 256)
        val bmp = try {
            Bitmap.createBitmap(if (sfondo == Sfondo.RIGHE) 1 else px, px, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) { return false }
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = coloreRighe }
        val k = px / lato
        when (sfondo) {
            Sfondo.PUNTINI -> {
                p.style = Paint.Style.FILL
                val r = max(1.2f * densita, 1f * scala) * k
                c.drawCircle(px / 2f, px / 2f, r, p)
            }
            Sfondo.RIGHE -> {
                p.strokeWidth = 1f
                c.drawLine(0f, px / 2f, 1f, px / 2f, p)
            }
            Sfondo.QUADRETTI -> {
                p.strokeWidth = 1f
                c.drawLine(px / 2f, 0f, px / 2f, px.toFloat(), p)
                c.drawLine(0f, px / 2f, px.toFloat(), px / 2f, p)
            }
            else -> { bmp.recycle(); return false }
        }
        val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        tasselloBitmap = bmp; tasselloShader = shader; tasselloSfondo = sfondo
        tasselloColore = coloreRighe; tasselloPeriodo = px.toFloat()
        pTassello.shader = shader
        return true
    }

    private fun positiva(v: Float, m: Float): Float = ((v % m) + m) % m

    /**
     * Sfondo della lavagna, allineato alla tela: puntini, righe, quadretti o niente.
     * [origX], [origY] sono le coordinate schermo dell'angolo in alto a sinistra dell'area da
     * riempire, larga [larghezza] e alta [altezza] pixel: servono a registrare lo sfondo in
     * coordinate locali dentro il nodo grafico del contenuto.
     */
    private fun disegnaSfondoLavagna(
        canvas: Canvas, sfondo: Sfondo,
        origX: Float = tx, origY: Float = ty,
        larghezza: Float = width.toFloat(), altezza: Float = height.toFloat(),
    ) {
        pRighe.color = coloreRighe
        pPunti.color = coloreRighe
        val periodo = periodoElemento(sfondo)
        if (periodo <= 0f) return
        val lato = periodo * scala
        // A zoom molto basso puntini e righe sarebbero una macchia unita: si lasciano fuori.
        if (lato < if (sfondo == Sfondo.PUNTINI) 10f else 6f) return
        // Con elementi radi conviene disegnarli direttamente; altrimenti si usa il tassello ripetuto.
        if (lato <= 256f && preparaTassello(sfondo, lato)) {
            val k = lato / tasselloPeriodo
            val base = lato / 2f
            mTassello.setScale(k, k)
            mTassello.postTranslate(positiva(origX - base, lato), positiva(origY - base, lato))
            tasselloShader?.setLocalMatrix(mTassello)
            canvas.drawRect(0f, 0f, larghezza, altezza, pTassello)
            return
        }
        val sinistra = -origX / scala
        val alto = -origY / scala
        val destra = (larghezza - origX) / scala
        val basso = (altezza - origY) / scala
        when (sfondo) {
            Sfondo.PUNTINI -> {
                val r = max(1.2f * densita, 1f * scala)
                var wy = floor(alto / periodo) * periodo
                while (wy <= basso) {
                    var wx = floor(sinistra / periodo) * periodo
                    while (wx <= destra) {
                        canvas.drawCircle(origX + wx * scala, origY + wy * scala, r, pPunti)
                        wx += periodo
                    }
                    wy += periodo
                }
            }
            Sfondo.RIGHE -> {
                var wy = floor(alto / periodo) * periodo
                while (wy <= basso) {
                    val sy = origY + wy * scala
                    canvas.drawLine(0f, sy, larghezza, sy, pRighe)
                    wy += periodo
                }
            }
            Sfondo.QUADRETTI -> {
                var wx = floor(sinistra / periodo) * periodo
                while (wx <= destra) {
                    val sx = origX + wx * scala
                    canvas.drawLine(sx, 0f, sx, altezza, pRighe)
                    wx += periodo
                }
                var wy = floor(alto / periodo) * periodo
                while (wy <= basso) {
                    val sy = origY + wy * scala
                    canvas.drawLine(0f, sy, larghezza, sy, pRighe)
                    wy += periodo
                }
            }
            else -> return
        }
    }

    /**
     * Riquadro A4 di riferimento: la zona della tela che sta in una pagina stampata.
     * [offsetX], [offsetY] sono le coordinate schermo dell'origine del canvas: servono a
     * registrare il riquadro in coordinate locali dentro il nodo grafico del contenuto.
     */
    private fun disegnaRiquadroA4(canvas: Canvas, carta: Int, offsetX: Float = 0f, offsetY: Float = 0f) {
        val w = LARGHEZZA * scala
        if (w < 90f) return
        val h = Lavagna.ALTEZZA_MINIMA * scala
        rett.set(tx, ty, tx + w, ty + h)
        // Il bordo e la scritta devono leggersi sia su carta chiara sia su carta scura.
        val scuro = Color.red(carta) * 0.299f + Color.green(carta) * 0.587f + Color.blue(carta) * 0.114f < 128f
        pA4.color = if (scuro) Color.argb(150, 220, 216, 200) else Color.rgb(150, 146, 130)
        pTestoA4.color = if (scuro) Color.argb(200, 230, 226, 210) else Color.rgb(120, 116, 100)
        val salvato = if (offsetX != 0f || offsetY != 0f) canvas.save() else -1
        if (salvato >= 0) canvas.translate(-offsetX, -offsetY)
        canvas.drawRect(rett, pA4)
        if (w >= 180f) {
            val x = max(rett.left, 0f) + 8f * densita
            val y = max(rett.top, spazioSopra) + 16f * densita
            // La scritta si disegna solo se cade dentro lo schermo.
            if (rett.right > 0f && rett.bottom > 0f && x < rett.right && y < rett.bottom) canvas.drawText("A4", x, y, pTestoA4)
        }
        if (salvato >= 0) canvas.restoreToCount(salvato)
    }

    /** Oggetti della lavagna che toccano la [finestra] (riquadro in coordinate della tela). */
    private fun oggettiVisibili(p: PaginaViva, finestra: FloatArray): List<Oggetto> {
        val lista = synchronized(p) { ArrayList(p.oggetti) }
        if (lista.isEmpty()) return emptyList()
        return lista.filter { o ->
            val r = DisegnoOggetti.riquadro(o)
            r.right >= finestra[0] && r.left <= finestra[2] && r.bottom >= finestra[1] && r.top <= finestra[3]
        }
    }

    /** Disegna direttamente oggetti e tratti visibili, senza cache (canvas senza GPU o durante lo zoom). */
    private fun disegnaContenutoDiretto(canvas: Canvas, p: PaginaViva, finestra: FloatArray) {
        m.setScale(scala, scala)
        m.postTranslate(tx, ty)
        disegnaOggetti(canvas, oggettiVisibili(p, finestra), m, oggettiNascosti)
        disegnaTrattiSu(canvas, p, m, finestra)
    }

    internal fun disegnaPagine(canvas: Canvas, d: Documento) {
        pRighe.color = coloreRighe
        pPunti.color = coloreRighe
        for (i in pagineVisibili()) {
            val p = d.pagine[i]
            val cima = cimaPagina(i)
            val sx = tx
            val sy = ty + cima * scala
            val w = LARGHEZZA * scala
            val h = p.pagina.altezza * scala
            rett.set(sx, sy, sx + w, sy + h)
            val colorCarta = if (p.pagina.colore != 0) p.pagina.colore else colorePagina
            pCarta.color = colorCarta
            pCartaPiatta.color = colorCarta
            if (!soloAnnotazioni) {
                // L'ombra e' una sfocatura grande quanto la pagina, ridisegnata a ogni fotogramma: la si fa solo se un bordo si vede.
                val margine = 16f * densita
                val copre = rett.left < -margine && rett.top < -margine && rett.right > width + margine && rett.bottom > height + margine
                canvas.drawRect(rett, if (copre || !mostraOmbraCarta) pCartaPiatta else pCarta)
            }

            val s = canvas.save()
            canvas.clipRect(rett)
            val pdfPagina = p.pagina.pdfPagina
            // Nel lettore nuovo il PDF è disegnato da un livello sottostante, non da questa vista.
            val bmp: Bitmap? = if (!soloAnnotazioni && pdfPagina >= 0 && disegnaPdf) pdf?.immagine(pdfPagina, w.toInt()) else null
            // Righe e quadretti si registrano una volta sola nella cache della pagina (insieme ai tratti), invece di
            // ridisegnare centinaia di linee a ogni fotogramma di scorrimento e zoom.
            val sfondoNellaCache = !soloAnnotazioni && bmp == null && pdfPagina < 0 && p.caricata && canvas.isHardwareAccelerated
            if (!soloAnnotazioni) {
                if (bmp != null) canvas.drawBitmap(bmp, null, rett, pBitmap)
                else if (!sfondoNellaCache) disegnaSfondo(canvas, p.pagina.sfondo, sx, sy, p.pagina.altezza)
                if (pdfPagina >= 0 && disegnaPdf && bmp == null) disegnaCaricamentoPdf(canvas, rett)
            }

            if (p.caricata) disegnaTratti(canvas, p, sx, sy, sfondoNellaCache)
            evidenziato?.let { (pi, r) ->
                if (pi == i) {
                    val q = rettEvidenzia
                    q.set(sx + r.left * scala, sy + r.top * scala, sx + r.right * scala, sy + r.bottom * scala)
                    val raggio = 10f * densita
                    pEvidenzia.style = Paint.Style.FILL; pEvidenzia.color = coloreAccento; pEvidenzia.alpha = 48
                    canvas.drawRoundRect(q, raggio, raggio, pEvidenzia)
                    pEvidenzia.style = Paint.Style.STROKE; pEvidenzia.strokeWidth = 3f * densita; pEvidenzia.alpha = 220
                    canvas.drawRoundRect(q, raggio, raggio, pEvidenzia)
                }
            }
            canvas.restoreToCount(s)
        }
    }

    /** Indicatore temporaneo sul PDF finche' PdfRenderer non consegna la prima bitmap. */
    private fun disegnaCaricamentoPdf(canvas: Canvas, pagina: RectF) {
        val area = rettPdf
        area.set(
            max(pagina.left, 0f),
            max(pagina.top, spazioSopra),
            min(pagina.right, width.toFloat()),
            min(pagina.bottom, (height - spazioSotto).toFloat()),
        )
        if (area.width() < 48f * densita || area.height() < 48f * densita) return
        val cx = area.centerX()
        val cy = area.centerY() - 8f * densita
        val r = 14f * densita
        pCaricamentoPdf.color = coloreAccento
        pTestoCaricamentoPdf.color = Color.DKGRAY
        rettPdf.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(rettPdf, -90f, 275f, false, pCaricamentoPdf)
        canvas.drawText("Caricamento PDF…", cx, cy + r + 26f * densita, pTestoCaricamentoPdf)
    }

    /** La pagina tratteggiata che compare tirando oltre la fine della nota. */
    private fun disegnaPaginaNuova(c: Canvas, d: Documento) {
        val progresso = (tirata / sogliaTirata).coerceIn(0f, 1f)
        val pronta = progresso >= 1f
        val cima = ty + cimaPagina(d.pagine.size) * scala
        val w = LARGHEZZA * scala
        val h = (d.pagine.lastOrNull()?.pagina?.altezza ?: it.frumorn.tratto.data.Foglio.ALTEZZA) * scala
        val r = 4f * densita
        rett.set(tx, cima, tx + w, cima + h)
        if (pronta) {
            pFantasmaPieno.color = coloreAccento; pFantasmaPieno.alpha = 26
            c.drawRoundRect(rett, r, r, pFantasmaPieno)
        }
        pFantasma.color = coloreAccento; pFantasma.alpha = (90 + 165 * progresso).toInt()
        c.drawRoundRect(rett, r, r, pFantasma)
        // Il segno "+" e la scritta stanno al centro della parte di pagina che si vede.
        val basso = min(cima + h, height + tirata)
        val cy = (cima + basso) / 2f - 10 * densita
        val cx = tx + w / 2f
        val raggio = 20 * densita
        pSegno.color = coloreAccento; pSegno.alpha = pFantasma.alpha
        c.save()
        c.rotate(90f * progresso, cx, cy)
        c.drawCircle(cx, cy, raggio, pSegno)
        c.drawLine(cx - 0.45f * raggio, cy, cx + 0.45f * raggio, cy, pSegno)
        c.drawLine(cx, cy - 0.45f * raggio, cx, cy + 0.45f * raggio, pSegno)
        c.restore()
        pTesto.color = coloreAccento; pTesto.alpha = pFantasma.alpha
        val testo = if (pronta) "Rilascia per aggiungere una pagina" else "Continua a tirare per una pagina nuova"
        c.drawText(testo, cx, cy + raggio + 26 * densita, pTesto)
    }

    /** LRU: al massimo 8 modelli (sfondo, altezza) in memoria; i piu' vecchi si rifanno quando servono. */
    private val cacheModelli = LinkedHashMap<Pair<Sfondo, Float>, FloatArray>(16, 0.75f, true)

    private fun lineeModello(sfondo: Sfondo, altezza: Float): FloatArray {
        val chiave = sfondo to altezza
        cacheModelli[chiave]?.let { return it }
        val l = it.frumorn.tratto.pdf.lineeSfondo(sfondo, altezza)
        cacheModelli[chiave] = l
        while (cacheModelli.size > 8) {
            val it = cacheModelli.entries.iterator()
            if (!it.hasNext()) break
            it.next()
            it.remove()
        }
        return l
    }

    private fun disegnaSfondo(c: Canvas, sfondo: Sfondo, sx: Float, sy: Float, altezza: Float) {
        when (sfondo) {
            Sfondo.BIANCO -> Unit
            Sfondo.RIGHE -> {
                var y = RIGHE_INIZIO
                while (y < altezza - 40f) {
                    val py = sy + y * scala
                    c.drawLine(sx + 60f * scala, py, sx + (LARGHEZZA - 60f) * scala, py, pRighe)
                    y += PASSO_RIGHE
                }
            }
            Sfondo.QUADRETTI -> {
                var x = PASSO_QUADRETTI
                while (x < LARGHEZZA) { c.drawLine(sx + x * scala, sy, sx + x * scala, sy + altezza * scala, pRighe); x += PASSO_QUADRETTI }
                var y = PASSO_QUADRETTI
                while (y < altezza) { c.drawLine(sx, sy + y * scala, sx + LARGHEZZA * scala, sy + y * scala, pRighe); y += PASSO_QUADRETTI }
            }
            Sfondo.CORNELL, Sfondo.AGENDA, Sfondo.PLANNER -> {
                val l = lineeModello(sfondo, altezza)
                var i = 0
                while (i < l.size) { c.drawLine(sx + l[i] * scala, sy + l[i + 1] * scala, sx + l[i + 2] * scala, sy + l[i + 3] * scala, pRighe); i += 4 }
            }
            Sfondo.PUNTINI -> {
                val r = max(1.2f * densita, 1.1f * scala)
                var y = PASSO_QUADRETTI
                while (y < altezza) {
                    var x = PASSO_QUADRETTI
                    while (x < LARGHEZZA) { c.drawCircle(sx + x * scala, sy + y * scala, r, pPunti); x += PASSO_QUADRETTI }
                    y += PASSO_QUADRETTI
                }
            }
        }
    }

    /** Oggetti e tratti della pagina: gli oggetti sotto, l'inchiostro sopra, tutto nello stesso RenderNode. */
    private fun disegnaTratti(canvas: Canvas, p: PaginaViva, sx: Float, sy: Float, conSfondo: Boolean = false) {
        if (!canvas.isHardwareAccelerated) {
            m.setScale(scala, scala); m.postTranslate(sx, sy)
            disegnaOggettiSu(canvas, p, m)
            disegnaTrattiSu(canvas, p, m)
            return
        }
        val c = cache.getOrPut(p) { CachePagina(RenderNode("pagina"), RenderNode("recenti")) }
        val scalaDiversa = abs(c.scala - scala) > 0.001f
        val tratti = synchronized(p) { p.tratti.size }
        val cambiata = c.versione != p.versione
        // Si rifa' tutta la pagina se e' cambiato altro che un tratto aggiunto in coda, se la scala e' cambiata a zoom
        // fermo, o se i recenti sono troppi (si fondono nel nodo principale). hasDisplayList: quando l'app va in secondo
        // piano il sistema puo' liberare i nodi grafici, e al ritorno vanno ridisegnati anche se la pagina non e' cambiata.
        val completa = c.daRifare || c.struttura != p.struttura || (scalaDiversa && (!pizzicando || cambiata)) ||
            !c.nodo.hasDisplayList() || (c.haRecente && !c.recente.hasDisplayList()) ||
            c.conSfondo != conSfondo || (conSfondo && c.sfondo != p.pagina.sfondo) || tratti - c.inBase > MAX_TRATTI_RECENTI
        val w = (LARGHEZZA * scala).toInt().coerceAtLeast(1)
        val h = (p.pagina.altezza * scala).toInt().coerceAtLeast(1)
        if (completa) {
            if (BuildConfig.DEBUG) android.util.Log.d("TrattoPerf", "cache pagina COMPLETA ${nomePerf()}: tratti=$tratti daRifare=${c.daRifare} struttura=${c.struttura != p.struttura} scala=$scalaDiversa recenti=${tratti - c.inBase}")
            c.nodo.setPosition(0, 0, w, h)
            val rc = c.nodo.beginRecording(w, h)
            m.setScale(scala, scala)
            if (conSfondo) disegnaSfondo(rc, p.pagina.sfondo, 0f, 0f, p.pagina.altezza)
            disegnaOggettiSu(rc, p, m)
            synchronized(p) {
                c.inBase = p.tratti.size
                disegnaTrattiSu(rc, p, m)
            }
            c.nodo.endRecording()
            if (c.haRecente) { c.recente.discardDisplayList(); c.haRecente = false }
            c.versione = p.versione
            c.struttura = p.struttura
            c.scala = scala
            c.sfondo = p.pagina.sfondo
            c.conSfondo = conSfondo
            c.daRifare = false
        } else if (cambiata) {
            // Solo tratti nuovi in coda: si registrano da soli, il resto della pagina resta com'e'.
            c.recente.setPosition(0, 0, w, h)
            val rc = c.recente.beginRecording(w, h)
            m.setScale(scala, scala)
            disegnaTrattiDa(rc, p, m, c.inBase)
            c.recente.endRecording()
            c.haRecente = true
            c.versione = p.versione
        }
        val s = canvas.save()
        canvas.translate(sx, sy)
        if (abs(c.scala - scala) > 0.001f) canvas.scale(scala / c.scala, scala / c.scala)
        canvas.drawRenderNode(c.nodo)
        if (c.haRecente) canvas.drawRenderNode(c.recente)
        canvas.restoreToCount(s)
    }

    /** Disegna solo i tratti dall'indice [da] in poi (quelli aggiunti dopo l'ultima registrazione completa della pagina). */
    private fun disegnaTrattiDa(canvas: Canvas, p: PaginaViva, t: Matrix, da: Int, finestra: FloatArray? = null) {
        val nascosti = nascosti
        val s = canvas.save()
        canvas.concat(t)
        synchronized(p) {
            for (i in da until p.tratti.size) {
                val tr = p.tratti[i]
                if (tr.id in nascosti) continue
                if (finestra != null) {
                    val b = p.scatola(tr)
                    if (b[0] > finestra[2] || b[2] < finestra[0] || b[1] > finestra[3] || b[3] < finestra[1]) continue
                }
                val st = p.stroke(tr) ?: continue
                renderer.draw(canvas, st, t)
            }
        }
        canvas.restoreToCount(s)
    }

    /**
     * Disegna i tratti della pagina con la trasformazione pagina -> canvas [t].
     * Con [finestra] (coordinate della tela, vedi la lavagna) salta i tratti che non la toccano.
     */
    fun disegnaTrattiSu(canvas: Canvas, p: PaginaViva, t: Matrix, finestra: FloatArray? = null) {
        val nascosti = nascosti
        val s = canvas.save()
        canvas.concat(t)
        synchronized(p) {
            if (finestra == null) {
                // Prima gli evidenziatori, poi il resto: l'evidenziatore resta sotto l'inchiostro.
                for (passata in 0..1) {
                    for (tr in p.tratti) {
                        if ((tr.penna == Penna.EVIDENZIATORE) != (passata == 0)) continue
                        if (tr.id in nascosti) continue
                        val st = p.stroke(tr) ?: continue
                        renderer.draw(canvas, st, t)
                    }
                }
            } else {
                // Lavagna: si controlla una volta sola quali tratti cadono nella finestra, poi si disegna.
                val evidenziatori = ArrayList<Tratto>()
                val altri = ArrayList<Tratto>()
                for (tr in p.tratti) {
                    if (tr.id in nascosti) continue
                    val b = p.scatola(tr)
                    if (b[0] > finestra[2] || b[2] < finestra[0] || b[1] > finestra[3] || b[3] < finestra[1]) continue
                    if (tr.penna == Penna.EVIDENZIATORE) evidenziatori += tr else altri += tr
                }
                for (tr in evidenziatori) {
                    val st = p.stroke(tr) ?: continue
                    renderer.draw(canvas, st, t)
                }
                for (tr in altri) {
                    val st = p.stroke(tr) ?: continue
                    renderer.draw(canvas, st, t)
                }
            }
        }
        canvas.restoreToCount(s)
    }

    /** Disegna gli oggetti della pagina (tranne i nascosti) con la trasformazione pagina -> canvas [t]. */
    fun disegnaOggettiSu(canvas: Canvas, p: PaginaViva, t: Matrix) {
        val lista = synchronized(p) { if (p.oggetti.isEmpty()) return; ArrayList(p.oggetti) }
        disegnaOggetti(canvas, lista, t, oggettiNascosti)
    }

    /** Disegna [oggetti] con la trasformazione pagina -> canvas [t] (anche quelli fuori pagina, come la selezione che si sposta). */
    fun disegnaOggetti(canvas: Canvas, oggetti: List<it.frumorn.tratto.data.Oggetto>, t: Matrix, nascosti: Set<String> = emptySet()) {
        val d = documento ?: return
        val scalaPx = t.mapRadius(1f)
        val s = canvas.save()
        canvas.concat(t)
        DisegnoOggetti.disegna(
            canvas, oggetti, nascosti,
            immagine = { im -> immagini.bitmap(d.fileImmagine(im.file), im.larghezza * scalaPx) },
            impaginato = { Impaginazione.impaginato(it) },
        )
        canvas.restoreToCount(s)
    }

    fun disegnaStroke(canvas: Canvas, stroke: androidx.ink.strokes.Stroke, t: Matrix) {
        val s = canvas.save()
        canvas.concat(t)
        renderer.draw(canvas, stroke, t)
        canvas.restoreToCount(s)
    }

    fun dimenticaCache() {
        cache.values.forEach { it.nodo.discardDisplayList(); it.recente.discardDisplayList() }
        cache.clear()
        cacheLavagna?.let { it.nodo.discardDisplayList(); it.recente.discardDisplayList(); it.valida = false; it.haRecente = false }
        areaLavagnaCache = null
    }

    companion object {
        /** Oltre questo numero di tratti nuovi, i recenti si fondono nella cache principale della pagina. */
        private const val MAX_TRATTI_RECENTI = 40
        const val LARGHEZZA = 1000f
        const val SPAZIO = 36f
        const val MARGINE_ALTO = 24f
        const val MARGINE_BASSO = 220f
        const val PASSO_RIGHE = 38f
        const val RIGHE_INIZIO = 120f
        const val PASSO_QUADRETTI = 24f
        /** Limiti aperti della lavagna infinita: non c'e' un bordo oltre cui non si puo' scorrere. */
        private val LIBERO = -1e9f..1e9f
    }
}
