package it.frumorn.tratto.verifiche

import it.frumorn.tratto.backup.BackupLocale
import it.frumorn.tratto.backup.ModoRipristino
import it.frumorn.tratto.backup.RiepilogoRipristino
import it.frumorn.tratto.data.Archivio
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Backup e ripristino delle verifiche con il formato `.tratto` di Virgola. */
class VerificheBackupTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var radice: File
    private lateinit var temporanei: File
    private lateinit var archivioVerifiche: ArchivioVerifiche

    @Before
    fun prepara() {
        radice = File(tmp.root, "tratto")
        temporanei = File(tmp.root, "cache").apply { mkdirs() }
        radice.mkdirs()
        File(radice, "indice.json").writeText(
            """{"versione":1,"cartelle":[],"note":[]}""",
        )
        archivioVerifiche = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
    }

    private fun pdf(testo: String) = ("%PDF-1.4\n$testo\n%%EOF").toByteArray()
    private fun png(testo: String) = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + testo.toByteArray()

    private fun importa(bytes: ByteArray, nome: String): Allegato =
        archivioVerifiche.importa(nome, ByteArrayInputStream(bytes))

    private fun salva(titolo: String, allegati: List<Allegato> = emptyList(), data: LocalDate = LocalDate.of(2026, 3, 12)): Verifica =
        archivioVerifiche.salva(
            Verifica(
                id = "",
                titolo = titolo,
                materia = "Storia",
                data = data,
                descrizione = "descrizione",
                documenti = if (allegati.isEmpty()) emptyMap() else mapOf(RuoloDocumento.ORIGINALE to allegati.first()),
                altri = allegati.drop(1),
            ),
        )

    private fun esporta(radiceDa: File = radice): ByteArray =
        ByteArrayOutputStream().also { BackupLocale.esportaIn(radiceDa, it, null) }.toByteArray()

    private fun ripristina(dati: ByteArray, modo: ModoRipristino, radiceDestinazione: File = radice): RiepilogoRipristino =
        BackupLocale.ripristinaIn(radiceDestinazione, temporanei, ByteArrayInputStream(dati), modo, Any()) {}

    private fun vociZip(dati: ByteArray): LinkedHashMap<String, ByteArray> {
        val voci = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(dati)).use { z ->
            while (true) {
                val v = z.nextEntry ?: break
                voci[v.name] = z.readBytes()
            }
        }
        return voci
    }

    private fun zip(vararg voci: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((nome, dati) in voci) {
                z.putNextEntry(ZipEntry(nome))
                z.write(dati)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun ilBackupContieneVerificheEAllegati() {
        val pdfA = importa(pdf("tema"), "tema.pdf")
        val imgA = importa(png("foto"), "foto.png")
        val v1 = salva("Tema", listOf(pdfA, imgA))
        val v2 = salva("Interrogazione", emptyList(), LocalDate.of(2026, 4, 1))

        val voci = vociZip(esporta())

        assertTrue("tratto/verifiche/verifiche.json" in voci)
        assertTrue("tratto/verifiche/${pdfA.file}" in voci)
        assertTrue("tratto/verifiche/${imgA.file}" in voci)
        val indice = JSONObject(String(voci.getValue("tratto/verifiche/verifiche.json")))
        val titoli = indice.getJSONArray("verifiche").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("titolo") } }
        assertEquals(setOf("Tema", "Interrogazione"), titoli.toSet())
        assertTrue(v1.id != v2.id)
    }

    @Test
    fun ripristinoCompletoSuInstallazioneVuota() {
        val pdfA = importa(pdf("tema"), "tema.pdf")
        val imgA = importa(png("foto"), "foto.png")
        val v = salva("Tema", listOf(pdfA, imgA))
        val dati = esporta()

        val altra = File(tmp.root, "altro/tratto")
        File(altra, "indice.json").parentFile?.mkdirs()
        File(altra, "indice.json").writeText("""{"versione":1,"cartelle":[],"note":[]}""")
        ripristina(dati, ModoRipristino.UNISCI, altra)

        val nuovo = ArchivioVerifiche(ArchivioVerifiche.cartella(altra)).also { it.carica() }
        val tornata = nuovo.perId(v.id)
        assertEquals("Tema", tornata!!.titolo)
        assertEquals(2, tornata.allegati.size)
        val perNome = tornata.allegati.associateBy { it.nome }
        assertTrue(pdf("tema") contentEquals nuovo.file(perNome.getValue("tema.pdf")).readBytes())
        assertTrue(png("foto") contentEquals nuovo.file(perNome.getValue("foto.png")).readBytes())
        assertTrue(temporanei.listFiles().isNullOrEmpty())
    }

    @Test
    fun ripristinoSostituisciRiportaLeVerificheDelBackup() {
        val pdfA = importa(pdf("backup"), "backup.pdf")
        val v = salva("Dal backup", listOf(pdfA))
        val dati = esporta()
        // Dopo l'esportazione l'archivio locale cambia: un'altra verifica, un'altra vecchia.
        archivioVerifiche.elimina(v.id)
        val locale = salva("Solo locale", emptyList(), LocalDate.of(2026, 1, 1))

        ripristina(dati, ModoRipristino.SOSTITUISCI)

        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        assertEquals(listOf(v.id), dopo.verifiche.value.map { it.id })
        assertEquals("Dal backup", dopo.perId(v.id)!!.titolo)
        assertTrue(dopo.esiste(dopo.perId(v.id)!!.allegati.single()))
        assertFalse("la verifica solo locale sparisce con Sostituisci", dopo.perId(locale.id) != null)
        assertTrue(temporanei.listFiles().isNullOrEmpty())
    }

    @Test
    fun backupSenzaVerificheSiRipristina() {
        val dati = esporta()
        val voci = vociZip(dati)
        assertFalse(voci.keys.any { "verifiche" in it })

        // Sostituisci su un archivio che aveva una verifica locale: resta vuoto, senza errori.
        salva("Locale", emptyList())
        ripristina(dati, ModoRipristino.SOSTITUISCI)
        archivioVerifiche.ricarica()
        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        assertTrue(dopo.verifiche.value.isEmpty())

        // Unisci su un archivio con verifiche: le conserva.
        val w = salva("Da tenere", emptyList())
        ripristina(dati, ModoRipristino.UNISCI)
        val dopoUnisci = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        assertEquals(listOf(w.id), dopoUnisci.verifiche.value.map { it.id })
    }

    @Test
    fun unisciSenzaDatiLocaliAggiungeLeVerifiche() {
        val a = importa(pdf("uno"), "uno.pdf")
        val v = salva("Nuova", listOf(a))
        val dati = esporta()

        // Su un'altra installazione non c'e' ancora nulla.
        val altra = File(tmp.root, "altro/tratto")
        File(altra, "indice.json").parentFile?.mkdirs()
        File(altra, "indice.json").writeText("""{"versione":1,"cartelle":[],"note":[]}""")
        ripristina(dati, ModoRipristino.UNISCI, altra)

        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(altra)).also { it.carica() }
        assertEquals(v.id, dopo.verifiche.value.single().id)
        assertTrue(dopo.esiste(dopo.verifiche.value.single().allegati.single()))
    }

    @Test
    fun unisciConVerificheGiaPresentiNonPerdeNiente() {
        // Locale: A (id comune), B (solo locale).
        val aLocale = importa(pdf("locale A"), "a.pdf")
        val vA = salva("A", listOf(aLocale), LocalDate.of(2026, 3, 12))
        val vB = salva("B", emptyList(), LocalDate.of(2026, 3, 13))
        val dati = esporta()

        // La verifica locale A viene modificata dopo il backup; si aggiunge una verifica C solo locale.
        Thread.sleep(5)
        archivioVerifiche.salva(vA.copy(titolo = "A modificata localmente", descrizione = "diversa"))
        val vC = salva("C solo locale", emptyList(), LocalDate.of(2026, 3, 14))

        val r = ripristina(dati, ModoRipristino.UNISCI)
        assertEquals(0, r.aggiunte) // note: nessuna nota
        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        val titoli = dopo.verifiche.value.map { it.titolo }
        assertTrue(titoli.contains("A modificata localmente"))
        assertTrue(titoli.contains("B"))
        assertTrue(titoli.contains("C solo locale"))
        assertTrue("la versione del backup resta come copia", titoli.contains("A (copia)"))
        // L'allegato della copia e' ancora accessibile.
        val copia = dopo.verifiche.value.first { it.titolo == "A (copia)" }
        assertTrue(dopo.esiste(copia.allegati.single()))
    }

    @Test
    fun unisciDueVolteNonDuplicaLaCopia() {
        val a = importa(pdf("uno"), "uno.pdf")
        salva("A", listOf(a))
        val dati = esporta()
        Thread.sleep(5)
        val locale = archivioVerifiche.verifiche.value.single()
        archivioVerifiche.salva(locale.copy(descrizione = "cambiata"))

        ripristina(dati, ModoRipristino.UNISCI)
        val dopoPrimo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        val quantePrimo = dopoPrimo.verifiche.value.size
        ripristina(dati, ModoRipristino.UNISCI)
        val dopoSecondo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        assertEquals(quantePrimo, dopoSecondo.verifiche.value.size)
        assertTrue(dopoSecondo.verifiche.value.count { it.titolo == "A (copia)" } <= 1)
    }

    @Test
    fun allegatiMancantiNelBackupNonCreanoRiferimentiRotti() {
        val a = importa(pdf("presente"), "presente.pdf")
        val b = importa(pdf("sparito"), "sparito.pdf")
        val v = salva("Tema", listOf(a, b))
        val voci = vociZip(esporta())
        // Toglie dal backup il file del secondo allegato.
        voci.remove("tratto/verifiche/${b.file}")
        val dati = zip(*voci.map { it.key to it.value }.toTypedArray())

        // Sostituisci: la verifica resta, ma solo con l'allegato il cui file c'e'.
        ripristina(dati, ModoRipristino.SOSTITUISCI)
        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        val tornata = dopo.perId(v.id)!!
        assertEquals(listOf("presente.pdf"), tornata.allegati.map { it.nome })
        assertTrue(dopo.esiste(tornata.allegati.single()))
    }

    @Test
    fun indiceVerificheDanneggiatoNelBackupNonBloccaIlRipristino() {
        val v = salva("Tema", emptyList())
        val voci = vociZip(esporta())
        voci["tratto/verifiche/verifiche.json"] = "{non e' json".toByteArray()
        val dati = zip(*voci.map { it.key to it.value }.toTypedArray())

        // Nessuna eccezione: il ripristino riesce e l'archivio parte senza verifiche rotte.
        ripristina(dati, ModoRipristino.SOSTITUISCI)
        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        assertTrue(dopo.verifiche.value.isEmpty())
    }

    @Test
    fun verificaConIdNonValidoOAllegatoFuoriCartellaSiScarta() {
        val voci = vociZip(esporta())
        val cattivo = """{"versione":1,"verifiche":[
            {"id":"../fuori","titolo":"Cattiva","materia":"Storia","data":"2026-03-12","allegati":[]},
            {"id":"buona","titolo":"Buona","materia":"Storia","data":"2026-03-12","allegati":[
                {"id":"a1","nome":"x.pdf","tipo":"pdf","file":"../../fuori.pdf","dimensione":10}
            ]}
        ]}"""
        voci["tratto/verifiche/verifiche.json"] = cattivo.toByteArray()
        val dati = zip(*voci.map { it.key to it.value }.toTypedArray())

        ripristina(dati, ModoRipristino.SOSTITUISCI)
        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        assertEquals(listOf("buona"), dopo.verifiche.value.map { it.id })
        assertTrue("l'allegato con percorso non valido non resta", dopo.verifiche.value.single().allegati.isEmpty())
    }

    @Test
    fun ilBackupConservaDocumentiETentativi() {
        val orig = importa(pdf("originale"), "originale.pdf")
        val corr = importa(pdf("correzione"), "correzione.pdf")
        val bianca = importa(png("bianca"), "bianca.png")
        val v = archivioVerifiche.salva(
            Verifica(
                id = "",
                titolo = "Compito",
                materia = "Storia",
                data = LocalDate.of(2026, 3, 12),
                documenti = mapOf(
                    RuoloDocumento.ORIGINALE to orig,
                    RuoloDocumento.CORREZIONE to corr,
                    RuoloDocumento.BIANCA to bianca,
                ),
            ),
        )
        val t1 = archivioVerifiche.avviaTentativo(v.id)!!
        assertTrue(archivioVerifiche.chiudiTentativo(v.id, t1.id, StatoTentativo.COMPLETATO))
        val t2 = archivioVerifiche.avviaTentativo(v.id)!!
        assertTrue(archivioVerifiche.chiudiTentativo(v.id, t2.id, StatoTentativo.NON_VERIFICATO))
        val dati = esporta()

        val altra = File(tmp.root, "altro/tratto")
        File(altra, "indice.json").parentFile?.mkdirs()
        File(altra, "indice.json").writeText("""{"versione":1,"cartelle":[],"note":[]}""")
        ripristina(dati, ModoRipristino.UNISCI, altra)

        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(altra)).also { it.carica() }
        val tornata = dopo.perId(v.id)!!
        assertEquals(setOf(RuoloDocumento.ORIGINALE, RuoloDocumento.CORREZIONE, RuoloDocumento.BIANCA), tornata.documenti.keys)
        assertEquals("originale.pdf", tornata.documento(RuoloDocumento.ORIGINALE)?.nome)
        assertEquals("correzione.pdf", tornata.documento(RuoloDocumento.CORREZIONE)?.nome)
        assertEquals("bianca.png", tornata.documento(RuoloDocumento.BIANCA)?.nome)
        for (a in tornata.documenti.values) assertTrue(dopo.esiste(a))
        assertEquals(listOf(t1.id, t2.id), tornata.tentativi.map { it.id })
        assertEquals(listOf(StatoTentativo.COMPLETATO, StatoTentativo.NON_VERIFICATO), tornata.tentativi.map { it.stato })
        assertTrue(tornata.tentativi.all { it.concluso != null })
    }

    @Test
    fun archivioDanneggiatoNonSiRipristinaMaNonToccaVerificheEsistenti() {
        val a = importa(pdf("ok"), "ok.pdf")
        val v = salva("Locale", listOf(a))
        val dati = "non sono uno zip".toByteArray()
        try {
            ripristina(dati, ModoRipristino.SOSTITUISCI)
            throw AssertionError("serviva un errore")
        } catch (_: Exception) {
        }
        val dopo = ArchivioVerifiche(ArchivioVerifiche.cartella(radice)).also { it.carica() }
        assertEquals(v.id, dopo.verifiche.value.single().id)
        assertTrue(dopo.esiste(dopo.verifiche.value.single().allegati.single()))
        assertTrue(Archivio(radice, temporanei).let { File(it.radice, "verifiche").isDirectory })
    }
}
