package it.frumorn.tratto.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import it.frumorn.tratto.R

/**
 * Allo è il carattere dell'interfaccia. Il file è un font variabile con tre assi:
 * wght 100–900, opsz 9–32 e ROND 0–100. Ogni stile usa pesi reali del file, senza
 * grassetti sintetici: Regular per i testi, Medium per controlli ed etichette,
 * SemiBold per titoli e sezioni, Bold per il titolo principale e gli accenti.
 */
@OptIn(ExperimentalTextApi::class)
private fun allo(opticalSize: Int): FontFamily {
    fun face(weight: FontWeight) = Font(
        resId = R.font.allo_variable,
        weight = weight,
        variationSettings = FontVariation.Settings(
            weight,
            FontStyle.Normal,
            FontVariation.Setting("ROND", 68f),
            FontVariation.Setting("opsz", opticalSize.coerceIn(9, 32).toFloat()),
        ),
    )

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

private val AlloText = allo(14)
private val AlloDisplay = allo(32)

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

private fun s(size: Int, line: Int, w: FontWeight, track: Double = 0.0) = TextStyle(
    fontFamily = if (size >= 24) AlloDisplay else AlloText,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = w,
    letterSpacing = track.em,
)

val TrattoType = Typography(
    displayLarge = s(52, 55, FontWeight.Normal, -0.025),
    displayMedium = s(44, 48, FontWeight.Normal, -0.025),
    displaySmall = s(36, 39, FontWeight.Normal, -0.025),
    headlineLarge = s(34, 38, FontWeight.Bold, -0.025),
    headlineMedium = s(28, 32, FontWeight.SemiBold, -0.02),
    headlineSmall = s(24, 30, FontWeight.SemiBold, -0.02),
    titleLarge = s(22, 29, FontWeight.SemiBold, -0.02),
    titleMedium = s(18, 25, FontWeight.SemiBold, -0.015),
    titleSmall = s(14, 20, FontWeight.SemiBold),
    bodyLarge = s(17, 25, FontWeight.Normal, -0.01),
    bodyMedium = s(15, 22, FontWeight.Normal),
    bodySmall = s(13, 20, FontWeight.Normal),
    labelLarge = s(14, 20, FontWeight.Medium),
    labelMedium = s(12, 16, FontWeight.Medium, 0.06),
    labelSmall = s(11, 16, FontWeight.Medium),
)

/** Sopratitolo in maiuscolo per le etichette di sezione. */
val Eyebrow = s(12, 16, FontWeight.SemiBold, 0.09)
