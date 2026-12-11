package it.frumorn.tratto.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.ui.theme.TrattoMotion
import it.frumorn.tratto.ui.theme.DimensioniVirgola

@Composable
fun Icona(@DrawableRes res: Int, descrizione: String?, modifier: Modifier = Modifier, tinta: Color = LocalContentColor.current, dimensione: Dp = 24.dp) {
    Icon(painterResource(res), descrizione, modifier.size(dimensione), tint = tinta)
}

/** Rimpicciolisce leggermente l'elemento mentre e' premuto. */
fun Modifier.premibile(interazione: MutableInteractionSource): Modifier = composed {
    val premuto by interazione.collectIsPressedAsState()
    val scala by animateFloatAsState(if (premuto) 0.9f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 650f), label = "pressione")
    graphicsLayer { scaleX = scala; scaleY = scala }
}

/** Bottone rotondo con icona: 48 dp di area tattile, stato attivo e disattivo animati. */
@Composable
fun BottoneIcona(
    @DrawableRes icona: Int,
    descrizione: String,
    modifier: Modifier = Modifier,
    attivo: Boolean = true,
    selezionato: Boolean = false,
    forma: Shape = CircleShape,
    dimensione: Dp = DimensioniVirgola.areaTattileMinima,
    /** Quando e' selezionato si colora col colore pieno dell'accento invece del contenitore. */
    intenso: Boolean = false,
    onClick: () -> Unit,
) {
    val interazione = remember { MutableInteractionSource() }
    val sfondoSelezionato = if (intenso) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val sfondo by animateColorAsState(
        if (selezionato) sfondoSelezionato else Color.Transparent,
        tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), label = "sfondo",
    )
    val colore = when {
        !attivo -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
        selezionato && intenso -> MaterialTheme.colorScheme.onPrimary
        selezionato -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val tinta by animateColorAsState(colore, tween(160), label = "tinta")
    // La selezione "rimbalza": l'icona si gonfia e si assesta.
    val rimbalzo by animateFloatAsState(if (selezionato) 1.2f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 500f), label = "rimbalzo")
    Box(
        modifier
            .size(dimensione)
            .premibile(interazione)
            .clip(forma)
            .semantics { selected = selezionato }
            .background(sfondo)
            .clickable(interazione, ripple(), enabled = attivo, role = Role.Button, onClickLabel = descrizione, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icona(icona, descrizione, Modifier.graphicsLayer { scaleX = rimbalzo; scaleY = rimbalzo }, tinta = tinta)
    }
}
