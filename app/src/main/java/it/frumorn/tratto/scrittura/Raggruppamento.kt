package it.frumorn.tratto.scrittura

import it.frumorn.tratto.data.Tratto
import kotlin.math.hypot
import kotlin.math.max

/**
 * Raggruppamento geometrico dei tratti per il doppio tocco (senza dipendenze Android: si prova
 * sulla JVM).
 *
 * Il percorso del lazo non usa questo oggetto. Il doppio tocco prende la riga toccata e la passa
 * al riconoscimento come una frase continua. I livelli sono tre, distinti:
 *
 *  1. lettere: i tratti di una stessa lettera (per esempio gambo e semicerchio di una P, oppure
 *     un'asta e la sua barra) si toccano o si sovrappongono, quindi finiscono nello stesso gruppo;
 *     puntini, accenti e virgole sono segni piccoli e si attaccano alla lettera piu' vicina;
 *  2. parole: due lettere fanno parole diverse solo se il vuoto orizzontale supera una soglia
 *     proporzionale all'altezza tipica dei tratti (primo quartile), non una distanza fissa;
 *  3. frase: una riga contiene piu' parole e il doppio tocco prende tutta la riga, cosi' il testo
 *     mantiene la struttura della frase. [componiFrase] e [componiTesto] uniscono le parole con un
 *     solo spazio e separano le righe con un a capo, senza spazi arbitrari dentro le parole.
 *
 * Le pause tra un tratto e l'altro non entrano nel calcolo: contano solo forma e posizione.
 */
internal object Raggruppamento {
    /** Sotto questa frazione dell'altezza tipica un tratto e' un segno piccolo (puntino, accento). */
    private const val PICCOLO = 0.4f

    /** Due righe candidate con una sovrapposizione verticale maggiore di questa sono la stessa riga. */
    private const val UNIONE_RIGHE = 0.6f

    /** Tolleranza orizzontale per unire i tratti di una stessa lettera, in altezze tipiche. */
    private const val SOGLIA_LETTERA = 0.08f

    /** Vuoto orizzontale, in multipli dell'altezza tipica, che separa due parole. */
    private const val SOGLIA_PAROLA = 0.75f

    class Scatola(val sinistra: Float, val alto: Float, val destra: Float, val basso: Float) {
        val larghezza: Float get() = destra - sinistra
        val altezza: Float get() = basso - alto
    }

    class Lettera(
        val tratti: List<Tratto>,
        val sinistra: Float,
        val alto: Float,
        val destra: Float,
        val basso: Float,
    ) {
        val larghezza: Float get() = destra - sinistra
        val altezza: Float get() = basso - alto
    }

    class Parola(
        val tratti: List<Tratto>,
        val sinistra: Float,
        val alto: Float,
        val destra: Float,
        val basso: Float,
    ) {
        val larghezza: Float get() = destra - sinistra
        val altezza: Float get() = basso - alto
    }

    class Riga(
        val tratti: List<Tratto>,
        val lettere: List<Lettera>,
        val parole: List<Parola>,
        val sinistra: Float,
        val alto: Float,
        val destra: Float,
        val basso: Float,
    ) {
        val larghezza: Float get() = destra - sinistra
        val altezza: Float get() = basso - alto
    }

    class Selezione(val tratti: List<Tratto>, val riga: Riga)

    fun scatola(t: Tratto): Scatola? {
        if (t.quanti == 0) return null
        val p = t.punti
        var sx = Float.MAX_VALUE; var sy = Float.MAX_VALUE
        var dx = -Float.MAX_VALUE; var dy = -Float.MAX_VALUE
        for (i in 0 until t.quanti) {
            val o = i * Tratto.CAMPI
            val x = p[o]; val y = p[o + 1]
            if (x < sx) sx = x
            if (x > dx) dx = x
            if (y < sy) sy = y
            if (y > dy) dy = y
        }
        return Scatola(sx, sy, dx, dy)
    }

