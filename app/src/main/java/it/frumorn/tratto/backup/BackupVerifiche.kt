package it.frumorn.tratto.backup

import it.frumorn.tratto.data.scriviAtomico
import it.frumorn.tratto.verifiche.ArchivioVerifiche
import it.frumorn.tratto.verifiche.FormatoVerifiche
import it.frumorn.tratto.verifiche.RuoloDocumento
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/**
 * Integrazione delle verifiche nel backup `.tratto`.
 *
 * Le verifiche vivono in `tratto/verifiche/` (indice e allegati). Il backup completo le include
 * gia' come "resto dell'albero"; qui si aggiungono le regole di controllo e unione, cosi' il
 * ripristino non lascia mai riferimenti a file inesistenti e UNISCI non perde niente.
 */
internal object BackupVerifiche {
    const val CARTELLA = "verifiche"
    private const val MAX_INDICE_BYTE = 16L shl 20
    private val FILE_ALLEGATO = Regex("allegati/[a-f0-9]{64}\\.(pdf|jpg|jpeg|png|webp)")

    private fun fileIndice(dir: File) = File(dir, FormatoVerifiche.NOME_FILE)

    private fun tipoDaFile(file: String): String = when {
        file.endsWith(".pdf") -> "pdf"
        file.endsWith(".png") -> "png"
        file.endsWith(".webp") -> "webp"
        else -> "jpeg"
    }

    /** Copia di un allegato JSON con il file presente in [dir], oppure null se non e' valido. */
    private fun pulisciAllegato(al: JSONObject?, dir: File, visti: MutableSet<String>): JSONObject? {
        al ?: return null
        val aid = al.optString("id")
        val file = al.optString("file")
        if (!FormatoVerifiche.idSicuro(aid) || !visti.add(aid) || !FILE_ALLEGATO.matches(file)) return null
        if (!File(dir, file).isFile) return null
        return copiaJson(al).put("tipo", tipoDaFile(file)).put("file", file)
    }

    /** Normalizza una voce di verifica: i tre ruoli, gli altri allegati e i tentativi; scarta file mancanti. */
    private fun pulisciVerifica(v: JSONObject, dir: File): JSONObject {
        val out = copiaJson(v)
        out.remove("allegati")
        val visti = HashSet<String>()
        val docs = JSONObject()
        val altri = ArrayList<JSONObject>()
        val srcDocs = v.optJSONObject("documenti")
        if (srcDocs != null) {
            for (ruolo in RuoloDocumento.entries) {
                pulisciAllegato(srcDocs.optJSONObject(ruolo.chiave), dir, visti)?.let { docs.put(ruolo.chiave, it) }
            }
            val aa = v.optJSONArray("altri") ?: JSONArray()
            for (k in 0 until aa.length()) {
                pulisciAllegato(aa.optJSONObject(k), dir, visti)?.let { altri += it }
            }
        } else {
            // Backup di una versione precedente: elenco generico di allegati.
            val legacy = v.optJSONArray("allegati") ?: JSONArray()
            var primo = true
            for (k in 0 until legacy.length()) {
                val al = pulisciAllegato(legacy.optJSONObject(k), dir, visti) ?: continue
                if (primo) {
                    docs.put(RuoloDocumento.ORIGINALE.chiave, al)
                    primo = false
                } else altri += al
            }
        }
        out.put("documenti", docs)
        out.put("altri", JSONArray().apply { altri.forEach { put(it) } })
        val tentativi = ArrayList<JSONObject>()
        val vistiT = HashSet<String>()
        val tt = v.optJSONArray("tentativi") ?: JSONArray()
        for (k in 0 until tt.length()) {
            val t = tt.optJSONObject(k) ?: continue
            val tid = t.optString("id")
            if (!FormatoVerifiche.idSicuro(tid) || !vistiT.add(tid)) continue
            val stato = t.optString("stato")
            if (stato !in setOf("in_corso", "completato", "non_verificato")) continue
            if (t.optLong("iniziato", 0L) <= 0L) continue
            tentativi += copiaJson(t)
        }
        if (tentativi.isNotEmpty() || v.has("tentativi")) {
            out.put("tentativi", JSONArray().apply { tentativi.forEach { put(it) } })
        }
        return out
    }

