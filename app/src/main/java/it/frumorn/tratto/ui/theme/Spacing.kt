package it.frumorn.tratto.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Scala di spaziatura condivisa dell'interfaccia Virgola.
 *
 * I valori sono volutamente pochi e basati su multipli di 4 dp: le schermate
 * devono riutilizzarli invece di introdurre margini arbitrari.
 */
object SpaziaturaVirgola {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Spazio tra colonne della griglia della Libreria. */
    val grigliaOrizzontale = 20.dp

    /** Spazio tra righe e gruppi di schede della Libreria. */
    val grigliaVerticale = 24.dp

    /** Margine inferiore extra per il pulsante di creazione e la barra di sistema. */
    val fondoLibreria = 120.dp
}

/**
 * Misure strutturali condivise. Non sono dimensioni dei contenuti PDF:
 * riguardano esclusivamente i contenitori Compose dell'interfaccia.
 */
object DimensioniVirgola {
    val areaTattileMinima = 48.dp
    val intestazioneLibreria = 96.dp
    val larghezzaImpostazioni = 820.dp
    val larghezzaContenutoLezione = 760.dp
}
