package it.frumorn.tratto.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Unico colore di marca: il giallo Virgola. Gli altri toni sono superfici neutre o stati semantici. */
val VirgolaGiallo = Color(0xFFFFCA26)
val VirgolaInchiostro = Color(0xFF26231B)

val TrattoLight = lightColorScheme(
    // Il colore primario resta scuro per testi e azioni accessibili; il giallo vive nel contenitore.
    primary = VirgolaInchiostro,
    onPrimary = VirgolaGiallo,
    primaryContainer = VirgolaGiallo,
    onPrimaryContainer = VirgolaInchiostro,
    inversePrimary = VirgolaGiallo,
    secondary = VirgolaInchiostro,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAE8DE),
    onSecondaryContainer = VirgolaInchiostro,
    tertiary = Color(0xFF625D50),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE5E0D3),
    onTertiaryContainer = Color(0xFF29261F),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFD9D8CE),
    onBackground = VirgolaInchiostro,
    surface = Color(0xFFFBFAF6),
    onSurface = VirgolaInchiostro,
    surfaceVariant = Color(0xFFE7E5DB),
    onSurfaceVariant = Color(0xFF49463D),
    surfaceTint = VirgolaGiallo,
    inverseSurface = Color(0xFF302E27),
    inverseOnSurface = Color(0xFFF4F0E6),
    outline = Color(0xFF79766B),
    outlineVariant = Color(0xFFC6C3B7),
    scrim = Color(0xFF1B1A15),
    surfaceBright = Color(0xFFFBFAF6),
    surfaceDim = Color(0xFFD1CFC4),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F1EA),
    // Gli oggetti (pillole, menu, finestre, tavolozza, pannelli) sono tutti dello stesso bianco caldo: si staccano dal fondo e sono coerenti fra loro.
    surfaceContainer = Color(0xFFFAF9F5),
    surfaceContainerHigh = Color(0xFFFAF9F5),
    surfaceContainerHighest = Color(0xFFFFFFFF),
)

val TrattoDark = darkColorScheme(
    primary = VirgolaGiallo,
    onPrimary = VirgolaInchiostro,
    primaryContainer = Color(0xFF4A3A00),
    onPrimaryContainer = Color(0xFFFFE9A6),
    inversePrimary = Color(0xFF805B00),
    secondary = VirgolaGiallo,
    onSecondary = VirgolaInchiostro,
    secondaryContainer = Color(0xFF3A3220),
    onSecondaryContainer = Color(0xFFFFE9A6),
    tertiary = Color(0xFFC7C0B1),
    onTertiary = Color(0xFF29261F),
    tertiaryContainer = Color(0xFF403B31),
    onTertiaryContainer = Color(0xFFE9E2D3),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF191813),
    onBackground = Color(0xFFF1EDE3),
    surface = Color(0xFF211F19),
    onSurface = Color(0xFFF1EDE3),
    surfaceVariant = Color(0xFF39362E),
    onSurfaceVariant = Color(0xFFC9C4B7),
    surfaceTint = VirgolaGiallo,
    inverseSurface = Color(0xFFF1EDE3),
    inverseOnSurface = Color(0xFF302E27),
    outline = Color(0xFF938D80),
    outlineVariant = Color(0xFF49453B),
    scrim = Color.Black,
    surfaceBright = Color(0xFF3B382F),
    surfaceDim = Color(0xFF191813),
    surfaceContainerLowest = Color(0xFF14130F),
    surfaceContainerLow = Color(0xFF211F19),
    surfaceContainer = Color(0xFF28261F),
    surfaceContainerHigh = Color(0xFF333027),
    surfaceContainerHighest = Color(0xFF3D3A30),
)

/** Colori d'appoggio non di marca: stato, carta e piano di lavoro. */
@Immutable
data class TrattoExtraColors(
    val success: Color,
    val warning: Color,
    val paper: Color,
    val paperLine: Color,
    val desk: Color,
)

val LightExtra = TrattoExtraColors(
    success = Color(0xFF28634A),
    warning = Color(0xFF8A5B00),
    paper = Color.White,
    paperLine = Color(0xFFE0DDD2),
    desk = Color(0xFFD9D8CE),
)

val DarkExtra = TrattoExtraColors(
    success = Color(0xFF8BC9A5),
    warning = Color(0xFFFFD083),
    paper = Color(0xFFEDE9DF),
    paperLine = Color(0xFFD4CDBE),
    desk = Color(0xFF191813),
)

val LocalTrattoColors = staticCompositionLocalOf { LightExtra }
