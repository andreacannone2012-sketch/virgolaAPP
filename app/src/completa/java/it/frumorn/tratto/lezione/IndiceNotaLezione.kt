package it.frumorn.tratto.lezione

import org.json.JSONObject
import java.io.File

/**
 * L'indice «id della nota → id della lezione» in un piccolo JSON accanto alle lezioni:
 * cosi' "Rivedi la lezione" non legge tutte le lezioni a ogni apertura. Le lezioni piu' vecchie
 * non sono nell'indice: se la ricerca fallisce, l'archivio scansiona una volta e lo ricostruisce.
 */
class IndiceNotaLezione(private val file: File) {
    private val voci = HashMap<String, String>()

    init {
        runCatching {
            val o = JSONObject(file.readText())
            for (chiave in o.keys()) voci[chiave] = o.optString(chiave)
        }
    }

    fun lezioneDi(notaId: String): String? = voci[notaId]

    @Synchronized
    fun aggiungi(notaId: String, lezioneId: String) {
        if (voci[notaId] == lezioneId) return
        voci[notaId] = lezioneId
        salva()
    }

    @Synchronized
    fun aggiungiTutte(nuove: Map<String, String>) {
        var cambiate = false
        for ((nota, lezione) in nuove) if (voci[nota] != lezione) { voci[nota] = lezione; cambiate = true }
        if (cambiate) salva()
    }

    @Synchronized
    fun eliminaLezione(lezioneId: String) {
        val daTogliere = voci.filterValues { it == lezioneId }.keys
        if (daTogliere.isEmpty()) return
        daTogliere.forEach { voci.remove(it) }
        salva()
    }

    private fun salva() {
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(JSONObject(voci).toString())
        temp.renameTo(file)
    }
}
