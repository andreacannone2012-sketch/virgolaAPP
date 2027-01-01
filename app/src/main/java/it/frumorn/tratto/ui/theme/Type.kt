package it.frumorn.tratto.ui.theme

import android.content.Context
import android.graphics.Typeface as AndroidTypeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import it.frumorn.tratto.R
import java.util.concurrent.ConcurrentHashMap

/**
 * Allo è il carattere dell'interfaccia. Il file è un font variabile con tre assi:
 * wght 100–900, opsz 9–32 e ROND 0–100 (0 netto, 50 amichevole, 100 tondo).
 *
 * La gerarchia separa i ruoli su tutti i parametri disponibili:
 * - dimensione e interlinea: titoli grandi e compatti, testi più piccoli e ariosi;
 * - peso: Regular 400 per i testi, Medium 500 per i controlli, SemiBold 600 per
 *   titoli brevi ed etichette, Bold 700 per sezioni e dialoghi, ExtraBold 800 per
 *   display e titoli di sezione, Black 900 per i titoli principali;
 * - spaziatura: negativa e stretta sui titoli, aperta su testi piccoli ed etichette;
 * - opsz: 32 per i titoli, 20 per i sottotitoli, 14 per i testi, 11–12 per il testo piccolo;
 * - ROND: 40 netto sui titoli, 58 sui sottotitoli, 72–86 più morbido su testi ed etichette,
 *   100 tondo sui titoli principali (gli stessi assi del glifo del logo).
 * Ogni stile usa pesi reali del file, senza grassetti sintetici.
 */
/**
 * Una faccia di Allo. Il Typeface viene costruito con gli assi già incorporati
 * (Font.Builder + setFontVariationSettings): non dipende da Paint.getTypeface(),
 * che su Android 16 restituisce il Typeface di base senza le variazioni.
 */
@OptIn(ExperimentalTextApi::class)
private class AlloFace(
    val opticalSize: Float,
    val roundness: Float,
    override val weight: FontWeight,
) : AndroidFont(FontLoadingStrategy.Blocking, AlloLoader, FontVariation.Settings()) {
    override val style: FontStyle get() = FontStyle.Normal
}

@OptIn(ExperimentalTextApi::class)
private object AlloLoader : AndroidFont.TypefaceLoader {
    private val cache = ConcurrentHashMap<String, AndroidTypeface>()

    override fun loadBlocking(context: Context, font: AndroidFont): AndroidTypeface {
        val f = font as AlloFace
        val adjustment = context.resources.configuration.fontWeightAdjustment
            .let { if (it == Int.MAX_VALUE) 0 else it }
        val wght = (f.weight.weight + adjustment).coerceIn(1, 1000)
        val key = "$wght|${f.roundness}|${f.opticalSize}"
        return cache[key] ?: run {
            val platform = PlatformFont.Builder(context.resources, R.font.allo_variable)
                .setWeight(wght)
                .setFontVariationSettings(
                    "'wght' $wght,'ital' 0,'ROND' ${f.roundness},'opsz' ${f.opticalSize}",
                )
                .build()
            val family = PlatformFontFamily.Builder(platform).build()
            AndroidTypeface.CustomFallbackBuilder(family)
                .setSystemFallback("sans-serif")
                .build()
                .also { cache[key] = it }
        }
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): AndroidTypeface = loadBlocking(context, font)
}

@OptIn(ExperimentalTextApi::class)
private fun allo(opticalSize: Float, roundness: Float): FontFamily {
    val opsz = opticalSize.coerceIn(9f, 32f)
    fun face(weight: FontWeight) = AlloFace(opticalSize = opsz, roundness = roundness, weight = weight)

    // Dichiarare tutti i pesi consente a Compose di selezionare davvero il glifo
    // corretto per ogni TextStyle e per gli SpanStyle in grassetto.
    return FontFamily(
        face(FontWeight.Thin),
        face(FontWeight.ExtraLight),
        face(FontWeight.Light),
        face(FontWeight.Normal),
        face(FontWeight.Medium),
        face(FontWeight.SemiBold),
        face(FontWeight.Bold),
        face(FontWeight.ExtraBold),
        face(FontWeight.Black),
    )
}

