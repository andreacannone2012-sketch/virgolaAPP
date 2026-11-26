# Analisi Area LIBRO - Tratto

## Stato Attuale (da LIBRO.md)

### Funzioni Implementate (Fasi 1-6)
| Fase | Funzione | Stato |
|------|----------|-------|
| 1 | Modalità libro base (doppia pagina orizzontale, singola verticale) | ✅ |
| 2 | Appunti sopra la pagina (linguetta "Appunti p. N" / "Libro p. N") | ✅ |
| 3 | Esporta con appunti a lato (PDF) | ✅ |
| 4 | Schermo intero (barre nascoste, swipe per richiamarle) | ✅ |
| 5 | Libri sempre libri (apertura diretta in modalità libro, etichetta "Libro") | ✅ |
| 6 | Navigazione: elenco pagine, indice PDF, segnalibri, segni, "Vai a pagina" | ✅ |

### Architettura Chiave
- **`LibroUi`** (475 righe): Composable principale, gestisce layout doppia/singola pagina, zoom unito, swipe per girare pagina
- **`SfogliaLibro`** (212 righe): Dialog con 4 tab (Pagine, Indice, Segnalibri, Segni)
- **`SessioneEditor`** (1233 righe): Stato centrale - pagine, appunti, segnalibri, scarto numeri, indice PDF
- **`EsportaLibro`**: Genera PDF affiancati (libro + appunti) solo per pagine con appunti

---

## 🔧 OTTIMIZZAZIONI Possibili

### 1. Cache Miniature (Alta Priorità)
**Problema**: `miniatura()` in `SfogliaLibro.kt` usa `produceState` + `withContext(Dispatchers.Default)` per ogni pagina. Nessuna cache persistente → rigenera ad ogni apertura dialog.

**Soluzione**:
- Cache `LruCache<Int, ImageBitmap>` in `SessioneEditor` (chiave = pagina × larghezza)
- Pre-generazione in background delle prime N pagine
- Invalidate su modifica tratti/oggetti (`versioneAppunti`)

**File**: `SessioneEditor.kt`, `SfogliaLibro.kt`

---

### 2. Indice PDF - Parsing Asincrono Migliorato
**Problema**: `capitoli()` usa `IndicePdf.leggi()` con PDFBox su IO thread. Nessun caching → rilegge ad ogni apertura tab "Indice".

**Soluzione**:
- Cache `List<Capitolo>?` in `SessioneEditor` (chiave = id nota + hash PDF)
- Parsing incrementale: prima mostra pagine, poi capitoli
- Fallback: se PDF non ha outline, genera indice da testo (es. "Capitolo 1", "1.2")

**File**: `SessioneEditor.kt` (`capitoli()`), `IndicePdf.kt`

---

### 3. Performance Zoom Unito / Swipe
**Problema**: `zoomUnicoDoppia` e `girandoColDito` consumano eventi pointer a livello alto. Possibili conflitti con `EditorView` touch handling.

**Soluzione**:
- Verificare `PointerEventPass` corretto (Main vs Initial)
- Aggiungere `HitTest` per escludere area toolbar
- Profilare con `androidx.benchmark` per frame drops

**File**: `LibroUi.kt`

---

### 4. Salvataggio Stato Navigazione
**Problema**: `saltoPrecedenteLibro`, `segnalibri`, `scartoNumeri`, `paginaLibro` salvati in `Preferenze` (per libro) ma **NON nel backup** (vedi LIBRO.md "Limiti attuali").

**Soluzione**:
- Estendere `BackupLocale` / `IndiceJson` per includere `StatoLibro`
- Sync automatico su `ricordaPagina()` e `alteraSegnalibro()`

**File**: `BackupLocale.kt`, `IndiceJson.kt`, `SessioneEditor.kt`

---

### 5. Memory Management - EditorView Multiple
**Problema**: 4 `EditorView` attive simultaneamente (vista principale, vistaLibro, vistaAppuntiSx, vistaAppuntiDx). Ognuna ha `FoglioView`, `PdfSfondo`, bitmap cache.

**Soluzione**:
- Lazy initialization: crea `vistaLibro`/`vistaAppunti*` solo quando `libro == true`
- Release risorse (PDF renderer, bitmap) su `esciDaLibro()`
- `onTrimMemory` per svuotare cache miniature non visibili

**File**: `SessioneEditor.kt` (`entraInLibro`/`esciDaLibro`), `EditorView.kt`

---

## ✨ NUOVE FUNZIONI Possibili

### A. Ricerca Testo nel PDF (Alta Priorità Utente)
**Descrizione**: Cerca parole nel PDF (testo estratto) e mostra risultati in `SfogliaLibro` → nuova tab "Cerca".

**Implementazione**:
- `PdfTextExtractor` (PDFBox / pdfium) → estrazione per pagina in background
- Indice invertito in memoria (Map<String, Set<Int>>) o SQLite FTS5 per libri grandi
- UI: tab "Cerca" in `SfogliaLibro` con `TextField` + lista risultati (pagina + contesto)

**File nuovi**: `PdfTesto.kt`, `SessioneEditor.cercaTesto()`

---

### B. Temi di Lettura (Modalità Notte / Settic / Carta)
**Descrizione**: Sovrapposizione colore su `PdfSfondo` per ridurre affaticamento occhi.