    /** Le voci d'indice leggibili di [dir], gia' ripulite da id non validi e allegati senza file. */
    private fun leggi(dir: File): List<JSONObject>? {
        val f = fileIndice(dir)
        if (!f.isFile || f.length() > MAX_INDICE_BYTE) return null
        val radice = try { JSONObject(f.readText()) } catch (_: JSONException) { return null }
        if (radice.optInt("versione", 1) > FormatoVerifiche.VERSIONE) return null
        val a = radice.optJSONArray("verifiche") ?: return emptyList()
        val visti = HashSet<String>()
        val out = ArrayList<JSONObject>()
        for (i in 0 until a.length()) {
            val v = a.optJSONObject(i) ?: continue
            val id = v.optString("id")
            if (!FormatoVerifiche.idSicuro(id) || !visti.add(id)) continue
            val data = v.optString("data")
            if (runCatching { java.time.LocalDate.parse(data) }.isFailure) continue
            out += pulisciVerifica(v, dir)
        }
        return out
    }

    private fun fileDellaVoce(v: JSONObject): List<String> {
        val out = ArrayList<String>()
        val docs = v.optJSONObject("documenti")
        if (docs != null) {
            for (ruolo in RuoloDocumento.entries) {
                docs.optJSONObject(ruolo.chiave)?.optString("file")?.takeIf { it.isNotEmpty() }?.let { out += it }
            }
        }
        val aa = v.optJSONArray("altri") ?: JSONArray()
        for (k in 0 until aa.length()) {
            aa.optJSONObject(k)?.optString("file")?.takeIf { it.isNotEmpty() }?.let { out += it }
        }
        // Compatibilita' con voci non ancora normalizzate.
        val legacy = v.optJSONArray("allegati") ?: JSONArray()
        for (k in 0 until legacy.length()) {
            legacy.optJSONObject(k)?.optString("file")?.takeIf { it.isNotEmpty() }?.let { out += it }
        }
        return out
    }

    private fun scrivi(dir: File, voci: List<JSONObject>) {
        dir.mkdirs()
        val radice = JSONObject().put("versione", FormatoVerifiche.VERSIONE)
            .put("verifiche", JSONArray().apply { voci.forEach { put(it) } })
        scriviAtomico(fileIndice(dir), radice.toString().toByteArray())
        // Dopo l'indice si tolgono i file che nessuna voce usa piu'.
        val usati = HashSet<String>()
        voci.forEach { v -> fileDellaVoce(v).forEach { usati += File(it).name } }
        File(dir, "allegati").listFiles()?.forEach { f -> if (f.isFile && f.name !in usati) f.delete() }
        File(dir, "tmp").deleteRecursively()
    }

