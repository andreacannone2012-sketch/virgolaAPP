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

    private fun daAsset(percorso: String): Typeface {
        val c = contesto ?: return Typeface.SANS_SERIF
        synchronized(cache) { cache[percorso]?.let { return it } }
        val f = try { Typeface.createFromAsset(c.assets, percorso) } catch (e: Exception) { null }
        if (f != null) synchronized(cache) { cache[percorso] = f }
        return f ?: Typeface.SANS_SERIF
    }

    fun base(c: Carattere): Typeface = when {
        c == Carattere.MANROPE -> manrope
        c == Carattere.SERIF -> Typeface.SERIF
        c == Carattere.MONO -> Typeface.MONOSPACE
        c == Carattere.CAVEAT -> daAsset("fonts/Caveat.ttf")
        c == Carattere.PATRICK_HAND -> daAsset("fonts/PatrickHand-Regular.ttf")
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

    private val idValido = Regex("[a-z0-9]{1,64}")

    /** Il file di un font importato, dalla chiave del carattere ("p:<id>"). */
    fun fileDi(chiave: String): java.io.File? {
        if (!chiave.startsWith(Carattere.PREFISSO)) return null
        val id = chiave.removePrefix(Carattere.PREFISSO)
        if (!idValido.matches(id)) return null
        return cartellaFont()?.let { java.io.File(it, "f-$id.ttf") }?.takeIf { it.exists() }
    }

    private const val MAX_FONT_BYTE = 20 * 1024 * 1024

    /** Copia i font scelti dall'utente. Restituisce il carattere dell'ultimo importato, o null se nessuno era un font valido. */
    fun importa(context: Context, uris: List<android.net.Uri>): Carattere? {
        val dir = cartellaFont() ?: return null
        var ultimo: Carattere? = null
        uris.forEachIndexed { i, uri ->
            val id = System.currentTimeMillis().toString(36) + i
            val file = java.io.File(dir, "f-$id.ttf")
            val temporaneo = java.io.File(dir, "f-$id.tmp")
            try {
                val inp = context.contentResolver.openInputStream(uri)
                    ?: throw java.io.IOException("File del font non leggibile")
                inp.use { sorgente ->
                    temporaneo.outputStream().use { destinazione ->
                        val buffer = ByteArray(16 * 1024)
                        var totale = 0L
                        while (true) {
                            val letti = sorgente.read(buffer)
                            if (letti < 0) break
                            totale += letti
                            if (totale > MAX_FONT_BYTE) throw java.io.IOException("Font troppo grande")
                            destinazione.write(buffer, 0, letti)
                        }
                    }
                }
                // Si convalida il file temporaneo e solo dopo si pubblica quello definitivo.
                if (Typeface.Builder(temporaneo).build() == null) return@forEachIndexed
                if (!temporaneo.renameTo(file)) throw java.io.IOException("Impossibile salvare il font")
                val nome = nomeFile(context, uri)
                java.io.File(dir, "f-$id.nome").writeText(nome)
                ultimo = Carattere(Carattere.PREFISSO + id, nome)
            } catch (e: Exception) {
                Log.w("Caratteri", "Importazione del font non riuscita", e)
                file.delete()
            } finally {
                if (temporaneo.exists()) temporaneo.delete()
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
        if (!idValido.matches(id)) return
        cartellaFont()?.let { java.io.File(it, "f-$id.ttf").delete(); java.io.File(it, "f-$id.nome").delete() }
        synchronized(cache) { cache.clear() }
    }

    /** Il vecchio unico "font personale" diventa il primo della lista, con lo stesso id ("personale") che le note gia' scritte usano. */
    private fun migraVecchioFont() {
        val dir = cartellaFont() ?: return
        val vecchi = dir.listFiles { f -> f.name.startsWith("personale-") } ?: return
        val ultimo = vecchi.maxByOrNull { it.lastModified() }
        val destinazione = java.io.File(dir, "f-personale.ttf")
        // I vecchi file si cancellano solo se la migrazione e' davvero riuscita.
        val migrato = ultimo != null && (destinazione.exists() || ultimo.renameTo(destinazione))
        if (migrato) {
            java.io.File(dir, "f-personale.nome").writeText("Il mio font")
            vecchi.forEach { if (it.exists()) it.delete() }
        }
    }

    /** Il carattere [c] con il peso e lo stile chiesti (il corsivo di Manrope e' inclinato dal sistema). */
    fun di(c: Carattere, grassetto: Boolean, corsivo: Boolean): Typeface {
        val chiave = c.chiave + (if (grassetto) "|b" else "") + (if (corsivo) "|i" else "")
        synchronized(cache) {
            return cache.getOrPut(chiave) { Typeface.create(base(c), if (grassetto) 700 else 400, corsivo) }
        }
    }
}
