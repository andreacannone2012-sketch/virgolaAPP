package it.frumorn.tratto

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.editor.Caratteri
import it.frumorn.tratto.ui.esporta.Esporta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Applicazione: tiene l'archivio delle note, creato al primo uso e condiviso da tutte le schermate.
 *
 * E' anche il Configuration.Provider di WorkManager (backup automatico e, nella versione completa,
 * download del modello di ML Kit), che cosi' si avvia solo quando serve invece che a ogni avvio dell'app.
 */
class TrattoApp : Application(), Configuration.Provider {
    /** Scope condiviso per le operazioni dell'archivio (debounce salvataggio, backup, ...). */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    
    val archivio: Archivio by lazy { Archivio(this, appScope) }

    override fun onCreate() {
        super.onCreate()
        // Solo il riferimento al contesto: i caratteri delle caselle di testo si caricano al primo uso.
        Caratteri.prepara(this)
        // File condivisi e temporanei rimasti in cache piu' di un giorno si tolgono all'avvio.
        appScope.launch(Dispatchers.IO) { Esporta.pulisciCache(this@TrattoApp) }
    }

    /** Con l'app in secondo piano e poca memoria si liberano le immagini dei PDF (si rifanno quando servono). */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) it.frumorn.tratto.pdf.PdfSfondo.liberaCache()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    companion object {
        fun archivio(context: Context): Archivio = (context.applicationContext as TrattoApp).archivio
    }
}