    /** Contenuto logico di una verifica, per capire se due copie sono uguali. */
    private fun contenuto(v: JSONObject): String {
        val docs = JSONObject()
        val srcDocs = v.optJSONObject("documenti")
        if (srcDocs != null) {
            for (ruolo in RuoloDocumento.entries) {
                srcDocs.optJSONObject(ruolo.chiave)?.let { al ->
                    docs.put(ruolo.chiave, al.optString("file") + "|" + al.optString("nome"))
                }
            }
        }
        val altri = (v.optJSONArray("altri") ?: JSONArray()).let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                .map { it.optString("file") + "|" + it.optString("nome") }.sorted()
        }
        val tentativi = (v.optJSONArray("tentativi") ?: JSONArray()).let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                .map { it.optString("id") + "|" + it.optLong("iniziato") + "|" + it.optString("stato") + "|" + it.optLong("concluso") }
                .sorted()
        }
        return JSONObject()
            .put("materia", v.optString("materia"))
            .put("data", v.optString("data"))
            .put("descrizione", v.optString("descrizione"))
            .put("documenti", docs)
            .put("altri", JSONArray(altri))
            .put("tentativi", JSONArray(tentativi))
            .toString()
    }

    private fun modificata(v: JSONObject) = v.optLong("modificata", 0L)

    /**
     * Controlla e ripulisce le verifiche di un backup estratto, in vista di SOSTITUISCI:
     * un indice illeggibile si scarta, gli allegati mancanti si tolgono dalle verifiche e i
     * file non citati si cancellano. L'archivio non avra' riferimenti a file inesistenti.
     */
    @Synchronized
    fun preparaSostituzione(dir: File) {
        if (!dir.exists()) return
        val voci = leggi(dir)
        if (voci == null) {
            dir.deleteRecursively()
            return
        }
        scrivi(dir, voci)
    }

    /**
     * Unisce le verifiche del backup ([backup]) in [dest], che contiene gia' quelle locali.
     * [collega] riporta un file del backup in [dest] con hard link o copia.
     */
    @Synchronized
    fun unisci(dest: File, backup: File, collega: (da: File, a: File) -> Unit) {
        val locali = leggi(dest) ?: emptyList()
        val dalBackup = if (backup.isDirectory) leggi(backup) ?: emptyList() else emptyList()
        if (dalBackup.isEmpty()) {
            // Niente da aggiungere: basta che l'indice locale (se c'e') sia coerente.
            if (locali.isNotEmpty()) scrivi(dest, locali) else if (dest.exists()) scrivi(dest, emptyList())
            return
        }
        // Porta in dest gli allegati usati dalle verifiche del backup.
        for (v in dalBackup) {
            for (rel in fileDellaVoce(v)) {
                if (!FILE_ALLEGATO.matches(rel)) continue
                val da = File(backup, rel)
                val a2 = File(dest, rel)
                if (da.isFile && !a2.exists()) {
                    a2.parentFile?.mkdirs()
                    collega(da, a2)
                }
            }
        }
        val usati = HashSet<String>()
        locali.forEach { usati += it.id }
        dalBackup.forEach { usati += it.id }
        fun idNuovo(): String {
            while (true) {
                val id = ArchivioVerifiche.nuovoId()
                if (usati.add(id)) return id
            }
        }
        fun daBackup(v: JSONObject, id: String = v.optString("id"), titolo: String = v.optString("titolo")): JSONObject {
            val c = copiaJson(v).put("id", id).put("titolo", titolo)
            // Tiene solo gli allegati con il file davvero presente in dest.
            val docs = JSONObject()
            val srcDocs = c.optJSONObject("documenti")
            if (srcDocs != null) {
                for (ruolo in RuoloDocumento.entries) {
                    val al = srcDocs.optJSONObject(ruolo.chiave) ?: continue
                    if (File(dest, al.optString("file")).isFile) docs.put(ruolo.chiave, al)
                }
            }
            c.put("documenti", docs)
            val altri = ArrayList<JSONObject>()
            val aa = c.optJSONArray("altri") ?: JSONArray()
            for (i in 0 until aa.length()) {
                val al = aa.optJSONObject(i) ?: continue
                if (File(dest, al.optString("file")).isFile) altri += al
            }
            c.put("altri", JSONArray().apply { altri.forEach { put(it) } })
            return c
        }

        val perId = dalBackup.associateBy { it.optString("id") }
        val risultato = ArrayList<JSONObject>()
        val idLocali = HashSet<String>()
        for (l in locali) {
            val id = l.optString("id")
            idLocali += id
            val b = perId[id]
            if (b == null) {
                risultato += l
                continue
            }
            val stesso = contenuto(l) == contenuto(b)
            val backupPiuNuova = modificata(b) > modificata(l)
            when {
                stesso -> {
                    risultato += if (backupPiuNuova) daBackup(b) else l
                }
                backupPiuNuova -> {
                    risultato += daBackup(b)
                    val titoloCopia = titoloCopia(l.optString("titolo"))
                    val gia = locali.any { it.optString("titolo") == titoloCopia && it.optString("id") != id && contenuto(it) == contenuto(l) }
                    if (!gia) risultato += copiaJson(l).put("id", idNuovo()).put("titolo", titoloCopia)
                }
                else -> {
                    risultato += l
                    val titoloCopia = titoloCopia(b.optString("titolo"))
                    val gia = locali.any { it.optString("titolo") == titoloCopia && contenuto(it) == contenuto(b) }
                    if (!gia) risultato += daBackup(b, idNuovo(), titoloCopia)
                }
            }
        }
        for (b in dalBackup) {
            val id = b.optString("id")
            if (id in idLocali) continue
            risultato += daBackup(b)
        }
        scrivi(dest, risultato)
    }

    private fun titoloCopia(titolo: String) = "${titolo.trim()} (copia)".trim()

    /** Contenuto della cartella verifiche, da mettere nel backup su Drive (un solo file zip). */
    fun scriviZip(radiceArchivio: File, out: java.io.OutputStream) {
        val dir = File(radiceArchivio, CARTELLA)
        val zip = java.util.zip.ZipOutputStream(java.io.BufferedOutputStream(out, 64 * 1024))
        if (dir.isDirectory) {
            dir.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.sortedBy { it.path }.forEach { f ->
                val nome = "tratto/$CARTELLA/" + f.relativeTo(dir).invariantSeparatorsPath
                val giaCompresso = f.extension.lowercase() in setOf("pdf", "webp", "jpg", "jpeg", "png")
                zip.setLevel(if (giaCompresso) java.util.zip.Deflater.NO_COMPRESSION else java.util.zip.Deflater.DEFAULT_COMPRESSION)
                zip.putNextEntry(java.util.zip.ZipEntry(nome).apply { time = f.lastModified() })
                java.io.FileInputStream(f).use { it.copyTo(zip, 64 * 1024) }
                zip.closeEntry()
            }
        }
        zip.finish()
        zip.flush()
    }
}
