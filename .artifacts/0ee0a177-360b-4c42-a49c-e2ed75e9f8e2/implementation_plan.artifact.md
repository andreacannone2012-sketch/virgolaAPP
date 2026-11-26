# Piano di Implementazione - Sprint 1 + Funzioni Selezionate

## Obiettivo
Eseguire **tutte 5 le ottimizzazioni core** dello Sprint 1 + **2 nuove funzioni** richieste:
- Esporta solo appunti
- Segnalibri avanzati (etichette, colori, note)

---

## 📦 Componenti Coinvolti

| File | Ruolo | Cambiamenti |
|------|-------|-------------|
| `SessioneEditor.kt` | Stato centrale libro | Cache miniature, cache indice, lazy init EditorView, stato segnalibri avanzati |
| `SfogliaLibro.kt` | UI navigazione | Usa cache miniature, nuova tab "Cerca" (preparazione), UI segnalibri avanzati |
| `LibroUi.kt` | UI principale libro | Cleanup risorse su uscita, temi lettura (preparazione) |
| `EditorView.kt` / `FoglioView.kt` | Vista editor | Metodi per release risorse |
| `BackupLocale.kt` / `IndiceJson.kt` | Backup | Serializzazione stato libro (pagina, segnalibri, scarto, zoom) |
| `EsportaLibro.kt` → `EsportaAppunti.kt` | Export | Nuova classe per export solo appunti |
| `Preferenze.kt` | Persistenza | Schema segnalibri avanzati, temi lettura |
| `PdfSfondo.kt` | Rendering PDF | ColorMatrix per temi (preparazione) |

---

## 🎯 Task Dettagliati

### Sprint 1 - Ottimizzazioni Core (5 task)

#### Task 1.1: Cache Miniature LruCache + Pre-generazione
- **File**: `SessioneEditor.kt` (nuovi campi/metodi), `SfogliaLibro.kt` (usa cache)
- **Dettagli**:
  - `private val miniatureCache = LruCache<Pair<Int,Int>, ImageBitmap>(maxSizeBytes)` in `SessioneEditor`
  - Chiave = `pagina to larghezzaRichiesta`
  - `getMiniatura(pagina: Int, larghezza: Int): ImageBitmap?` - cerca in cache, altrimenti genera + mette in cache
  - `pregeneraMiniature(pagine: List<Int>, larghezza: Int)` - coroutine background per prime N pagine
  - Invalidate su `versioneAppunti++` o `documento` change
  - `SfogliaLibro.miniatura()` chiama `s.getMiniatura()` invece di `produceState` proprio

#### Task 1.2: Cache Indice PDF
- **File**: `SessioneEditor.kt` (`capitoli()`), `IndicePdf.kt`
- **Dettagli**:
  - `private var capitoliCache: List<Capitolo>? = null` + `private var capitoliCacheKey: String? = null`
  - Key = `idNota + hashFilePdf()` (ultima modifica + size)
  - `capitoli()` ritorna cache se key uguale, altrimenti ricalcola + aggiorna cache
  - `invalidaCacheIndice()` chiamato su reload documento

#### Task 1.3: Lazy Init + Cleanup EditorView Multiple
- **File**: `SessioneEditor.kt` (`entraInLibro`, `esciDaLibro`, `inizializzaVisteLibro`)
- **Dettagli**:
  - `vistaLibro`, `vistaAppuntiSx`, `vistaAppuntiDx` create **solo** in `entraInLibro()`
  - `esciDaLibro()` chiama `release()` su ogni vista → `FoglioView.release()` chiude `PdfRenderer`, svuota bitmap cache
  - `EditorView.release()` nuovo metodo per cleanup risorse native
  - `impostaSpazioSopra` gestisce vista null-safe

#### Task 1.4: Salvataggio Stato Libro nel Backup
- **File**: `BackupLocale.kt`, `IndiceJson.kt`, `SessioneEditor.kt`
- **Dettagli**:
  - Nuovo `data class StatoLibro(val pagina: Int, val segnalibri: List<SegnalibroAvanzato>, val scartoNumeri: Int, val zoom: Float, val scrollX: Float, val scrollY: Float, val timestamp: Long)`
  - `IndiceJson` esteso con campo `statoLibro: Map<String, StatoLibro>` (chiave = id nota)
  - `BackupLocale.salvaStatoLibro(id, stato)` / `caricaStatoLibro(id)`
  - `SessioneEditor.ricordaPagina()` → salva anche zoom/scroll correnti
  - `entraInLibro()` ripristina stato se presente

#### Task 1.5: Performance Zoom/Swipe - Pointer Pass & HitTest
- **File**: `LibroUi.kt` (`zoomUnicoDoppia`, `girandoColDito`)
- **Dettagli**:
  - Cambia `PointerEventPass.Initial` → `PointerEventPass.Main` per zoom (dopo consumo da EditorView)
  - Aggiungi `HitTest` in `girandoColDito`: escludi area toolbar (top 56dp) e barra libro (bottom 80dp)
  - `awaitFirstDown` con `requireUnconsumed = true` per swipe (non intercetta tap su linguette)
  - Benchmark: aggiungi `androidx.benchmark` test per frame time

---

### Nuove Funzioni (2 task)

#### Task 2.1: Esporta Solo Appunti
- **File**: `pdf/EsportaAppunti.kt` (NUOVO), `ui/editor/SchermataEditor.kt` (menu), `ui/esporta/Esporta.kt`
- **Dettagli**:
  - `object EsportaAppunti` simile a `EsportaLibro` ma:
    - Solo foglio appunti (destra), niente pagina libro a sinistra
    - Opzione `modalita: COMPATTO` (una pagina per foglio) vs `CONTINUO` (append verticale)
    - Stesso `LARGHEZZA_PX = 1400` per qualità
  - Menu "Altro" in `SchermataEditor`: "Esporta solo appunti (PDF)" → dialog scegli modalità
  - Riutilizza `Anteprima.disegna(appunti, pagina, null, LARGHEZZA_PX)`

