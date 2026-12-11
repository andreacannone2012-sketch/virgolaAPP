package it.frumorn.tratto.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import it.frumorn.tratto.data.Archivio
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pacchetto di migrazione completo, indipendente da applicationId e firma APK.
 *
 * Contiene l'archivio .tratto, gli altri file utente in files/ e le preferenze utente.
 * Non copia cache, database di sistema, token Google o autorizzazioni SAF.
 *
 * Le operazioni sono sincrone e devono essere eseguite su Dispatchers.IO.
 */
object TrasferimentoDati {
    const val FORMATO = 1
    const val ESTENSIONE = "virgola"
    private const val MIME = "application/octet-stream"
    private const val BUFFER = 64 * 1024
    private const val MAX_VOCI = 200_000
    private const val MAX_BYTE_TOTALI = 8L shl 30
    private const val MANIFEST = "manifest.json"
    private const val ARCHIVIO = "archivio.tratto"
    private val PREFERENZE = listOf("impostazioni.xml", "lezioni.xml")

    data class Esito(val nome: String, val file: Int, val byte: Long)

    fun nomeFile(ora: Long = System.currentTimeMillis()): String =
        "Virgola migrazione " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.ITALY).format(Date(ora)) + ".$ESTENSIONE"

    /** Esporta in un file nella cartella SAF scelta dall'utente. Non chiude il contesto né l'archivio. */
    fun esporta(context: Context, archivio: Archivio, cartella: Uri): Esito {
        val cr = context.contentResolver
        val temp = File(context.cacheDir, "migrazione-archivio-${System.nanoTime()}.${BackupLocale.ESTENSIONE}")
        val nomePacchetto = nomeFile()
        var destinazione: Uri? = null
        try {
            FileOutputStream(temp).use { BackupLocale.esporta(archivio, it) }
            destinazione = DocumentsContract.createDocument(
                cr, documentoCartella(cartella), MIME, nomePacchetto,
            ) ?: throw IOException("Non riesco a creare il file nella cartella scelta.")
            val elenco = JSONArray()
            var byteTotali = 0L
            cr.openOutputStream(destinazione, "wt")?.use { raw ->
                ZipOutputStream(raw.buffered(BUFFER)).use { zip ->
                    fun aggiungi(file: File, nome: String) {
                        if (!file.isFile) return
                        val percorso = nome.replace('\\', '/')
                        controllaPercorso(percorso)
                        val digest = MessageDigest.getInstance("SHA-256")
                        var dimensione = 0L
                        zip.putNextEntry(ZipEntry(percorso).apply { time = file.lastModified() })
                        FileInputStream(file).use { input ->
                            val buffer = ByteArray(BUFFER)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                zip.write(buffer, 0, n)
                                digest.update(buffer, 0, n)
                                dimensione += n
                                byteTotali += n
                                if (byteTotali > MAX_BYTE_TOTALI) throw IOException("I dati da trasferire superano il limite di sicurezza.")
                            }
                        }
                        zip.closeEntry()
                        elenco.put(JSONObject()
                            .put("nome", percorso)
                            .put("byte", dimensione)
                            .put("sha256", digest.digest().joinToString("") { "%02x".format(it) }))
                    }

                    aggiungi(temp, ARCHIVIO)
                    val radice = context.filesDir
                    radice.walkTopDown().filter { it.isFile }.sortedBy { it.relativeTo(radice).invariantSeparatorsPath }.forEach { file ->
                        val relativo = file.relativeTo(radice).invariantSeparatorsPath
                        if (!relativo.startsWith("tratto/") && relativo != "tratto" && relativo.split('/').none { it.endsWith(".tmp") }) {
                            aggiungi(file, "files/$relativo")
                        }
                    }
                    val dirPreferenze = File(context.applicationInfo.dataDir, "shared_prefs")
                    PREFERENZE.forEach { nome ->
                        val file = File(dirPreferenze, nome)
                        if (file.isFile) aggiungi(file, "preferenze/$nome")
                    }
                    val manifest = JSONObject()
                        .put("app", "Virgola")
                        .put("formato", FORMATO)
                        .put("creato", System.currentTimeMillis())
                        .put("packageOrigine", context.packageName)
                        .put("versionName", runCatching {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                        }.getOrNull() ?: "sconosciuta")
                        .put("file", elenco)
                    zip.putNextEntry(ZipEntry(MANIFEST))
                    zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            } ?: throw IOException("Non riesco ad aprire il file di destinazione.")
            return Esito(nomePacchetto, elenco.length(), byteTotali)
        } catch (e: Throwable) {
            destinazione?.let { runCatching { DocumentsContract.deleteDocument(cr, it) } }
            throw e
        } finally {
            temp.delete()
        }
    }

    /**
     * Ripristina il pacchetto valido più recente nella cartella scelta.
     * Verifica prima tutti i checksum e il backup .tratto; solo dopo applica i dati.
     * Il chiamante deve riavviare il processo dopo il ritorno, così SharedPreferences rilegge i file importati.
     */
    fun ripristina(context: Context, archivio: Archivio, cartella: Uri): Pair<Esito, RiepilogoRipristino> {
        val cr = context.contentResolver
        val sorgente = trovaPacchetto(cr, cartella)
            ?: throw IOException("Nella cartella scelta non trovo un pacchetto di migrazione Virgola.")
        val lavoro = File(context.cacheDir, "migrazione-ripristino-${System.nanoTime()}")
        if (!lavoro.mkdirs()) throw IOException("Impossibile preparare il ripristino.")
        try {
            val fileManifest = estraiEVerifica(cr, sorgente.first, lavoro)
            val manifest = try { JSONObject(fileManifest.readText()) } catch (e: Exception) {
                throw BackupNonValido("Il pacchetto di migrazione è danneggiato.", e)
            }
            if (manifest.optString("app") != "Virgola") throw BackupNonValido("Il file scelto non è un pacchetto di migrazione Virgola.")
            val formato = manifest.optInt("formato", 0)
            if (formato < 1) throw BackupNonValido("Il pacchetto non indica la versione del formato.")
            if (formato > FORMATO) throw BackupNonValido("Il pacchetto è stato creato da una versione più recente di Virgola: aggiorna l'app.")
            val fileArchivio = File(lavoro, ARCHIVIO)
            if (!fileArchivio.isFile) throw BackupNonValido("Nel pacchetto manca l'archivio delle note.")
            // Verifica il backup interno prima di modificare i dati dell'app.
            val verifica = File(lavoro, "verifica-archivio")
            BackupLocale.estrai(FileInputStream(fileArchivio), verifica)
            BackupLocale.leggiSorgente(verifica)
            verifica.deleteRecursively()

            val riepilogo = BackupLocale.ripristina(
                archivio, FileInputStream(fileArchivio), ModoRipristino.SOSTITUISCI,
            )
            val fileUtente = File(lavoro, "files")
            if (fileUtente.isDirectory) {
                fileUtente.walkTopDown().filter { it.isFile }.forEach { file ->
                    val relativo = file.relativeTo(fileUtente)
                    controllaPercorso(relativo.invariantSeparatorsPath)
                    val destinazione = File(context.filesDir, relativo.path)
                    destinazione.parentFile?.mkdirs()
                    file.copyTo(destinazione, overwrite = true)
                }
            }
            val preferenze = File(lavoro, "preferenze")
            PREFERENZE.forEach { nome ->
                val origine = File(preferenze, nome)
                if (origine.isFile) {
                    val dir = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
                    origine.copyTo(File(dir, nome), overwrite = true)
                }
            }
            val byte = manifest.optJSONArray("file")?.let { a ->
                (0 until a.length()).sumOf { a.optJSONObject(it)?.optLong("byte", 0L) ?: 0L }
            } ?: 0L
            val conteggio = manifest.optJSONArray("file")?.length() ?: 0
            return Esito(sorgente.second, conteggio, byte) to riepilogo
        } finally {
            lavoro.deleteRecursively()
        }
    }

    private fun estraiEVerifica(cr: android.content.ContentResolver, uri: Uri, dest: File): File {
        val base = dest.canonicalFile
        val visti = HashSet<String>()
        val digestAttesi = HashMap<String, Pair<Long, String>>()
        var byteTotali = 0L
        var voci = 0
        var manifest: File? = null
        ZipInputStream(BufferedInputStream(cr.openInputStream(uri) ?: throw IOException("Non riesco a leggere il pacchetto."), BUFFER)).use { zip ->
            var entry = zip.nextEntry
            val buffer = ByteArray(BUFFER)
            while (entry != null) {
                val nome = entry.name
                if (nome == MANIFEST) {
                    if (manifest != null) throw BackupNonValido("Il pacchetto contiene manifest duplicati.")
                    val f = File(base, MANIFEST)
                    FileOutputStream(f).use { out ->
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                    manifest = f
                } else if (!entry.isDirectory) {
                    controllaPercorso(nome)
                    if (++voci > MAX_VOCI || !visti.add(nome)) throw BackupNonValido("Il pacchetto contiene troppi file o nomi duplicati.")
                    if (nome != ARCHIVIO && !nome.startsWith("files/") && !nome.startsWith("preferenze/")) {
                        throw BackupNonValido("Il pacchetto contiene un percorso non riconosciuto.")
                    }
                    val f = File(base, nome).canonicalFile
                    if (!f.path.startsWith(base.path + File.separator)) throw BackupNonValido("Percorso non valido nel pacchetto.")
                    f.parentFile?.mkdirs()
                    val digest = MessageDigest.getInstance("SHA-256")
                    var dimensione = 0L
                    FileOutputStream(f).use { out ->
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            dimensione += n
                            byteTotali += n
                            if (byteTotali > MAX_BYTE_TOTALI) throw BackupNonValido("Il pacchetto è troppo grande.")
                            digest.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                        }
                    }
                    digestAttesi[nome] = dimensione to digest.digest().joinToString("") { "%02x".format(it) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val mf = manifest ?: throw BackupNonValido("Nel pacchetto manca il manifest.")
        val dichiarati = try { JSONObject(mf.readText()).optJSONArray("file") } catch (e: Exception) { null }
            ?: throw BackupNonValido("Il manifest del pacchetto non è leggibile.")
        if (dichiarati.length() != digestAttesi.size) throw BackupNonValido("Il pacchetto è incompleto.")
        for (i in 0 until dichiarati.length()) {
            val voce = dichiarati.optJSONObject(i) ?: throw BackupNonValido("Manifest non valido.")
            val nome = voce.optString("nome")
            val effettivo = digestAttesi[nome] ?: throw BackupNonValido("Manca il file $nome.")
            if (effettivo.first != voce.optLong("byte", -1L) || effettivo.second != voce.optString("sha256")) {
                throw BackupNonValido("Il controllo d'integrità non è riuscito per $nome.")
            }
        }
        return mf
    }

    private fun trovaPacchetto(cr: android.content.ContentResolver, cartella: Uri): Pair<Uri, String>? {
        val treeId = DocumentsContract.getTreeDocumentId(cartella)
        val figli = DocumentsContract.buildChildDocumentsUriUsingTree(cartella, treeId)
        val colonne = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_MIME_TYPE)
        val candidati = ArrayList<Triple<String, String, Long>>()
        cr.query(figli, colonne, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val nome = c.getString(1) ?: continue
                if (c.getString(3) == Document.MIME_TYPE_DIR || !nome.endsWith(".$ESTENSIONE", true)) continue
                candidati += Triple(c.getString(0), nome, c.getLong(2))
            }
        }
        val scelto = candidati.maxByOrNull { it.third } ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(cartella, scelto.first) to scelto.second
    }

    fun documentoCartella(cartella: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(cartella, DocumentsContract.getTreeDocumentId(cartella))

    private fun controllaPercorso(nome: String) {
        if (nome.isBlank() || nome.startsWith("/") || '\\' in nome || '\u0000' in nome ||
            nome.split('/').any { it.isBlank() || it == "." || it == ".." } ||
            (nome.length > 1 && nome[1] == ':')) {
            throw BackupNonValido("Il pacchetto contiene un percorso non valido.")
        }
    }
}
