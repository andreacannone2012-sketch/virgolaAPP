package it.frumorn.tratto

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.core.content.IntentCompat
import it.frumorn.tratto.data.DoppioClic
import it.frumorn.tratto.data.Preferenze
import it.frumorn.tratto.editor.TastoPenna
import it.frumorn.tratto.ui.LuceStabile
import it.frumorn.tratto.ui.App
import it.frumorn.tratto.ui.Filtro
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.SplashApertura
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.editor.SessioneEditor
import it.frumorn.tratto.ui.theme.TrattoTheme

class MainActivity : ComponentActivity() {
    private lateinit var stato: StatoApp
    private var sessione: SessioneEditor? = null
    private val tasto = TastoPenna { doppioClic() }
    private val luce = LuceStabile(this) { stato.preferenze.luceStabile }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.auto(0, 0), navigationBarStyle = SystemBarStyle.auto(0, 0))
        super.onCreate(savedInstanceState)
        val preferenze = Preferenze(this)
        stato = StatoApp(applicationContext, TrattoApp.archivio(this), preferenze)
        stato.caricaIndice()
        if (savedInstanceState != null) ripristinaStato(savedInstanceState) else gestisci(intent)
        // L'apertura animata solo all'avvio normale dal launcher, non da una nota nuova o un PDF condiviso.
        val aperturaAllAvvio = savedInstanceState == null && avvioDalLauncher(intent)
        setContent {
            TrattoTheme(stato.preferenze.tema) {
                var apertura by remember { mutableStateOf(aperturaAllAvvio) }
                var titoloLibreria by remember { mutableStateOf<Rect?>(null) }
                Box(Modifier.fillMaxSize()) {
                    App(
                        stato,
                        { sessione = it },
                        nascondiTitoloLibreria = apertura,
                        onTitoloLibreria = { titoloLibreria = it },
                    )
                    if (apertura) SplashApertura(titoloLibreria, onFine = { apertura = false })
                }
            }
        }
    }

    /** Dopo la morte del processo Android riapre la stessa schermata, con ricerca e filtro. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(CHIAVE_RICERCA, stato.ricerca)
        when (val f = stato.filtro) {
            Filtro.Tutte -> outState.putString(CHIAVE_FILTRO, FILTRO_TUTTE)
            Filtro.Preferite -> outState.putString(CHIAVE_FILTRO, FILTRO_PREFERITE)
            Filtro.Libri -> outState.putString(CHIAVE_FILTRO, FILTRO_LIBRI)
            Filtro.Cestino -> outState.putString(CHIAVE_FILTRO, FILTRO_CESTINO)
            is Filtro.InCartella -> {
                outState.putString(CHIAVE_FILTRO, FILTRO_CARTELLA)
                outState.putString(CHIAVE_CARTELLA, f.id)
            }
        }
        when (val s = stato.schermata) {
            Schermata.Libreria -> outState.putString(CHIAVE_SCHERMATA, SCHERMATA_LIBRERIA)
            Schermata.Impostazioni -> outState.putString(CHIAVE_SCHERMATA, SCHERMATA_IMPOSTAZIONI)
            Schermata.Lezione -> outState.putString(CHIAVE_SCHERMATA, SCHERMATA_LEZIONE)
            Schermata.Verifiche, Schermata.VerificaGuida -> outState.putString(CHIAVE_SCHERMATA, SCHERMATA_VERIFICHE)
            is Schermata.VerificaDettaglio -> {
                outState.putString(CHIAVE_SCHERMATA, SCHERMATA_VERIFICA)
                outState.putString(CHIAVE_NOTA, s.id)
            }
            is Schermata.VerificaModifica -> {
                outState.putString(CHIAVE_SCHERMATA, SCHERMATA_VERIFICA_MODIFICA)
                s.id?.let { outState.putString(CHIAVE_NOTA, it) }
            }
            is Schermata.Editor -> {
                outState.putString(CHIAVE_SCHERMATA, SCHERMATA_EDITOR)
                outState.putString(CHIAVE_NOTA, s.id)
                outState.putString(CHIAVE_ORIGINE, s.origine)
                stato.verificaInCorso?.let { c ->
                    outState.putString(CHIAVE_VERIFICA, c.verificaId)
                    outState.putString(CHIAVE_TENTATIVO, c.tentativoId)
                }
            }
        }
    }

    private fun ripristinaStato(b: Bundle) {
        stato.ricerca = b.getString(CHIAVE_RICERCA).orEmpty()
        stato.filtro = when (b.getString(CHIAVE_FILTRO)) {
            FILTRO_PREFERITE -> Filtro.Preferite
            FILTRO_LIBRI -> Filtro.Libri
            FILTRO_CESTINO -> Filtro.Cestino
            FILTRO_CARTELLA -> b.getString(CHIAVE_CARTELLA)?.let { Filtro.InCartella(it) } ?: Filtro.Tutte
            else -> Filtro.Tutte
        }
        stato.schermata = when (b.getString(CHIAVE_SCHERMATA)) {
            SCHERMATA_IMPOSTAZIONI -> Schermata.Impostazioni
            SCHERMATA_LEZIONE -> Schermata.Lezione
            SCHERMATA_VERIFICHE -> Schermata.Verifiche
            SCHERMATA_VERIFICA -> b.getString(CHIAVE_NOTA)?.let { Schermata.VerificaDettaglio(it) } ?: Schermata.Verifiche
            SCHERMATA_VERIFICA_MODIFICA -> Schermata.VerificaModifica(b.getString(CHIAVE_NOTA))
            SCHERMATA_EDITOR -> b.getString(CHIAVE_NOTA)?.let { notaId ->
                b.getString(CHIAVE_VERIFICA)?.let { vid ->
                    b.getString(CHIAVE_TENTATIVO)?.let { tid ->
                        stato.verificaInCorso = it.frumorn.tratto.ui.ContestoVerifica(vid, tid, notaId)
                    }
                }
                Schermata.Editor(notaId, b.getString(CHIAVE_ORIGINE) ?: "nota-$notaId")
            } ?: Schermata.Libreria
            else -> Schermata.Libreria
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        gestisci(intent)
    }

    private fun gestisci(i: Intent?) {
        if (i?.component?.className?.endsWith(".NuovaNota") == true) { stato.nuovaNota(origine = "penna"); return }
        when (i?.action) {
            AZIONE_NUOVA_NOTA, Intent.ACTION_ASSIST, Intent.ACTION_CREATE_NOTE -> stato.nuovaNota(origine = "penna")
            // "Apri in Tratto" dalla nota rapida: la nota e' gia' salvata, si apre nell'editor.
            AZIONE_APRI_NOTA -> i.getStringExtra(EXTRA_NOTA)?.let { stato.schermata = Schermata.Editor(it, origine = "penna") }
            Intent.ACTION_VIEW -> i.data?.let { importaSePdf(it, i.type) }
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { importaSePdf(it, i.type) }
        }
    }

    /** Vero solo per l'apertura normale dal launcher. */
    private fun avvioDalLauncher(i: Intent?): Boolean {
        if (i?.action != Intent.ACTION_MAIN) return false
        if (i.categories?.contains(Intent.CATEGORY_LAUNCHER) != true) return false
        return i.component?.className?.endsWith(".NuovaNota") != true
    }

    private fun importaSePdf(uri: Uri, tipo: String?) {
        val t = tipo ?: contentResolver.getType(uri)
        if (t == "application/pdf" || uri.path?.endsWith(".pdf", ignoreCase = true) == true) stato.importaPdf(uri)
    }

    // Il tasto della penna si ascolta a livello di finestra, cosi' funziona su ogni schermata.
    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        tasto.evento(ev)
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        tasto.evento(ev)
        luce.evento(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun doppioClic() {
        when (stato.preferenze.doppioClic) {
            DoppioClic.NUOVA_NOTA -> stato.nuovaNota(origine = "penna")
            DoppioClic.GOMMA -> sessione?.alternaGomma()
            DoppioClic.NIENTE -> Unit
        }
    }

    override fun onPause() {
        super.onPause()
        luce.rilascia()
        sessione?.salvaOra()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Lo stato e' di questa activity: alla sua fine si fermano anche i lavori in sottofondo.
        if (::stato.isInitialized) stato.chiudi()
    }

    companion object {
        const val AZIONE_NUOVA_NOTA = "it.frumorn.tratto.NUOVA_NOTA"
        const val AZIONE_APRI_NOTA = "it.frumorn.tratto.APRI_NOTA"
        const val EXTRA_NOTA = "it.frumorn.tratto.extra.NOTA"

        private const val CHIAVE_RICERCA = "stato.ricerca"
        private const val CHIAVE_FILTRO = "stato.filtro"
        private const val CHIAVE_CARTELLA = "stato.filtro.cartella"
        private const val CHIAVE_SCHERMATA = "stato.schermata"
        private const val CHIAVE_NOTA = "stato.schermata.nota"
        private const val CHIAVE_ORIGINE = "stato.schermata.origine"
        private const val CHIAVE_VERIFICA = "stato.schermata.verifica"
        private const val CHIAVE_TENTATIVO = "stato.schermata.tentativo"
        private const val FILTRO_TUTTE = "tutte"
        private const val FILTRO_PREFERITE = "preferite"
        private const val FILTRO_LIBRI = "libri"
        private const val FILTRO_CESTINO = "cestino"
        private const val FILTRO_CARTELLA = "cartella"
        private const val SCHERMATA_LIBRERIA = "libreria"
        private const val SCHERMATA_IMPOSTAZIONI = "impostazioni"
        private const val SCHERMATA_LEZIONE = "lezione"
        private const val SCHERMATA_VERIFICHE = "verifiche"
        private const val SCHERMATA_VERIFICA = "verifica"
        private const val SCHERMATA_VERIFICA_MODIFICA = "verificaModifica"
        private const val SCHERMATA_EDITOR = "editor"
    }
}
