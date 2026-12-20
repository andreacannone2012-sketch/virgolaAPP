package it.frumorn.tratto.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import it.frumorn.tratto.R

/**
 * Allo è il carattere dell'interfaccia. Ogni stile usa il font variabile originale:
 * peso e dimensione ottica seguono il ruolo tipografico, mentre ROND rende le forme
 * più morbide senza trasformarle in un display font.
 */
@OptIn(ExperimentalTextApi::class)
private fun allo(opticalSize: Int): FontFamily {
    fun face(weightValue: Int, weight: FontWeight) = Font(
        resId = R.font.allo_variable,
        weight = weight,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weightValue),
            FontVariation.Setting("ROND", 68f),
            FontVariation.Setting("opsz", opticalSize.coerceIn(9, 32).toFloat()),
        ),
    )

    // Dichiarare tutti i pesi consente a Compose di selezionare davvero il glifo
    // corretto per ogni TextStyle e per gli SpanStyle in grassetto.
    return FontFamily(
        face(100, FontWeight.Thin),
        face(200, FontWeight.ExtraLight),
        face(300, FontWeight.Light),
        face(400, FontWeight.Normal),
        face(500, FontWeight.Medium),
        face(600, FontWeight.SemiBold),
        face(700, FontWeight.Bold),
        face(800, FontWeight.ExtraBold),
        face(900, FontWeight.Black),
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
    headlineMedium = s(28, 32, FontWeight.Bold, -0.02),
    headlineSmall = s(24, 30, FontWeight.SemiBold, -0.02),
    titleLarge = s(22, 29, FontWeight.SemiBold, -0.02),
    titleMedium = s(18, 25, FontWeight.Bold, -0.015),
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