private val AlloDisplay = allo(opticalSize = 32f, roundness = 40f)
// Stessi assi del glifo del logo: wght 900, ROND 100, opsz 32 (usato solo dai titoli principali).
private val AlloTitolo = allo(opticalSize = 32f, roundness = 100f)
private val AlloTitle = allo(opticalSize = 20f, roundness = 58f)
private val AlloText = allo(opticalSize = 14f, roundness = 72f)
private val AlloSmall = allo(opticalSize = 12f, roundness = 78f)
private val AlloLabel = allo(opticalSize = 11f, roundness = 86f)

/**
 * Manrope resta disponibile per i documenti e le caselle di testo già salvate:
 * cambiare il carattere dell'interfaccia non deve alterare l'aspetto degli appunti.
 */
val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
)

private fun s(family: FontFamily, size: Int, line: Int, w: FontWeight, track: Double = 0.0) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = w,
    letterSpacing = track.em,
)

val TrattoType = Typography(
    displayLarge = s(AlloDisplay, 88, 86, FontWeight.ExtraBold, -0.045),
    displayMedium = s(AlloDisplay, 64, 64, FontWeight.ExtraBold, -0.04),
    displaySmall = s(AlloDisplay, 52, 54, FontWeight.ExtraBold, -0.035),
    headlineLarge = s(AlloDisplay, 36, 38, FontWeight.ExtraBold, -0.035),
    headlineMedium = s(AlloDisplay, 30, 33, FontWeight.Bold, -0.025),
    headlineSmall = s(AlloDisplay, 27, 31, FontWeight.Bold, -0.02),
    titleLarge = s(AlloTitle, 22, 27, FontWeight.Bold, -0.015),
    titleMedium = s(AlloTitle, 18, 23, FontWeight.SemiBold, -0.01),
    titleSmall = s(AlloTitle, 15, 20, FontWeight.SemiBold),
    bodyLarge = s(AlloText, 18, 29, FontWeight.Normal, -0.005),
    bodyMedium = s(AlloText, 16, 26, FontWeight.Normal),
    bodySmall = s(AlloSmall, 13, 20, FontWeight.Normal, 0.01),
    labelLarge = s(AlloLabel, 13, 17, FontWeight.Medium, 0.05),
    labelMedium = s(AlloLabel, 12, 15, FontWeight.SemiBold, 0.09),
    labelSmall = s(AlloLabel, 11, 14, FontWeight.SemiBold, 0.07),
)

/**
 * Titolo principale delle sezioni (Virgola, Preferite, Libri, Cestino, Lezioni, Impostazioni):
 * la personalità del glifo del logo con gli assi reali di Allo (wght 900, ROND 100, opsz 32).
 * 34sp invece di 36sp: il peso Black e il ROND 100 allargano i glifi, così il titolo resta
 * della stessa larghezza di prima e lascia spazio alle linguette anche su telefono.
 * Interlinea 42: l'altezza naturale del carattere a 34sp (33 sopra la base + 9 sotto), così
 * la coda di p e g di "Impostazioni" e "Preferite" non viene tagliata dalla riga singola.
 */
val TitoloPrincipale = s(AlloTitolo, 34, 42, FontWeight.Black, -0.035)

/** Scritta «virgola» dell'apertura: esattamente il glifo del logo (Allo 900, ROND 100, opsz 32). */
val MarchioApertura = s(AlloTitolo, 46, 54, FontWeight.Black, -0.03)

/** Sopratitolo in maiuscolo per le etichette di sezione. */
val Eyebrow = s(AlloLabel, 11, 14, FontWeight.Bold, 0.16)