#### Task 2.2: Segnalibri Avanzati
- **File**: `Preferenze.kt`, `SessioneEditor.kt`, `SfogliaLibro.kt` (`Segnalibri` composable), `BackupLocale.kt`
- **Dettagli**:
  - **Model**: `data class SegnalibroAvanzato(val pagina: Int, val etichetta: String = "", val colore: Int = Color.Blue, val notaVocale: String? = null, val timestamp: Long = System.currentTimeMillis())`
  - **Migrazione**: `Preferenze.segnalibri(id)` ritorna `List<SegnalibroAvanzato>`; se vecchi `Set<Int>` → converte
  - **UI `SfogliaLibro`**:
    - `RigaPagina` mostra etichetta + pallino colore + icona microfono se `notaVocale != null`
    - Long-press → `DialogModificaSegnalibro` (TextField etichetta, ColorPicker, Registra/Ascolta nota vocale)
    - Swipe-to-delete o icona cestino
  - **BarraLibro**: `BottoneIcona` segnalibro → se pagina già segnata apre dialog modifica, altrimenti crea nuovo con defaults
  - **Backup**: `StatoLibro.segnalibri` è `List<SegnalibroAvanzato>` (già serializzato in Task 1.4)

---

## 🔄 Dipendenze tra Task

```
Task 1.1 (Cache Miniature) ──────────┐
Task 1.2 (Cache Indice)               │
Task 1.3 (Lazy EditorView)            ├──→ Task 1.4 (Backup Stato) usa 1.3 per ripristinare zoom/scroll
Task 1.5 (Zoom/Swipe Perf) ───────────┘

Task 2.1 (Export Appunti) ──────────── Indipendente (usa Anteprima esistente)
Task 2.2 (Segnalibri Avanzati) ───────→ Richiede Task 1.4 (backup) per persistenza completa
```

---

## ✅ Verifica (Definition of Done)

### Automated Tests
```bash
# Unit tests esistenti
./gradlew app:testDebugUnitTest --tests "*LibroUiTest*"
./gradlew app:testDebugUnitTest --tests "*BackupLocaleTest*"
./gradlew app:testDebugUnitTest --tests "*EsportaLibro*"  # + nuovo EsportaAppunti

# Nuovi test da aggiungere
# - SessioneEditorTest: cache miniature hit/miss, invalidazione
# - SessioneEditorTest: cache indice PDF hit/miss
# - PreferenzeTest: migrazione segnalibri vecchi → avanzati
# - EsportaAppuntiTest: export COMPATTO vs CONTINUO
```

### Manual Verification
| Funzione | Test Manuale |
|----------|--------------|
| Cache miniature | Apri SfogliaLibro 2 volte → seconda istantanea, log "cache hit" |
| Cache indice | Apri tab Indice 2 volte → seconda istantanea |
| Lazy EditorView | Entra/esci libro 5x → no memory leak (profiler), vistaLibro null fuori libro |
| Backup stato | Chiudi app → riapri → stessa pagina, zoom, segnalibri ripristinati |
| Zoom/Swipe | 60fps su scroll orizzontale, pinch su doppia pagina fluido |
| Export solo appunti | Menu → "Esporta solo appunti" → PDF apribile, solo pagine con appunti |
| Segnalibri avanzati | Long-press segnalibro → modifica etichetta/colore → persiste dopo riavvio |

---

## ⚠️ Rischi & Mitigazioni

| Rischio | Probabilità | Impatto | Mitigazione |
|---------|-------------|---------|-------------|
| `PdfRenderer` non thread-safe in cache miniature | Media | Crash | Sincronizza generazione bitmap su `Dispatchers.IO` single-thread |
| Migrazione segnalibri rompe backup vecchi | Bassa | Data loss | Test migrazione con `Preferenze` vuoto + vecchi dati; fallback a `Set<Int>` |
| `EsportaAppunti` OUT_OF_MEMORY su libri grandi | Media | Crash | Streaming: scrivi pagina per pagina, `doc.flush()` periodico, `Bitmap.recycle()` immediato |
| Conflitto pointer zoom vs EditorView penna | Alta | UX rotta | `PointerEventPass.Main` + `requireUnconsumed=true` per swipe; test su device reale |

---

## 📅 Stima Tempi

| Task | Giorni Lavorativi |
|------|-------------------|
| 1.1 Cache Miniature | 1.5 |
| 1.2 Cache Indice | 0.5 |
| 1.3 Lazy EditorView | 1 |
| 1.4 Backup Stato | 2 |
| 1.5 Zoom/Swipe Perf | 1 |
| **Subtotale Sprint 1** | **6** |
| 2.1 Esporta Solo Appunti | 1 |
| 2.2 Segnalibri Avanzati | 2.5 |
| **Totale** | **9.5 ≈ 2 settimane** |

---

## 🚀 Ordine di Esecuzione Consigliato

1. **Task 1.3** (Lazy EditorView) - base per cleanup risorse
2. **Task 1.1** (Cache Miniature) - alto impatto UX immediato
3. **Task 1.2** (Cache Indice) - veloce, alto impatto
4. **Task 1.4** (Backup Stato) - richiede 1.3, persistenza critica
5. **Task 1.5** (Zoom/Swipe) - rifinitura UX
6. **Task 2.1** (Export Appunti) - indipendente, valore utente
7. **Task 2.2** (Segnalibri Avanzati) - richiede 1.4, UI complessa