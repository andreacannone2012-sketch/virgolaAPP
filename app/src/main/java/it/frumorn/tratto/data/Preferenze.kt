package it.frumorn.tratto.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.json.JSONObject
import it.frumorn.tratto.editor.ImpostazioniPenna
import it.frumorn.tratto.editor.ModoGomma
import it.frumorn.tratto.editor.StatoStrumenti
import it.frumorn.tratto.editor.Strumento
import it.frumorn.tratto.scrittura.Stile
import it.frumorn.tratto.ui.theme.Tema

/** Come ordinare le note nella libreria. */
enum class OrdineNote(val nome: String) { RECENTI("Modificate di recente"), CREAZIONE("Data di creazione"), TITOLO("Titolo") }

/** Con cosa si tocca due volte una riga scritta a mano per trasformarla in testo. */
enum class DoppioTocco { NESSUNO, PENNA, MANO }

enum class DoppioClic { NUOVA_NOTA, GOMMA, NIENTE }

/** Vista del libro conservata per riprendere la stessa porzione della pagina dopo la chiusura. */
data class VistaLibroSalvata(
    val zoomRelativo: Float,
    val centroX: Float,
    val centroY: Float,
)

/** Impostazioni dell'app, osservabili da Compose e salvate subito. */
class Preferenze(context: Context) {
    private val contesto = context.applicationContext
    private val sp = context.getSharedPreferences("impostazioni", Context.MODE_PRIVATE)

    var tema by mutableStateOf(runCatching { Tema.valueOf(sp.getString("tema", null)!!) }.getOrDefault(Tema.SISTEMA))
        private set
    var sensibilita by mutableStateOf(sp.getFloat("sensibilita", 1f))
        private set
    var disegnaConDita by mutableStateOf(sp.getBoolean("dita", false))
        private set
    /** Luminosita' ferma mentre si scrive (vedi ui/LuceStabile). */
    var luceStabile by mutableStateOf(sp.getBoolean("luce_stabile", true))
        private set
    var ordineNote by mutableStateOf(runCatching { OrdineNote.valueOf(sp.getString("ordineNote", null)!!) }.getOrDefault(OrdineNote.RECENTI))
        private set
    fun impostaOrdineNote(v: OrdineNote) { ordineNote = v; sp.edit { putString("ordineNote", v.name) } }
    /** Finito un gesto con la gomma scelta nella barra, si torna alla penna. */
    var gommaUnaVolta by mutableStateOf(sp.getBoolean("gommaUnaVolta", true))
        private set
    /** Libri: ogni PDF si apre direttamente come libro. Qui restano gli id dei PDF che si e' scelto di leggere come foglio normale. */
    private val pdfNormali: MutableSet<String> = sp.getStringSet("pdf_normali", emptySet())!!.toMutableSet()
    fun apriComeLibro(id: String): Boolean = id !in pdfNormali
    fun impostaApriComeLibro(id: String, v: Boolean) {
        if (v) pdfNormali.remove(id) else pdfNormali.add(id)
        sp.edit { putStringSet("pdf_normali", pdfNormali.toSet()) }
    }
    /** L'ultima pagina letta di un libro (da 0): riaprendolo si riparte da li'. */
    fun paginaLibro(id: String): Int = sp.getInt("libro_pagina_$id", 0)
    /** null = automatico in base all'orientamento; true = doppia; false = singola. */
    fun doppiaPaginaLibro(id: String): Boolean? {
        val chiave = "libro_doppia_$id"
        return if (sp.contains(chiave)) sp.getBoolean(chiave, false) else null
    }
    fun impostaDoppiaPaginaLibro(id: String, doppia: Boolean?) {
        val chiave = "libro_doppia_$id"
        sp.edit { if (doppia == null) remove(chiave) else putBoolean(chiave, doppia) }
    }
    fun salvaPaginaLibro(id: String, p: Int) { sp.edit { putInt("libro_pagina_$id", p); putLong("libro_letto_$id", System.currentTimeMillis()) } }
    /** Quando si e' letto un libro l'ultima volta (ms, 0 = mai): la libreria mette in cima quelli in corso. */
    fun ultimaLetturaLibro(id: String): Long = sp.getLong("libro_letto_$id", 0L)

