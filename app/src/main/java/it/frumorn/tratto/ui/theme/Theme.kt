package it.frumorn.tratto.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.luminance

enum class Tema { SISTEMA, CHIARO, SCURO }

/** Colore leggibile per icone e testi che rappresentano l'accento su una superficie. */
val ColorScheme.accentoTesto: androidx.compose.ui.graphics.Color
    get() = if (primary.luminance() > 0.5f && background.luminance() > 0.5f) onPrimaryContainer else primary

@Composable
fun TrattoTheme(
    tema: Tema = Tema.SISTEMA,
    content: @Composable () -> Unit,
) {
    val scuro = when (tema) {
        Tema.SISTEMA -> isSystemInDarkTheme()
        Tema.CHIARO -> false
        Tema.SCURO -> true
    }
    val schema = if (scuro) TrattoDark else TrattoLight
    CompositionLocalProvider(LocalTrattoColors provides if (scuro) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = schema,
            typography = TrattoType,
            // Forme morbide permanenti: sono parte del linguaggio Material 3 Expressive di Virgola.
            shapes = ShapesArrotondato,
        ) {
            CompositionLocalProvider(LocalContentColor provides schema.onBackground, content = content)
        }
    }
}
