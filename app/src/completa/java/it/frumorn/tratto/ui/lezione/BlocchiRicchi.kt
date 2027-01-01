package it.frumorn.tratto.ui.lezione

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.accentoTesto
import it.frumorn.tratto.lezione.Blocco
import it.frumorn.tratto.lezione.NodoMappa

/**
 * Misure e stili della lavagna interna alle Lezioni, allineati alla scala del trasferimento in nota.
 * Titoli e testi a mano usano Caveat, i testi di lettura usano Patrick Hand.
 */
internal object StiliLezione {
    const val TITOLO = 54
    const val TESTO = 38
    const val TESTO_PICCOLO = 30
    const val EVIDENZIATO = 38
    const val TITOLO_SCHEDA = 45
    const val TESTO_SCHEDA = 27
    const val ESEMPIO = 26
    const val ETICHETTA_ESEMPIO = 28
    const val NOTA = 24
    const val BOX = 26
    const val MAPPA_CENTRO = 28
    const val MAPPA_NODO = 24
    const val MAPPA_LEGAME = 24

    fun mano(c: Caratteri, dim: Int): TextStyle =
        TextStyle(fontFamily = c.mano, fontWeight = FontWeight.SemiBold, fontSize = dim.sp, lineHeight = (dim * 1.14f).sp)

    fun etichetta(c: Caratteri, dim: Int): TextStyle =
        TextStyle(fontFamily = c.etichette, fontSize = dim.sp, lineHeight = (dim * 1.3f).sp)
}

/**
 * I blocchi "ricchi" della lavagna: def (definizione con esempio), ex (esempio), list (riepilogo) e
 * map (mappa concettuale ad albero). Si scrivono a poco a poco come gli altri: [Taglio] distribuisce
 * i caratteri gia' scritti sui vari testi nello stesso ordine di [Blocco.segmenti].
 */
internal class Parte(val testo: String, val raggiunta: Boolean)

internal class Taglio(private var rimasti: Int, private val cursore: Boolean) {
    fun prossimo(s: String): Parte {
        val k = rimasti.coerceIn(0, s.length)
        val raggiunta = s.isNotEmpty() && rimasti > 0
        val incorso = cursore && raggiunta && k < s.length
        rimasti -= s.length
        return Parte(s.take(k) + if (incorso) "\u258F" else "", raggiunta)
    }
}

internal class NodoVisibile(val legame: Parte, val testo: Parte, val figli: List<NodoVisibile>) {
    val mostra: Boolean get() = legame.raggiunta || testo.raggiunta
}

/** Stesso ordine di [NodoMappa.segmenti]: legame, testo, poi i figli. */
internal fun costruisci(nodi: List<NodoMappa>, t: Taglio): List<NodoVisibile> =
    nodi.map { n ->
        val legame = t.prossimo(n.legame)
        val testo = t.prossimo(n.testo)
        NodoVisibile(legame, testo, costruisci(n.figli, t))
    }

private fun Modifier.tratteggiato(colore: Color, raggio: Dp, spessore: Dp = 2.dp): Modifier = drawBehind {
    val s = spessore.toPx()
    drawRoundRect(
        color = colore,
        topLeft = Offset(s / 2, s / 2),
        size = Size(size.width - s, size.height - s),
        cornerRadius = CornerRadius(raggio.toPx()),
        style = Stroke(s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 7.dp.toPx()))),
    )
}

@Composable
internal fun BloccoRicco(b: Blocco, scritti: Int, attivo: Boolean, c: Caratteri) {
    val inchiostro = MaterialTheme.colorScheme.onBackground
    val giallo = VirgolaGiallo
    val accento = MaterialTheme.colorScheme.accentoTesto
    val etichettaEsempio = MaterialTheme.colorScheme.onSurfaceVariant
    val t = Taglio(scritti, attivo && scritti < b.lunghezza)
    val scheda = RoundedCornerShape(18.dp)

    @Composable
    fun Scheda(contenuto: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxWidth()
                .background(giallo.copy(alpha = 0.12f), scheda)
                .border(1.5.dp, giallo, scheda)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { contenuto() }
    }

    @Composable
    fun Esempio(testo: String) {
        // L'etichetta si mette solo se il testo non la contiene gia' (evita «Esempio Esempio:»).
        val giaEtichettato = testo.trimStart().startsWith("Esempio", ignoreCase = true)
        val forma = RoundedCornerShape(12.dp)
        Column(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow, forma)
                .tratteggiato(etichettaEsempio, 12.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!giaEtichettato) {
                Text("Esempio", color = etichettaEsempio, style = StiliLezione.mano(c, StiliLezione.ETICHETTA_ESEMPIO))
            }
            Text(
                formatta(testo), color = inchiostro,
                style = StiliLezione.etichetta(c, StiliLezione.ESEMPIO), modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    when (b.tipo) {
        "def" -> {
            val termine = t.prossimo(b.testo)
            val corpo = t.prossimo(b.corpo.orEmpty())
            val esempio = t.prossimo(b.esempio.orEmpty())
            Scheda {
                Text(formatta(termine.testo), color = accento, style = StiliLezione.mano(c, StiliLezione.TITOLO_SCHEDA))
                if (corpo.raggiunta) Text(
                    formatta(corpo.testo), color = inchiostro,
                    style = StiliLezione.etichetta(c, StiliLezione.TESTO_SCHEDA), modifier = Modifier.fillMaxWidth(),
                )
                if (esempio.raggiunta) Esempio(esempio.testo)
            }
        }
        "ex" -> {
            val corpo = t.prossimo(b.corpo.orEmpty())
            Esempio(corpo.testo)
        }
        "list" -> {
            val titolo = t.prossimo(b.testo)
            val voci = b.voci.map { t.prossimo(it) }
            Scheda {
                if (titolo.raggiunta) Text(formatta(titolo.testo), color = accento, style = StiliLezione.mano(c, StiliLezione.TITOLO_SCHEDA))
                voci.filter { it.raggiunta }.forEach { v ->
                    Row(Modifier.fillMaxWidth()) {
                        Text("•", Modifier.padding(end = 10.dp), color = accento, style = StiliLezione.etichetta(c, StiliLezione.TESTO_SCHEDA))
                        Text(
                            formatta(v.testo), color = inchiostro,
                            style = StiliLezione.etichetta(c, StiliLezione.TESTO_SCHEDA), modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        "map" -> {
            val centro = t.prossimo(b.testo)
            val nodi = costruisci(b.nodi, t)
            if (scritti > 0) MappaLezione(centro, nodi.filter { it.mostra }, inchiostro, accento, c)
        }
    }
}