    /**
     * Lo zoom è unico per libro; il punto centrale resta specifico della pagina, così si ritrova
     * la stessa porzione quando si torna su una pagina già letta. I valori sono relativi al fit.
     *
     * Migrazione: le versioni precedenti salvavano anche lo zoom per pagina. Se non esiste ancora
     * quello globale, si usa il valore della pagina aperta per inizializzarlo senza perdere lo stato.
     */
    fun vistaLibro(id: String, pagina: Int): VistaLibroSalvata? {
        val prefisso = "libro_vista_${id}_${pagina}_"
        val chiaveZoomLibro = "libro_zoom_${id}"
        val zoom = if (sp.contains(chiaveZoomLibro)) {
            sp.getFloat(chiaveZoomLibro, 1f).coerceIn(1f, 6f)
        } else {
            if (!sp.contains(prefisso + "zoom")) return null
            sp.getFloat(prefisso + "zoom", 1f).coerceIn(1f, 6f).also { primoZoom ->
                sp.edit { putFloat(chiaveZoomLibro, primoZoom) }
            }
        }
        return VistaLibroSalvata(
            zoomRelativo = zoom,
            centroX = sp.getFloat(prefisso + "x", 0.5f).coerceIn(0f, 1f),
            centroY = sp.getFloat(prefisso + "y", 0.5f).coerceIn(0f, 1f),
        )
    }

    fun salvaVistaLibro(id: String, pagina: Int, vista: VistaLibroSalvata) {
        val prefisso = "libro_vista_${id}_${pagina}_"
        sp.edit {
            putFloat("libro_zoom_${id}", vista.zoomRelativo.coerceIn(1f, 6f))
            putFloat(prefisso + "x", vista.centroX.coerceIn(0f, 1f))
            putFloat(prefisso + "y", vista.centroY.coerceIn(0f, 1f))
        }
    }

