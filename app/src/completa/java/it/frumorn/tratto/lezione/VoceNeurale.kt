package it.frumorn.tratto.lezione

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.abs

/**
 * Voce neurale offline: sherpa-onnx (Apache-2.0) con la voce italiana Piper "Paola". Il modello
 * non e' nell'APK: si scarica dalle impostazioni, una volta sola (circa 64 MB).
 *
 * Tutto cio' che tocca sherpa-onnx e' in questo file: se la libreria cambia nomi, si corregge qui.
 */
class VoceNeurale(private val context: Context) : Voce {
    companion object {
        private const val NOME = "vits-piper-it_IT-paola-medium"
        private const val FILE_MODELLO = "it_IT-paola-medium.onnx"
        private const val URL_MODELLO = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$NOME.tar.bz2"

        /** Tetti del download e dell'estrazione: un archivio o un server impazzito non devono riempire il tablet. */
        private const val MAX_ARCHIVIO_BYTE = 256L shl 20
        private const val MAX_ESTRATTI_BYTE = 512L shl 20
        private const val MAX_VOCI_TAR = 10_000

        private fun cartella(c: Context) = File(c.applicationContext.filesDir, "voce")
        private fun modello(c: Context) = File(cartella(c), "$NOME/$FILE_MODELLO")
        /** Ultimo problema di riproduzione, mostrato nelle impostazioni. */
        @Volatile var ultimoErrore: String? = null

        /** Pronta solo se ci sono tutti i file: un download a meta' non deve passare per buono. */
        fun pronta(c: Context): Boolean {
            val dir = File(cartella(c), NOME)
            return modello(c).isFile && File(dir, "tokens.txt").isFile && File(dir, "espeak-ng-data").isDirectory
        }

        suspend fun elimina(c: Context) = withContext(Dispatchers.IO) { cartella(c).deleteRecursively(); Unit }

        /** Apre una connessione https seguendo a mano i reindirizzamenti, per rifiutare quelli in chiaro. */
        private fun apriHttps(indirizzo: String): HttpURLConnection {
            var corrente = URL(indirizzo)
            repeat(5) {
                if (corrente.protocol != "https") throw IOException("Il download della voce deve usare https")
                val conn = corrente.openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = false
                val codice = conn.responseCode
                if (codice in 200..299) return conn
                if (codice in 300..399) {
                    val dove = conn.getHeaderField("Location")
                    conn.disconnect()
                    corrente = URL(corrente, dove ?: throw IOException("Download non riuscito ($codice)"))
                } else {
                    conn.disconnect()
                    throw IOException("Download non riuscito ($codice)")
                }
            }
            throw IOException("Troppi reindirizzamenti")
        }

        /** Scarica e decomprime il modello. [progresso] va da 0 a 1, sul thread principale. */
        suspend fun scarica(c: Context, progresso: (Float) -> Unit) = withContext(Dispatchers.IO) {
            val app = c.applicationContext
            val archivio = File.createTempFile("voce-", ".tar.bz2", app.cacheDir)
            // Temporanei di download interrotti in una esecuzione precedente.
            app.filesDir.listFiles { f -> f.name.startsWith("voce-") && f.name.endsWith(".tmp") }
                ?.forEach { runCatching { it.deleteRecursively() } }
            val temp = File(app.filesDir, "voce-" + UUID.randomUUID().toString().take(8) + ".tmp")
            val destinazione = cartella(app)
            var ultimoProgresso = -1f
            suspend fun avanza(valore: Float) {
                val v = valore.coerceIn(0f, 1f)
                if (ultimoProgresso < 0f || v >= 1f || v - ultimoProgresso >= 0.01f) {
                    ultimoProgresso = v
                    withContext(Dispatchers.Main.immediate) { progresso(v) }
                }
            }
            try {
                val conn = apriHttps(URL_MODELLO)
                try {
                    val atteso = conn.contentLengthLong
                    if (atteso > MAX_ARCHIVIO_BYTE) throw IOException("Il pacchetto della voce è troppo grande")
                    val totale = atteso.coerceAtLeast(1L)
                    conn.inputStream.use { entrata ->
                        FileOutputStream(archivio).use { uscita ->
                            val buf = ByteArray(64 * 1024)
                            var letti = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = entrata.read(buf)
                                if (n < 0) break
                                letti += n
                                if (letti > MAX_ARCHIVIO_BYTE) throw IOException("Il pacchetto della voce è troppo grande")
                                uscita.write(buf, 0, n)
                                avanza((letti.toFloat() / totale).coerceIn(0f, 1f) * 0.9f)
                            }
                            if (atteso > 0 && letti != atteso) throw IOException("Download della voce incompleto")
                            uscita.fd.sync()
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                temp.deleteRecursively()
                if (!temp.mkdirs()) throw IOException("Impossibile preparare la cartella della voce")
                val radice = temp.canonicalPath + File.separator
                var voci = 0
                var scritti = 0L
                TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archivio)))).use { tar ->
                    var voce = tar.nextEntry
                    while (voce != null) {
                        currentCoroutineContext().ensureActive()
                        if (++voci > MAX_VOCI_TAR) throw IOException("Archivio della voce non valido")
                        val nome = voce.name
                        val f = File(temp, nome).canonicalFile
                        // Un archivio non deve poter scrivere fuori dalla cartella, ne' piazzare link.
                        if (nome.isEmpty() || nome.startsWith("/") || '\\' in nome || '\u0000' in nome || !f.path.startsWith(radice)) {
                            throw IOException("Archivio della voce non valido")
                        }
                        if (voce.isSymbolicLink || voce.isLink) throw IOException("Archivio della voce non valido")
                        if (voce.isDirectory) {
                            f.mkdirs()
                        } else if (voce.isFile) {
                            f.parentFile?.mkdirs()
                            FileOutputStream(f).use { uscita ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val n = tar.read(buf)
                                    if (n < 0) break
                                    scritti += n
                                    if (scritti > MAX_ESTRATTI_BYTE) throw IOException("Archivio della voce troppo grande")
                                    uscita.write(buf, 0, n)
                                }
                            }
                        } else {
                            throw IOException("Archivio della voce non valido")
                        }
                        voce = tar.nextEntry
                    }
                }
                // Il pacchetto deve contenere davvero modello, token e dati di eSpeak.
                val nuova = File(temp, NOME)
                val modelloOk = File(nuova, FILE_MODELLO).let { it.isFile && it.length() > (1L shl 20) }
                val tokenOk = File(nuova, "tokens.txt").let { it.isFile && it.length() > 0L }
                val espeakOk = File(nuova, "espeak-ng-data").let { d -> d.isDirectory && d.walkTopDown().any { it.isFile } }
                if (!modelloOk || !tokenOk || !espeakOk) throw IOException("Il pacchetto scaricato non contiene la voce italiana")
                avanza(0.97f)
                // Prima si mette da parte la voce vecchia; si cancella solo quando la nuova e' al suo posto.
                val rimaste = app.filesDir.listFiles { f -> f.name.startsWith("voce-vecchia-") }.orEmpty()
                if (!destinazione.exists()) rimaste.firstOrNull()?.renameTo(destinazione)
                rimaste.forEach { runCatching { it.deleteRecursively() } }
                val vecchia = File(app.filesDir, "voce-vecchia-" + UUID.randomUUID().toString().take(8))
                val avevaVecchia = destinazione.exists()
                if (avevaVecchia && !destinazione.renameTo(vecchia)) {
                    throw IOException("Impossibile mettere da parte la voce precedente")
                }
                if (!temp.renameTo(destinazione)) {
                    if (avevaVecchia && !vecchia.renameTo(destinazione)) {
                        throw IOException("Impossibile installare la voce e ripristinare quella precedente")
                    }
                    throw IOException("Impossibile installare la voce")
                }
                vecchia.deleteRecursively()
                temp.deleteRecursively()
                avanza(1f)
            } finally {
                archivio.delete()
                temp.deleteRecursively()
            }
        }

        /** Frasi da leggere una alla volta: la prima parte prima che il resto sia pronto. */
        fun dividiFrasi(testo: String): List<String> =
            testo.split(Regex("(?<=[.!?:;])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
    }

    private var tts: OfflineTts? = null
    @Volatile private var inPausa = false

    @Synchronized
    private fun motore(): OfflineTts = tts ?: run {
        val dir = File(cartella(context), NOME)
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = File(dir, FILE_MODELLO).path,
                    tokens = File(dir, "tokens.txt").path,
                    dataDir = File(dir, "espeak-ng-data").path,
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu",
            ),
        )
        OfflineTts(config = config).also { tts = it }
    }

    override suspend fun parla(testo: String, velocita: Float): Unit = coroutineScope {
        val frasi = dividiFrasi(testo)
        if (frasi.isEmpty()) return@coroutineScope
        val motore = withContext(Dispatchers.Default) { motore() }
        // Mentre una frase suona, la successiva si prepara.
        val pronte = Channel<GeneratedAudio>(1)
        val produttore = launch(Dispatchers.Default) {
            try {
                for (f in frasi) pronte.send(motore.generate(text = f, sid = 0, speed = velocita))
            } finally {
                pronte.close()
            }
        }
        try {
            ultimoErrore = null
            for (audio in pronte) riproduci(audio)?.let { ultimoErrore = it }
        } finally {
            produttore.cancel()
        }
    }

    /** Suona una frase. Torna null se tutto e' andato bene, altrimenti il motivo del problema. */
    private suspend fun riproduci(audio: GeneratedAudio): String? = withContext(Dispatchers.IO) {
        val campioni = audio.samples
        if (campioni.isEmpty()) return@withContext "Il motore non ha prodotto audio per una frase"
        val freq = audio.sampleRate
        val minimo = AudioTrack.getMinBufferSize(freq, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        if (minimo <= 0) return@withContext "Formato audio non supportato dal dispositivo ($minimo)"
        val traccia = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(freq)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minimo, freq * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (traccia.state != AudioTrack.STATE_INITIALIZED) {
            traccia.release()
            return@withContext "AudioTrack non si inizializza"
        }
        var problema: String? = null
        try {
            traccia.play()
            var pos = 0
            while (pos < campioni.size && isActive) {
                if (inPausa) {
                    if (traccia.playState == AudioTrack.PLAYSTATE_PLAYING) traccia.pause()
                    delay(40)
                    continue
                }
                if (traccia.playState == AudioTrack.PLAYSTATE_PAUSED) traccia.play()
                val n = traccia.write(campioni, pos, minOf(4096, campioni.size - pos), AudioTrack.WRITE_NON_BLOCKING)
                if (n < 0) { problema = "Errore di scrittura audio ($n)"; break }
                if (n == 0) delay(10) else pos += n
            }
            // Aspetta che il buffer si svuoti, con un limite di sicurezza.
            val durataMs = campioni.size * 1000L / freq
            var trascorso = 0L
            while (problema == null && isActive && traccia.playbackHeadPosition < campioni.size && trascorso < durataMs + 3000) {
                if (inPausa) {
                    if (traccia.playState == AudioTrack.PLAYSTATE_PLAYING) traccia.pause()
                } else {
                    if (traccia.playState == AudioTrack.PLAYSTATE_PAUSED) traccia.play()
                    trascorso += 40
                }
                delay(40)
            }
        } finally {
            runCatching { traccia.pause(); traccia.flush() }
            runCatching { traccia.stop() }
            traccia.release()
        }
        problema
    }

    /** Prova completa: carica il motore, genera una frase, controlla l'audio e la suona. Ritorna il rapporto. */
    suspend fun diagnostica(): String = withContext(Dispatchers.Default) {
        val r = StringBuilder()
        r.appendLine("Tablet: ${Build.SUPPORTED_ABIS.joinToString()}, Android ${Build.VERSION.RELEASE}.")
        val dir = File(cartella(context), NOME)
        r.appendLine(
            "File della voce: modello ${File(dir, FILE_MODELLO).length() / 1024} KB, " +
                "tokens ${File(dir, "tokens.txt").length()} byte, " +
                "dati eSpeak ${File(dir, "espeak-ng-data").walkTopDown().count { it.isFile }} file.",
        )
        try {
            val t0 = System.currentTimeMillis()
            val m = motore()
            r.appendLine("Motore caricato in ${System.currentTimeMillis() - t0} ms.")
            val t1 = System.currentTimeMillis()
            val a = m.generate(text = "Ciao, questa è una prova della voce.", sid = 0, speed = 1f)
            val picco = a.samples.maxOfOrNull { abs(it) } ?: 0f
            val durata = a.samples.size * 1000L / a.sampleRate.coerceAtLeast(1)
            r.appendLine("Audio: ${a.samples.size} campioni a ${a.sampleRate} Hz (${durata} ms), picco ${"%.2f".format(picco)}, generato in ${System.currentTimeMillis() - t1} ms.")
            when {
                a.samples.isEmpty() -> r.appendLine("PROBLEMA: il motore non produce audio (dati eSpeak mancanti?). Prova Elimina e poi Scarica di nuovo.")
                picco < 0.01f -> r.appendLine("PROBLEMA: l'audio generato è silenzioso.")
                else -> {
                    val esito = riproduci(a)
                    r.appendLine(esito?.let { "PROBLEMA in riproduzione: $it" } ?: "Riproduzione terminata. Se non hai sentito nulla, controlla il volume multimediale.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            r.appendLine("ERRORE: ${t.javaClass.simpleName}: ${t.message}")
            when (t) {
                is UnsatisfiedLinkError -> r.appendLine(
                    "Il file sherpa-onnx.aar non contiene la libreria nativa per questo tablet (serve arm64-v8a, con onnxruntime): va rifatto o scaricato di nuovo.",
                )
                is NoClassDefFoundError, is NoSuchMethodError, is ClassNotFoundException -> r.appendLine(
                    "I nomi delle classi in sherpa-onnx.aar non coincidono con quelli usati da VoceNeurale.kt: la versione dell'AAR e' diversa.",
                )
                else -> {}
            }
        }
        r.toString().trim()
    }

    override fun pausa() { inPausa = true }
    override fun riprendi() { inPausa = false }

    @Synchronized
    override fun chiudi() {
        tts?.release()
        tts = null
    }
}
