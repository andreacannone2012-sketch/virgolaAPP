package it.frumorn.tratto.ui.libri.ui

import androidx.annotation.DrawableRes
import it.frumorn.tratto.R

/**
 * Catalogo delle azioni del nuovo lettore.
 *
 * Ogni azione ha una risorsa dedicata: il test IconeLibroTest impedisce che due funzioni diverse
 * finiscano per usare la stessa icona. Le descrizioni sono anche le etichette/accessibility label.
 */
enum class IconaAzioneLibro(
    @DrawableRes val risorsa: Int,
    val descrizione: String,
) {
    CHIUDI(R.drawable.ic_close, "Chiudi lettore"),
    CHIUDI_APPUNTI(R.drawable.ic_panel_hide, "Nascondi Appunti"),
    RIMUOVI_SEGNALIBRO(R.drawable.ic_bookmark_remove, "Rimuovi segnalibro"),
    CHIUDI_SALTO(R.drawable.ic_dismiss_hint, "Nascondi avviso di navigazione"),
    INDICE(R.drawable.ic_menu_book, "Apri indice del libro"),
    MINIATURE(R.drawable.ic_grid_view, "Mostra miniature delle pagine"),
    SEGNALIBRO(R.drawable.ic_bookmark, "Aggiungi segnalibro"),
    PAGINA_SINGOLA(R.drawable.ic_pages, "Visualizza una pagina"),
    DOPPIA_PAGINA(R.drawable.ic_view_agenda, "Visualizza due pagine"),
    PRECEDENTE(R.drawable.ic_chevron_left, "Pagina precedente"),
    SUCCESSIVA(R.drawable.ic_chevron_right, "Pagina successiva"),
    APPUNTI(R.drawable.ic_edit_note, "Apri pannello Appunti"),
    CREA_APPUNTI(R.drawable.ic_note_add, "Crea Appunti"),
    MANO(R.drawable.ic_pan_tool, "Sposta la pagina"),
    PENNA(R.drawable.ic_ink_pen, "Penna"),
    EVIDENZIATORE(R.drawable.ic_ink_highlighter, "Evidenziatore"),
    GOMMA(R.drawable.ic_ink_eraser, "Gomma"),
    TESTO(R.drawable.ic_text_fields, "Inserisci testo"),
    SELEZIONE(R.drawable.ic_lasso_select, "Seleziona annotazioni"),
    IMMAGINE(R.drawable.ic_add_photo_alternate, "Inserisci immagine"),
    FORMA(R.drawable.ic_crop_square, "Inserisci forma"),
    ANNULLA(R.drawable.ic_undo, "Annulla"),
    RIPETI(R.drawable.ic_redo, "Ripeti"),
    ZOOM_IN(R.drawable.ic_zoom_in, "Aumenta zoom"),
    ZOOM_OUT(R.drawable.ic_zoom_out, "Riduci zoom"),
    COLLEGAMENTO(R.drawable.ic_link, "Apri collegamento"),
    SCANSIONE_QR(R.drawable.ic_qr_code_scanner, "Riconosci codice QR"),
    SCHERMO_INTERO(R.drawable.ic_fullscreen, "Schermo intero"),
    ESPORTA(R.drawable.ic_ios_share, "Esporta libro"),
    CERCA(R.drawable.ic_search, "Cerca nel libro"),
}
