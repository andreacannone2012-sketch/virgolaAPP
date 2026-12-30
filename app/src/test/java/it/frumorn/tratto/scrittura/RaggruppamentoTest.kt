package it.frumorn.tratto.scrittura

import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Tratto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RaggruppamentoTest {
    private var id = 0L

    /** Tratto polilinea con tempo per punto (ms) e campi pressione/inclinazione validi. */
    private fun tratto(punti: List<Pair<Float, Float>>, tempi: List<Float>? = null): Tratto {
        val n = punti.size
        val p = FloatArray(n * Tratto.CAMPI)
        for (i in 0 until n) {
            val o = i * Tratto.CAMPI
            p[o] = punti[i].first
            p[o + 1] = punti[i].second
            p[o + 2] = 0.5f
            p[o + 3] = -1f
            p[o + 4] = -1f
            p[o + 5] = tempi?.getOrNull(i) ?: (i * 8f)
        }
        return Tratto(id++, Penna.PENNA, 0, 2f, p)
    }

    private fun verticale(x: Float, alto: Float, basso: Float, tempi: List<Float>? = null) =
        tratto(listOf(x to alto, x to (alto + basso) / 2f, x to basso), tempi)

    /** Corpo di una lettera stampata: riquadro pieno [x, x+larghezza] x [alto, basso]. */
    private fun lettera(x: Float, alto: Float, basso: Float, larghezza: Float = 8f): Tratto =
        tratto(listOf(x to alto, x + larghezza / 2f to (alto + basso) / 2f, x + larghezza to basso, x to alto))

    /** Parola di [n] lettere alte [altezza], con [passo] tra un inizio e l'altro. */
    private fun parola(x0: Float, base: Float, n: Int, altezza: Float = 15f, passo: Float = 10f, larghezza: Float = 8f): List<Tratto> =
        (0 until n).map { i -> lettera(x0 + i * passo, base - altezza, base, larghezza) }

    /** P con gambo alto e semicerchio separato: la forma del problema descritto. */
    private fun pInDueTratti(tempi: List<Float>? = null): Pair<Tratto, Tratto> {
        val gambo = verticale(100f, 0f, 100f, tempi)
        val semicerchio = tratto(
            listOf(100f to 0f, 112f to 4f, 125f to 10f, 125f to 14f, 112f to 20f, 100f to 20f),
            tempi,
        )
        return gambo to semicerchio
    }

    @Test
    fun letteraInPiuTrattiGamboESemicerchioRestanoInsieme() {
        val (gambo, semicerchio) = pInDueTratti()
        val righe = Raggruppamento.raggruppa(listOf(semicerchio, gambo))
        assertEquals("La P deve stare in una sola riga", 1, righe.size)
        assertEquals("La P deve essere una sola parola", 1, righe[0].parole.size)
        assertEquals(setOf(gambo.id, semicerchio.id), righe[0].parole[0].tratti.map { it.id }.toSet())
    }

    @Test
    fun letteraConAstaEBarraRestaUnaSolaParola() {
        // T: barra orizzontale e asta verticale separate come tratti, ma si toccano.
        val barra = tratto(listOf(90f to 85f, 100f to 86f, 110f to 87f))
        val asta = verticale(100f, 85f, 105f)
        val righe = Raggruppamento.raggruppa(listOf(asta, barra))
        assertEquals(1, righe.size)
        assertEquals(1, righe[0].parole.size)
        assertEquals(setOf(barra.id, asta.id), righe[0].parole[0].tratti.map { it.id }.toSet())
        val sel = Raggruppamento.seleziona(listOf(asta, barra), 101f, 95f)
        assertEquals(setOf(barra.id, asta.id), sel!!.tratti.map { it.id }.toSet())
    }

    @Test
    fun letteraCompostaDaPiuTrattiNonSpezzaLaParola() {
        // "Ti": la T in due tratti e la i con il puntino.
        val barraT = tratto(listOf(90f to 85f, 100f to 86f, 110f to 87f))
        val astaT = verticale(100f, 85f, 105f)
        val astaI = verticale(120f, 85f, 100f)
        val puntinoI = tratto(listOf(120f to 78f, 122f to 79f))
        val tutti = listOf(barraT, astaT, astaI, puntinoI)
        val righe = Raggruppamento.raggruppa(tutti)
        assertEquals(1, righe.size)
        assertEquals("La i non deve fare una parola a se'", 1, righe[0].parole.size)
        assertEquals(tutti.map { it.id }.toSet(), righe[0].parole[0].tratti.map { it.id }.toSet())
    }

    @Test
    fun pConGamboESemicerchioSeparatiSiSelezionaIntera() {
        val (gambo, semicerchio) = pInDueTratti()
        // Il tocco cade sul semicerchio, ma deve prendere anche il gambo.
        val sel = Raggruppamento.seleziona(listOf(gambo, semicerchio), 115f, 12f)
        assertNotNull(sel)
        assertEquals(setOf(gambo.id, semicerchio.id), sel!!.tratti.map { it.id }.toSet())
    }

    @Test
    fun pauseDiDiversaDurataNonCambianoLaSelezione() {
        val (gambo, semicerchio) = pInDueTratti()
        val breve = Raggruppamento.seleziona(listOf(gambo, semicerchio), 115f, 12f)
        val lunga = Raggruppamento.seleziona(listOf(gambo, semicerchio), 115f, 12f)
        assertEquals(breve!!.tratti.map { it.id }.toSet(), lunga!!.tratti.map { it.id }.toSet())

        // Tempi molto distanti (pausa lunga mentre si scrive): la geometria non cambia.
        val gamboPausa = verticale(100f, 0f, 100f, listOf(0f, 5000f, 9000f))
        val cerchioPausa = tratto(
            listOf(100f to 0f, 112f to 4f, 125f to 10f, 125f to 14f, 112f to 20f, 100f to 20f),
            listOf(10000f, 10200f, 10400f, 10600f, 10800f, 11000f),
        )
        val sel = Raggruppamento.seleziona(listOf(gamboPausa, cerchioPausa), 115f, 12f)
        assertNotNull(sel)
        assertEquals(setOf(gamboPausa.id, cerchioPausa.id), sel!!.tratti.map { it.id }.toSet())
    }

    @Test
    fun parolaConCaratteriMoltoRavvicinatiRestaUnaParola() {
        // Lettere larghe 8 con solo 2 unita' di vuoto tra loro: molto vicine, ma una sola parola.
        val strette = parola(40f, 100f, 4, altezza = 15f, passo = 10f, larghezza = 8f)
        val righe = Raggruppamento.raggruppa(strette)
        assertEquals(1, righe.size)
        assertEquals(4, righe[0].lettere.size)
        assertEquals("Le lettere ravvicinate non devono spezzare la parola", 1, righe[0].parole.size)
        assertEquals(strette.map { it.id }.toSet(), righe[0].parole[0].tratti.map { it.id }.toSet())
        val sel = Raggruppamento.seleziona(strette, 55f, 92f)
        assertEquals(strette.map { it.id }.toSet(), sel!!.tratti.map { it.id }.toSet())
    }

    @Test
    fun parolaCorsivaRestaUnaParola() {
        // Due gesti corsivi che si sovrappongono orizzontalmente formano "on".
        val primo = tratto(listOf(40f to 100f, 45f to 85f, 55f to 85f, 55f to 100f, 50f to 105f))
        val secondo = tratto(listOf(58f to 85f, 65f to 85f, 70f to 100f, 80f to 100f, 85f to 88f))
        val righe = Raggruppamento.raggruppa(listOf(primo, secondo))
        assertEquals(1, righe.size)
        assertEquals(1, righe[0].parole.size)
        assertEquals(setOf(primo.id, secondo.id), righe[0].parole[0].tratti.map { it.id }.toSet())
        val sel = Raggruppamento.seleziona(listOf(primo, secondo), 75f, 95f)
        assertEquals(setOf(primo.id, secondo.id), sel!!.tratti.map { it.id }.toSet())
    }

    @Test
    fun piuParoleSullaStessaRigaRestanoDistinteMaFormanoUnaFrase() {
        val prima = parola(40f, 100f, 3)
        val seconda = parola(95f, 100f, 4)
        val tutte = prima + seconda
        val righe = Raggruppamento.raggruppa(tutte)
        assertEquals(1, righe.size)
        assertEquals("Due parole separate da un vuoto largo", 2, righe[0].parole.size)
        assertEquals(prima.map { it.id }.toSet(), righe[0].parole[0].tratti.map { it.id }.toSet())
        assertEquals(seconda.map { it.id }.toSet(), righe[0].parole[1].tratti.map { it.id }.toSet())
        // Il doppio tocco prende la riga intera: una frase continua, non una parola sola.
        val sel = Raggruppamento.seleziona(tutte, 45f, 92f)
        assertEquals(tutte.map { it.id }.toSet(), sel!!.tratti.map { it.id }.toSet())
        assertEquals("ciao mondo", Raggruppamento.componiFrase(listOf("ciao", "mondo")))
    }

    @Test
    fun fraseInteraMantieneParoleEStrutturaContinua() {
        val parole = parola(40f, 100f, 2) + parola(80f, 100f, 4) + parola(135f, 100f, 5)
        val righe = Raggruppamento.raggruppa(parole)
        assertEquals(1, righe.size)
        assertEquals(3, righe[0].parole.size)
        val sel = Raggruppamento.seleziona(parole, 145f, 94f)
        assertNotNull(sel)
        assertEquals(parole.map { it.id }.toSet(), sel!!.tratti.map { it.id }.toSet())
        assertEquals("La frase intera deve restare continua", 3, sel.riga.parole.size)
        assertEquals("la gatta dorme", Raggruppamento.componiFrase(listOf("la", "gatta", "dorme")))
        assertEquals("non separare", Raggruppamento.componiFrase(listOf("non", "", "  separare  ")))
    }

    @Test
    fun dueFrasiSuRigheDiverseRestanoDistinte() {
        val riga1 = parola(40f, 55f, 3) + parola(90f, 55f, 4)
        val riga2 = parola(40f, 105f, 2) + parola(95f, 105f, 5)
        val tutte = riga1 + riga2
        val righe = Raggruppamento.raggruppa(tutte)
        assertEquals(2, righe.size)
        val sel1 = Raggruppamento.seleziona(tutte, 45f, 48f)
        assertEquals(riga1.map { it.id }.toSet(), sel1!!.tratti.map { it.id }.toSet())
        val sel2 = Raggruppamento.seleziona(tutte, 45f, 98f)
        assertEquals(riga2.map { it.id }.toSet(), sel2!!.tratti.map { it.id }.toSet())
        assertEquals(
            "prima frase\nseconda frase",
            Raggruppamento.componiTesto(listOf(listOf("prima", "frase"), listOf("seconda", "frase"))),
        )
    }

    @Test
    fun paroleConSpaziatureIrregolariSiDividonoNelPuntoGiusto() {
        // Dentro la parola: vuoti di 2 e 5. Tra le parole: vuoto di 20 (altezza tipica 15).
        val a = lettera(40f, 85f, 100f)      // 40..48
        val b = lettera(50f, 85f, 100f)      // 50..58 (vuoto 2)
        val c = lettera(63f, 85f, 100f)      // 63..71 (vuoto 5)
        val d = lettera(91f, 85f, 100f)      // 91..99 (vuoto 20: parola nuova)
        val e = lettera(101f, 85f, 100f)     // 101..109 (vuoto 2)
        val tutte = listOf(a, b, c, d, e)
        val righe = Raggruppamento.raggruppa(tutte)
        assertEquals(1, righe.size)
        assertEquals(2, righe[0].parole.size)
        assertEquals(setOf(a.id, b.id, c.id), righe[0].parole[0].tratti.map { it.id }.toSet())
        assertEquals(setOf(d.id, e.id), righe[0].parole[1].tratti.map { it.id }.toSet())
    }

    @Test
    fun puntiniEAccentiVannoConLaParolaGiusta() {
        val prima = listOf(lettera(40f, 85f, 100f), lettera(50f, 85f, 100f), lettera(60f, 85f, 100f))
        val puntino = lettera(50f, 78f, 80f, larghezza = 2f)
        val accento = tratto(listOf(60f to 72f, 64f to 76f))
        val seconda = listOf(lettera(100f, 85f, 100f), lettera(110f, 85f, 100f))
        val puntino2 = lettera(110f, 78f, 80f, larghezza = 2f)
        val tutte = prima + listOf(puntino, accento) + seconda + listOf(puntino2)
        val righe = Raggruppamento.raggruppa(tutte)
        assertEquals(1, righe.size)
        assertEquals("Puntini e accenti non fanno parole a se'", 2, righe[0].parole.size)
        assertEquals((prima + puntino + accento).map { it.id }.toSet(), righe[0].parole[0].tratti.map { it.id }.toSet())
        assertEquals((seconda + puntino2).map { it.id }.toSet(), righe[0].parole[1].tratti.map { it.id }.toSet())
        // Anche toccando il puntino si prende tutta la frase.
        val selPuntino = Raggruppamento.seleziona(tutte, 50f, 79f)
        assertNotNull(selPuntino)
        assertEquals(tutte.map { it.id }.toSet(), selPuntino!!.tratti.map { it.id }.toSet())
    }

    @Test
    fun paroleVicineNonSiIncludonoAVicendaNelleParole() {
        val prima = listOf(verticale(40f, 85f, 100f), verticale(50f, 85f, 100f))
        val seconda = listOf(verticale(90f, 85f, 100f), verticale(100f, 85f, 100f))
        val tutte = prima + seconda
        // Vuoto di 40 unita' tra le due parole (altezza tipica 15): due parole distinte.
        val righe = Raggruppamento.raggruppa(tutte)
        assertEquals(1, righe.size)
        assertEquals(2, righe[0].parole.size)
        assertEquals(prima.map { it.id }.toSet(), righe[0].parole[0].tratti.map { it.id }.toSet())
        assertEquals(seconda.map { it.id }.toSet(), righe[0].parole[1].tratti.map { it.id }.toSet())
    }

    @Test
    fun toccoLontanoDallaScritturaNonSelezionaNulla() {
        val parola = listOf(lettera(40f, 85f, 100f), lettera(50f, 85f, 100f))
        assertNull(Raggruppamento.seleziona(parola, 500f, 500f))
        assertNull(Raggruppamento.seleziona(parola, 400f, 92f))
    }

    @Test
    fun ordineDiScritturaConservato() {
        val tardi = verticale(40f, 85f, 100f)
        val presto = verticale(50f, 85f, 100f)
        val sel = Raggruppamento.seleziona(listOf(tardi, presto), 45f, 92f)
        assertEquals(listOf(tardi.id, presto.id), sel!!.tratti.map { it.id })
    }
}