    fun pannelloAppuntiLibro(id: String): Boolean = sp.getBoolean("libro_appunti_aperto_$id", false)
    fun salvaPannelloAppuntiLibro(id: String, aperto: Boolean) {
        sp.edit { putBoolean("libro_appunti_aperto_$id", aperto) }
    }
    fun larghezzaAppuntiLibro(id: String): Float =
        sp.getFloat("libro_appunti_larghezza_$id", 440f).coerceIn(220f, 680f)
    fun salvaLarghezzaAppuntiLibro(id: String, dp: Float) {
        sp.edit { putFloat("libro_appunti_larghezza_$id", dp.coerceIn(220f, 680f)) }
    }
    /** Segnalibri di un libro (indici di pagina da 0) e scarto tra numeri del PDF e numeri stampati sulle pagine. */
    fun segnalibri(id: String): Set<Int> = sp.getStringSet("libro_segnalibri_$id", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
    fun salvaSegnalibri(id: String, v: Set<Int>) { sp.edit { putStringSet("libro_segnalibri_$id", v.map { it.toString() }.toSet()) } }

    /** Etichette facoltative dei segnalibri, conservate separatamente per non migrare il formato storico. */
    fun etichetteSegnalibri(id: String): Map<Int, String> = runCatching {
        val json = JSONObject(sp.getString("libro_segnalibri_etichette_$id", "{}") ?: "{}")
        buildMap {
            val chiavi = json.keys()
            while (chiavi.hasNext()) {
                val chiave = chiavi.next()
                val pagina = chiave.toIntOrNull() ?: continue
                val etichetta = json.optString(chiave).trim()
                if (etichetta.isNotEmpty()) put(pagina, etichetta)
            }
        }
    }.getOrDefault(emptyMap())

    fun salvaEtichettaSegnalibro(id: String, pagina: Int, valore: String) {
        val etichette = etichetteSegnalibri(id).toMutableMap()
        val pulita = valore.trim().take(60)
        if (pulita.isEmpty()) etichette.remove(pagina) else etichette[pagina] = pulita
        val json = JSONObject()
        etichette.forEach { (indice, etichetta) -> json.put(indice.toString(), etichetta) }
        sp.edit { putString("libro_segnalibri_etichette_$id", json.toString()) }
    }

    /** Destinazione effettiva nel PDF per i segnalibri creati con lo strumento (pagina nota -> pagina PDF). */
    fun destinazioniSegnalibri(id: String): Map<Int, Int> = runCatching {
        val json = JSONObject(sp.getString("libro_segnalibri_pdf_$id", "{}") ?: "{}")
        buildMap {
            val chiavi = json.keys()
            while (chiavi.hasNext()) {
                val chiave = chiavi.next()
                val pagina = chiave.toIntOrNull() ?: continue
                val pdf = json.optInt(chiave, -1)
                if (pdf >= 0) put(pagina, pdf)
            }
        }
    }.getOrDefault(emptyMap())

    private fun salvaDestinazioniSegnalibri(id: String, mappa: Map<Int, Int>) {
        val json = JSONObject()
        mappa.forEach { (indice, pdf) -> json.put(indice.toString(), pdf) }
        sp.edit { putString("libro_segnalibri_pdf_$id", json.toString()) }
    }

    fun salvaDestinazioneSegnalibro(id: String, pagina: Int, pdfPagina: Int) {
        val mappa = destinazioniSegnalibri(id).toMutableMap()
        if (pdfPagina >= 0) mappa[pagina] = pdfPagina else mappa.remove(pagina)
        salvaDestinazioniSegnalibri(id, mappa)
    }

    fun rimuoviDestinazioneSegnalibro(id: String, pagina: Int) {
        val mappa = destinazioniSegnalibri(id).toMutableMap()
        if (mappa.remove(pagina) != null) salvaDestinazioniSegnalibri(id, mappa)
    }
    fun scartoLibro(id: String): Int = sp.getInt("libro_scarto_$id", 0)
    fun salvaScartoLibro(id: String, v: Int) { sp.edit { putInt("libro_scarto_$id", v) } }
    /** Toglie le impostazioni legate a una nota cancellata per sempre (pagina letta, segnalibri, scarto, modo di apertura). */
    fun dimenticaNota(id: String) {
        pdfNormali.remove(id)
        sp.edit {
            putStringSet("pdf_normali", pdfNormali.toSet())
            remove("libro_pagina_$id"); remove("libro_letto_$id"); remove("libro_segnalibri_$id"); remove("libro_scarto_$id"); remove("libro_doppia_$id"); remove("libro_segnalibri_etichette_$id"); remove("libro_segnalibri_pdf_$id")
            remove("libro_appunti_aperto_$id"); remove("libro_appunti_larghezza_$id"); remove("libro_zoom_$id")
            sp.all.keys.filter { it.startsWith("libro_vista_${id}_") }.forEach { chiave -> remove(chiave) }
        }
    }
    fun impostaGommaUnaVolta(v: Boolean) { gommaUnaVolta = v; sp.edit { putBoolean("gommaUnaVolta", v) } }

    /** Il suggerimento iniziale della sezione Verifiche è stato chiuso dall'utente. */
    var suggerimentoVerificheChiuso by mutableStateOf(sp.getBoolean("verifiche_suggerimento_chiuso", false))
        private set
    fun chiudiSuggerimentoVerifiche() { suggerimentoVerificheChiuso = true; sp.edit { putBoolean("verifiche_suggerimento_chiuso", true) } }

    /** Già visto il passaggio sulla soglia di Lezioni (Punto che lascia il posto a Orecchia). */
    val sogliaVista: Boolean get() = sp.getBoolean("soglia_lezioni_vista", false)
    fun segnaSogliaVista() { sp.edit { putBoolean("soglia_lezioni_vista", true) } }

    /** Ultima apertura di Lezioni (ms, 0 = mai): dopo una lunga assenza il passaggio torna una volta. */
    fun ultimaVisitaLezioni(): Long = sp.getLong("ultima_visita_lezioni", 0L)
    fun segnaVisitaLezioni() { sp.edit { putLong("ultima_visita_lezioni", System.currentTimeMillis()) } }
    /** Tenendo la penna ferma a fine tratto, linee, cerchi e rettangoli si raddrizzano. */
    var raddrizzaForme by mutableStateOf(sp.getBoolean("raddrizzaForme", true))
        private set
    fun impostaRaddrizzaForme(v: Boolean) { raddrizzaForme = v; sp.edit { putBoolean("raddrizzaForme", v) } }
    /** Doppio tocco con la penna su una riga scritta a mano: diventa una casella di testo. */
    var doppioTocco by mutableStateOf(runCatching { DoppioTocco.valueOf(sp.getString("doppioTocco2", null)!!) }.getOrDefault(DoppioTocco.MANO))
        private set
    fun impostaDoppioTocco(v: DoppioTocco) { doppioTocco = v; sp.edit { putString("doppioTocco2", v.name) } }
    var doppioClic by mutableStateOf(runCatching { DoppioClic.valueOf(sp.getString("doppioClic", null)!!) }.getOrDefault(DoppioClic.NUOVA_NOTA))
        private set
    var sfondoPredefinito by mutableStateOf(runCatching { Sfondo.valueOf(sp.getString("sfondo", null)!!) }.getOrDefault(Sfondo.RIGHE))
        private set
    /** Uno scarabocchio fitto sopra altri tratti li cancella. */
    var cancellaScarabocchio by mutableStateOf(sp.getBoolean("scarabocchio", true))
        private set
    fun impostaCancellaScarabocchio(v: Boolean) { cancellaScarabocchio = v; sp.edit { putBoolean("scarabocchio", v) } }
    /** Vero se sulla lavagna si mostra il riquadro tratteggiato dell'area A4 di riferimento. */
    var riquadroA4 by mutableStateOf(sp.getBoolean("riquadroA4", true))
        private set
    fun impostaRiquadroA4(v: Boolean) { riquadroA4 = v; sp.edit { putBoolean("riquadroA4", v) } }
    /** Carattere delle nuove caselle di testo e del testo trascritto. */
    var carattereTesto by mutableStateOf(it.frumorn.tratto.data.Carattere.daChiave(sp.getString("carattereTesto", null)) ?: it.frumorn.tratto.data.Carattere.MANROPE)
        private set
    fun impostaCarattereTesto(v: it.frumorn.tratto.data.Carattere) { carattereTesto = v; sp.edit { putString("carattereTesto", v.chiave) } }
    /** Stile con cui la "bella scrittura" riscrive il testo trascritto. */
    var stileBellaScrittura by mutableStateOf(runCatching { Stile.valueOf(sp.getString("bellaScrittura", null)!!) }.getOrDefault(Stile.CORSIVO))
        private set
    /** Note matematiche: dopo "=" si calcola l'espressione scritta a mano e si scrive il risultato. */
    var calcoliAutomatici by mutableStateOf(sp.getBoolean("calcoli", true))
        private set

    init {
        // Rimuove una sola volta le vecchie personalizzazioni del colore e degli angoli.
        if (sp.contains("accento_virgola") || sp.contains("spigolo")) {
            sp.edit {
                remove("accento_virgola")
                remove("spigolo")
            }
        }
    }

    fun impostaTema(v: Tema) { tema = v; sp.edit { putString("tema", v.name) }; applicaTema(v) }

    /**
     * Comunica il tema al sistema, cosi' anche la schermata d'avvio e lo sfondo della finestra
     * lo seguono (niente lampo bianco aprendo l'app in tema scuro).
     */
    fun applicaTema(v: Tema = tema) {
        val um = contesto.getSystemService(android.app.UiModeManager::class.java) ?: return
        um.setApplicationNightMode(
            when (v) {
                Tema.SISTEMA -> android.app.UiModeManager.MODE_NIGHT_AUTO
                Tema.CHIARO -> android.app.UiModeManager.MODE_NIGHT_NO
                Tema.SCURO -> android.app.UiModeManager.MODE_NIGHT_YES
            },
        )
    }
    fun impostaSensibilita(v: Float) { sensibilita = v; sp.edit { putFloat("sensibilita", v) } }
    fun impostaDita(v: Boolean) { disegnaConDita = v; sp.edit { putBoolean("dita", v) } }
    fun impostaLuceStabile(v: Boolean) { luceStabile = v; sp.edit { putBoolean("luce_stabile", v) } }
    fun impostaDoppioClic(v: DoppioClic) { doppioClic = v; sp.edit { putString("doppioClic", v.name) } }
    fun impostaSfondo(v: Sfondo) { sfondoPredefinito = v; sp.edit { putString("sfondo", v.name) } }
    fun impostaStileBellaScrittura(v: Stile) { stileBellaScrittura = v; sp.edit { putString("bellaScrittura", v.name) } }
    fun impostaCalcoliAutomatici(v: Boolean) { calcoliAutomatici = v; sp.edit { putBoolean("calcoli", v) } }

    /** Ultimi strumenti usati, cosi' una nota nuova riparte con la stessa penna. */
    fun strumenti(): StatoStrumenti {
        val base = StatoStrumenti()
        val penne = base.penne.mapValues { (p, def) ->
            ImpostazioniPenna(sp.getInt("colore_${p.name}", def.colore), sp.getFloat("spessore_${p.name}", def.spessore))
        }
        return base.copy(
            strumento = Strumento.PENNA,
            penna = runCatching { Penna.valueOf(sp.getString("penna", null)!!) }.getOrDefault(Penna.PENNA),
            penne = penne,
            modoGomma = runCatching { ModoGomma.valueOf(sp.getString("modoGomma", null)!!) }.getOrDefault(ModoGomma.TRATTO),
            raggioGomma = sp.getFloat("raggioGomma", base.raggioGomma),
            coloriRecenti = sp.getString("recenti", "")!!.split(',').mapNotNull { it.toIntOrNull() },
        )
    }

    fun salvaStrumenti(s: StatoStrumenti) = sp.edit {
        putString("penna", s.penna.name)
        s.penne.forEach { (p, imp) -> putInt("colore_${p.name}", imp.colore); putFloat("spessore_${p.name}", imp.spessore) }
        putString("modoGomma", s.modoGomma.name)
        putFloat("raggioGomma", s.raggioGomma)
        putString("recenti", s.coloriRecenti.joinToString(","))
    }
}
