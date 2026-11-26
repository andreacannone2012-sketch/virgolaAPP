package it.frumorn.tratto.ui.impostazioni

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.notarapida.NotaRapidaActivity
import it.frumorn.tratto.ui.Icona

/** Nota rapida: cos'e' e come aprirla. Nessun servizio di Accessibilita': solo i riquadri delle impostazioni rapide. */
@Composable
fun SezioneNotaRapida() {
    val context = LocalContext.current
    Text(
        "Un foglietto per scrivere al volo sopra qualsiasi app. Quello che scrivi finisce tra le note; se lo chiudi senza scrivere non resta niente.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        "Aggiungi il riquadro «Nota rapida» alle impostazioni rapide (tendina in alto, matita per modificare). " +
            "Il doppio clic del tasto della penna funziona solo dentro Virgola: nelle altre app Android lo tiene per sé.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    OutlinedButton(onClick = { NotaRapidaActivity.apri(context) }, modifier = Modifier.padding(vertical = 8.dp)) {
        Icona(R.drawable.ic_edit_note, null, dimensione = 18.dp); Spacer(Modifier.width(8.dp)); Text("Prova la nota rapida")
    }
}