    /** Tutte le righe con le loro lettere e parole, nell'ordine dato dai tratti. */
    fun raggruppa(tratti: List<Tratto>): List<Riga> {
        val validi = tratti.filter { it.quanti > 0 && scatola(it) != null }
        if (validi.isEmpty()) return emptyList()
        val ordine = HashMap<Long, Int>(validi.size)
        validi.forEachIndexed { i, t -> ordine[t.id] = i }

        // Righe iniziali da Righe.dividi (gia' testato per aste e code che si toccano).
        val base = Righe.dividi(validi).mapNotNull { r -> riquadro(r.tratti)?.let { r.tratti to it } }
        if (base.isEmpty()) return emptyList()

        // Unione delle righe che si sovrappongono molto in verticale (parti di una stessa lettera).
        val padre = IntArray(base.size) { it }
        fun trova(x: Int): Int {
            var a = x
            while (padre[a] != a) { padre[a] = padre[padre[a]]; a = padre[a] }
            return a
        }
        fun unisci(a: Int, b: Int) {
            val ra = trova(a); val rb = trova(b)
            if (ra != rb) padre[rb] = ra
        }
        for (i in base.indices) for (j in i + 1 until base.size) {
            val a = base[i].second; val b = base[j].second
            val sovrapposizione = kotlin.math.min(a.basso, b.basso) - max(a.alto, b.alto)
            val minore = kotlin.math.min(a.altezza, b.altezza)
            if (minore > 0f && sovrapposizione > UNIONE_RIGHE * minore) unisci(i, j)
        }
        val gruppi = LinkedHashMap<Int, MutableList<Tratto>>()
        for (i in base.indices) {
            gruppi.getOrPut(trova(i)) { ArrayList() }.addAll(base[i].first)
        }
        return gruppi.values.map { trattiRiga ->
            // Ordine di scrittura (quello del documento), non quello spaziale.
            val ordinati = trattiRiga.sortedBy { ordine[it.id] ?: Int.MAX_VALUE }
            val r = riquadro(ordinati) ?: return@map null
            val (lettere, parole) = dividiRiga(ordinati)
            Riga(
                tratti = ordinati,
                lettere = lettere,
                parole = parole,
                sinistra = r.sinistra, alto = r.alto, destra = r.destra, basso = r.basso,
            )
        }.filterNotNull()
    }

    /**
     * La riga sotto ([px], [py]) in coordinate di pagina, o null se il tocco e' lontano dalla
     * scrittura. Restituisce tutti i tratti della riga (parole, puntini e accenti compresi)
     * nell'ordine di scrittura: il doppio tocco legge una frase continua, non una parola sola.
     */
    fun seleziona(tratti: List<Tratto>, px: Float, py: Float): Selezione? {
        val righe = raggruppa(tratti)
        if (righe.isEmpty()) return null
        fun distanza(r: Riga): Float {
            val dx = maxOf(r.sinistra - px, px - r.destra, 0f)
            val dy = maxOf(r.alto - py, py - r.basso, 0f)
            return hypot(dx.toDouble(), dy.toDouble()).toFloat()
        }
        val riga = righe.minByOrNull { distanza(it) } ?: return null
        val margine = max(riga.altezza, 12f)
        if (distanza(riga) > margine) return null
        return Selezione(riga.tratti, riga)
    }

    /** Unisce le parole di una riga con un solo spazio; niente spazi dentro le parole. */
    fun componiFrase(parole: List<String>): String =
        parole.map { normalizzaRiga(it) }.filter { it.isNotEmpty() }.joinToString(" ")

    /** Compone le righe di una frase o di piu' frasi: parole con uno spazio, righe con un a capo. */
    fun componiTesto(righe: List<List<String>>): String =
        righe.map { componiFrase(it) }.filter { it.isNotEmpty() }.joinToString("\n")

    /** Toglie a capo e spazi in eccesso dal testo di una sola riga. */
    fun normalizzaRiga(testo: String): String =
        testo.replace(Regex("\\s+"), " ").trim()

    private fun riquadro(tratti: List<Tratto>): Scatola? {
        var sx = Float.MAX_VALUE; var sy = Float.MAX_VALUE
        var dx = -Float.MAX_VALUE; var dy = -Float.MAX_VALUE
        var trovato = false
        for (t in tratti) {
            val s = scatola(t) ?: continue
            trovato = true
            if (s.sinistra < sx) sx = s.sinistra
            if (s.alto < sy) sy = s.alto
            if (s.destra > dx) dx = s.destra
            if (s.basso > dy) dy = s.basso
        }
        return if (trovato) Scatola(sx, sy, dx, dy) else null
    }