**Implementazione**:
- `enum class TemaLettura { NORMALE, NOTTE, SETTIC, CARTA }`
- `PdfSfondo.coloreFiltro` (ColorMatrix / shader) applicato in `disegna()`
- Persistenza in `Preferenze` per libro
- Toggle rapido in `BarraLibro` (icona luna/sole)

**File**: `PdfSfondo.kt`, `SessioneEditor.kt`, `LibroUi.kt` (`BarraLibro`)

---

### C. Segnalibri Avanzati + Note
**Descrizione**: Ogni segnalibro può avere etichetta/colore/note vocali.

**Implementazione**:
- `data class SegnalibroLibro(val pagina: Int, val etichetta: String?, val colore: Int, val notaVocale: Uri?)`
- Migrazione da `Set<Int>` a `List<SegnalibroLibro>` in `Preferenze`
- UI: long-press su segnalibro in `SfogliaLibro` → dialog modifica
- Export/Import JSON per backup

**File**: `Preferenze.kt`, `SessioneEditor.kt`, `SfogliaLibro.kt` (`Segnalibri` composable)

---

### D. Annotazioni Condivise / Esporta Solo Appunti
**Descrizione**: Esporta solo gli appunti come PDF/immagini separati (senza pagina libro a lato).

**Implementazione**:
- Nuova voce menu "Esporta solo appunti"
- `EsportaAppunti` simile a `EsportaLibro` ma solo foglio destro
- Opzione: una pagina per foglio o continui (append)

**File**: `EsportaLibro.kt` → `EsportaAppunti.kt`, menu in `SchermataEditor.kt`

---

### E. Sincronia Posizione Lettura Multi-Device
**Descrizione**: Leggi su telefono → riprendi su tablet alla stessa pagina.

**Implementazione**:
- Già c'è infrastruttura backup (Drive/Google Docs)
- Aggiungere `statoLettura` (pagina, zoom, scrollX, scrollY, timestamp) al backup
- Conflict resolution: "più recente vince" per pagina, merge per segnalibri

**File**: `BackupLocale.kt`, `DriveBackup.kt`, `SessioneEditor.kt`

---

### F. Accessibilità - TalkBack / Scorciatoie Tastiera
**Descrizione**: Supporto screen reader e navigazione tastiera (tablet/ChromeOS).

**Implementazione**:
- `semantics` su `PannelloLibro`, `Linguetta`, `BarraLibro`
- `onKeyEvent` per frecce ←/→ (gira pagina), Spazio (appunti), Ctrl+F (cerca)
- Annuncio pagina corrente su cambio

**File**: `LibroUi.kt`, `SfogliaLibro.kt`

---

### G. Statistiche Lettura
**Descrizione**: Tempo per pagina, pagine/ora, streak giorni consecutivi.

**Implementazione**:
- `ReadingStats` in `Preferenze` per libro
- `LaunchedEffect` in `LibroUi` traccia `paginaLibro` + timestamp
- Dashboard in `SfogliaLibro` (nuova tab "Statistiche") o `Impostazioni`

**File**: `Preferenze.kt`, `SessioneEditor.kt`, `SfogliaLibro.kt`

---

## 📊 Matrice Priorità vs Sforzo

| Funzione | Impatto Utente | Sforzo (giorni) | Priorità |
|----------|----------------|-----------------|----------|
| Cache Miniature | Alto | 1-2 | 🔥 P0 |
| Salvataggio Stato nel Backup | Alto | 2-3 | 🔥 P0 |
| Ricerca Testo PDF | Alto | 3-5 | 🔥 P1 |
| Temi Lettura | Medio | 1-2 | 🔥 P1 |
| Memory Management EditorView | Alto (stabilità) | 1-2 | 🔥 P0 |
| Segnalibri Avanzati | Medio | 2-3 | P2 |
| Esporta Solo Appunti | Basso | 1 | P2 |
| Sync Multi-Device | Alto | 3-5 | P2 |
| Accessibilità | Medio | 2-3 | P1 |
| Statistiche Lettura | Basso | 2 | P3 |

---

## 🎯 Raccomandazione

**Sprint 1 (Ottimizzazioni Core - 1 settimana)**:
1. Cache miniature + pre-generazione
2. Cache indice PDF
3. Memory management (lazy init + cleanup)
4. Salvataggio stato navigazione nel backup

**Sprint 2 (Features Alta Valore - 1-2 settimane)**:
5. Ricerca testo nel PDF
6. Temi di lettura (Notte/Settic)
7. Accessibilità base (TalkBack + tastiera)

**Sprint 3 (Nice-to-Have)**:
8. Segnalibri avanzati
9. Statistiche lettura
10. Sync multi-device (sfruttando backup esistente)

---

## ❓ Domande per Decisione

1. **PDF Text Extraction**: Usare `pdfium` (Android nativo, API 29+) o `PDFBox` (già in uso per `IndicePdf`)? pdfium è più veloce ma richiede NDK.

2. **Backup Stato Libro**: Estendere formato `IndiceJson` esistente o creare nuovo `StatoLibro.json` per nota?

3. **Temi Lettura**: Applicare filtro solo a `PdfSfondo` (pagina libro) o anche ad appunti? Gli appunti sono "carta bianca" - filtro potrebbe rendere illegibile l'inchiostro.

4. **Cache Miniature**: Dimensione max cache? (es. 50 MB = ~200 miniature a 1400px)

5. **Priorità "Esporta Solo Appunti"**: È richiesto dagli utenti o è ipotetico?