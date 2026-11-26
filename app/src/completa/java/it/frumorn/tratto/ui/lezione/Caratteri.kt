package it.frumorn.tratto.ui.lezione

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * I due caratteri "a mano" del sito: Caveat per titoli e formule, Patrick Hand per etichette e
 * riquadri. I file (licenza OFL) vanno in app/src/completa/assets/fonts; se mancano si usa il
 * corsivo di sistema, senza errori.
 */
class Caratteri(val mano: FontFamily, val etichette: FontFamily)

@Composable
fun rememberCaratteri(): Caratteri {
    val contesto = LocalContext.current
    return remember {
        val presenti = runCatching { contesto.assets.list("fonts")?.toSet() }.getOrNull().orEmpty()
        Caratteri(
            mano = if ("Caveat.ttf" in presenti) {
                FontFamily(
                    Font(
                        "fonts/Caveat.ttf", contesto.assets, FontWeight.SemiBold,
                        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
                    ),
                )
            } else FontFamily.Cursive,
            etichette = if ("PatrickHand-Regular.ttf" in presenti) {
                FontFamily(Font("fonts/PatrickHand-Regular.ttf", contesto.assets))
            } else FontFamily.Cursive,
        )
    }
}