    private fun dividiRiga(tratti: List<Tratto>): Pair<List<Lettera>, List<Parola>> {
        val scatole = tratti.mapNotNull { t -> scatola(t)?.let { t to it } }
        if (scatole.isEmpty()) return emptyList<Lettera>() to emptyList()

        val altezze = scatole.map { it.second.altezza }.filter { it > 0f }
        val hTipica = (if (altezze.isEmpty()) 1f else Righe.mediana(altezze)).coerceAtLeast(0.001f)
        val sogliaPiccolo = PICCOLO * hTipica
        fun piccolo(s: Scatola) = s.altezza < sogliaPiccolo && s.larghezza < sogliaPiccolo
        val (principali, piccoli) = scatole.partition { !piccolo(it.second) }
            .let { (a, b) -> if (a.isEmpty()) scatole to emptyList() else a to b }

        val altezzePrincipali = principali.map { it.second.altezza }.filter { it >= 0.25f * hTipica }
        val hUnita = (if (altezzePrincipali.isEmpty()) hTipica
        else quartileInferiore(altezzePrincipali)).coerceAtLeast(0.001f)
        val sogliaLettera = SOGLIA_LETTERA * hUnita
        val sogliaParola = SOGLIA_PAROLA * hUnita

        // 1. Lettere: i tratti principali che si toccano o si sovrappongono orizzontalmente.
        val ordX = principali.sortedWith(Comparator { a, b ->
            val perX = a.second.sinistra.compareTo(b.second.sinistra)
            if (perX != 0) perX else a.second.alto.compareTo(b.second.alto)
        })
        val gruppiLettera = ArrayList<MutableList<Pair<Tratto, Scatola>>>()
        var destraLettera = 0f
        for (e in ordX) {
            if (gruppiLettera.isEmpty() || e.second.sinistra - destraLettera > sogliaLettera) {
                gruppiLettera.add(ArrayList())
                destraLettera = e.second.destra
            } else {
                destraLettera = max(destraLettera, e.second.destra)
            }
            gruppiLettera.last().add(e)
        }

        // Puntini, accenti e virgole vanno alla lettera orizzontalmente piu' vicina.
        for (p in piccoli) {
            val s = p.second
            var migliore = 0
            var miglioreDist = Float.MAX_VALUE
            for ((i, g) in gruppiLettera.withIndex()) {
                val sx = g.minOf { it.second.sinistra }
                val dx = g.maxOf { it.second.destra }
                val dist = maxOf(sx - s.destra, s.sinistra - dx, 0f)
                if (dist < miglioreDist) { miglioreDist = dist; migliore = i }
            }
            gruppiLettera[migliore].add(p)
        }

        val lettere = gruppiLettera.mapNotNull { g ->
            val ids = g.mapTo(HashSet()) { it.first.id }
            val sel = tratti.filter { it.id in ids }
            if (sel.isEmpty()) return@mapNotNull null
            val r = riquadro(sel) ?: return@mapNotNull null
            Lettera(sel, r.sinistra, r.alto, r.destra, r.basso)
        }.sortedBy { it.sinistra }

        // 2. Parole: si uniscono le lettere finche' il vuoto non supera la soglia.
        val gruppiParola = ArrayList<MutableList<Lettera>>()
        var destraParola = 0f
        for (l in lettere) {
            if (gruppiParola.isEmpty() || l.sinistra - destraParola > sogliaParola) {
                gruppiParola.add(ArrayList())
                destraParola = l.destra
            } else {
                destraParola = max(destraParola, l.destra)
            }
            gruppiParola.last().add(l)
        }

        // Ordine di scrittura: si filtra la lista originale per gli id della parola.
        val parole = gruppiParola.mapNotNull { g ->
            val ids = g.flatMap { it.tratti }.mapTo(HashSet()) { it.id }
            val sel = tratti.filter { it.id in ids }
            if (sel.isEmpty()) return@mapNotNull null
            val r = riquadro(sel) ?: return@mapNotNull null
            Parola(sel, r.sinistra, r.alto, r.destra, r.basso)
        }.sortedBy { it.sinistra }
        return lettere to parole
    }

    /** Primo quarto di una lista di valori (semplice, senza allocare un array di oggetti). */
    private fun quartileInferiore(valori: List<Float>): Float {
        if (valori.isEmpty()) return 0f
        val s = valori.sorted()
        val i = ((s.size - 1) * 0.25f).toInt()
        return s[i]
    }
}
