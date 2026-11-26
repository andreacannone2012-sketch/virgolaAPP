package it.frumorn.tratto.editor

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.util.Log
import it.frumorn.tratto.R
import it.frumorn.tratto.data.Carattere

/**
 * I caratteri delle caselle di testo. Manrope e' quello dell'app, con i suoi quattro pesi in un'unica
 * famiglia: il grassetto usa il file bold vero invece di ispessire il regular. Si carica al primo uso,
 * non all'avvio.
 */
object Caratteri {
    @Volatile private var contesto: Context? = null

    /** Da chiamare una volta (Application): serve solo a trovare i file dei caratteri quando servono. */
    fun prepara(context: Context) {
        contesto = context.applicationContext
        Carattere.nomiPersonali = { k -> personali().find { it.carattere.chiave == k }?.nome }
        migraVecchioFont()
    }

    private val manrope: Typeface by lazy {
        val c = contesto ?: return@lazy Typeface.SANS_SERIF
        try {
            val r = c.resources
            val famiglia = FontFamily.Builder(Font.Builder(r, R.font.manrope_regular).setWeight(400).build())
                .addFont(Font.Builder(r, R.font.manrope_medium).setWeight(500).build())
                .addFont(Font.Builder(r, R.font.manrope_semibold).setWeight(600).build())
                .addFont(Font.Builder(r, R.font.manrope_bold).setWeight(700).build())
                .build()
            Typeface.CustomFallbackBuilder(famiglia).setSystemFallback("sans-serif").build()
        } catch (e: Exception) {
            Log.w("Caratteri", "Manrope non disponibile", e)
            Typeface.SANS_SERIF
        }
    }

    private val cache = HashMap<String, Typeface>()

    fun base(c: Carattere): Typeface = when {
        c == Carattere.MANROPE -> manrope
        c == Carattere.SERIF -> Typeface.SERIF
        c == Carattere.MONO -> Typeface.MONOSPACE
        else -> fileDi(c.chiave)?.let { f ->
            try { Typeface.Builder(f).build() } catch (e: Exception) { Log.w("Caratteri", "Font non leggibile: ${f.name}", e); null }
        } ?: Typeface.SANS_SERIF
    }

    // ---------------------------------------------------------------- i miei font (TTF/OTF importati)

    /** Un font importato dall'utente. */
    class FontPersonale(val id: String, val nome: String, val file: java.io.File) {
        val carattere: Carattere get() = Carattere(Carattere.PREFISSO + id, nome)
    }

    private fun cartellaFont() = contesto?.let { java.io.File(it.filesDir, "font").apply { mkdirs() } }

    /** I font importati, i piu' vecchi per primi. */
    fun personali(): List<FontPersonale> =
        cartellaFont()?.listFiles { f -> f.name.startsWith("f-") && f.name.endsWith(".ttf") }
            ?.sortedBy { it.lastModified() }
            ?.map { f ->
                val id = f.name.removePrefix("f-").removeSuffix(".ttf")
                val nome = java.io.File(f.parentFile, "f-$id.nome").takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } ?: id
                FontPersonale(id, nome, f)
            } ?: emptyList()

    /** Il file di un font importato, dalla chiave del carattere ("p:<id>"). */
    fun fileDi(chiave: String): java.io.File? =
        if (!chiave.startsWith(Carattere.PREFISSO)) null
        else cartellaFont()?.let { java.io.File(it, "f-" + chiave.removePrefix(Carattere.PREFISSO) + ".ttf") }?.takeIf { it.exists() }

    /** Copia i font scelti dall'utente. Restituisce il carattere dell'ultimo importato, o null se nessuno era un font valido. */
    fun importa(context: Context, uris: List<android.net.Uri>): Carattere? {
        val dir = cartellaFont() ?: return null
        var ultimo: Carattere? = null
        uris.forEachIndexed { i, uri ->
            val id = System.currentTimeMillis().toString(36) + i
            val file = java.io.File(dir, "f-$id.ttf")
            try {
                context.contentResolver.openInputStream(uri)!!.use { inp -> file.outputStream().use { inp.copyTo(it) } }
                if (Typeface.Builder(file).build() == null) { file.delete(); return@forEachIndexed }
                val nome = nomeFile(context, uri)
                java.io.File(dir, "f-$id.nome").writeText(nome)
                ultimo = Carattere(Carattere.PREFISSO + id, nome)
            } catch (e: Exception) {
                Log.w("Caratteri", "Importazione del font non riuscita", e)
                file.delete()
            }
        }
        synchronized(cache) { cache.clear() }
        return ultimo
    }

    private fun nomeFile(context: Context, uri: android.net.Uri): String {
        val n = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "Font"
        return n.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim().ifBlank { "Font" }
    }

    fun rimuovi(c: Carattere) {
        if (!c.personale) return
        val id = c.chiave.removePrefix(Carattere.PREFISSO)
        cartellaFont()?.let { java.io.File(it, "f-$id.ttf").delete(); java.io.File(it, "f-$id.nome").delete() }
        synchronized(cache) { cache.clear() }
    }

    /** Il vecchio unico "font personale" diventa il primo della lista, con lo stesso id ("personale") che le note gia' scritte usano. */
    private fun migraVecchioFont() {
        val dir = cartellaFont() ?: return
        val vecchi = dir.listFiles { f -> f.name.startsWith("personale-") } ?: return
        val ultimo = vecchi.maxByOrNull { it.lastModified() }
        if (ultimo != null) {
            ultimo.renameTo(java.io.File(dir, "f-personale.ttf"))
            java.io.File(dir, "f-personale.nome").writeText("Il mio font")
        }
        vecchi.forEach { if (it.exists()) it.delete() }
    }

    /** Il carattere [c] con il peso e lo stile chiesti (il corsivo di Manrope e' inclinato dal sistema). */
    fun di(c: Carattere, grassetto: Boolean, corsivo: Boolean): Typeface {
        val chiave = c.chiave + (if (grassetto) "|b" else "") + (if (corsivo) "|i" else "")
        synchronized(cache) {
            return cache.getOrPut(chiave) { Typeface.create(base(c), if (grassetto) 700 else 400, corsivo) }
        }
    }
}
