package it.frumorn.tratto.ui.lezione

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import kotlin.math.min

internal data class NodoDiagramma(val id: String, val etichetta: String, val forma: FormaNodo)
internal enum class FormaNodo { RETTANGOLO, DECISIONE, TONDO }
internal data class CollegamentoDiagramma(val da: String, val a: String, val etichetta: String? = null)
internal data class ModelloDiagramma(val nodi: List<NodoDiagramma>, val collegamenti: List<CollegamentoDiagramma>, val direzione: String)

internal object ParserDiagrammaMermaid {
    private val token = Regex("""([A-Za-z][A-Za-z0-9_-]*)(?:\[([^\]]+)\]|\{([^}]+)}|\(([^)]+)\))?""")

    fun parse(sorgente: String): ModelloDiagramma {
        val nodi = linkedMapOf<String, NodoDiagramma>()
        val collegamenti = mutableListOf<CollegamentoDiagramma>()
        val direzione = Regex("""(?i)(?:flowchart|graph)\s+(LR|RL|TD|TB|BT)""")
            .find(sorgente)?.groupValues?.get(1)?.uppercase() ?: "TD"

        fun registra(match: MatchResult): String {
            val id = match.groupValues[1]
            val rettangolo = match.groupValues[2]
            val decisione = match.groupValues[3]
            val tondo = match.groupValues[4]
            val labelEsplicita = sequenceOf(rettangolo, decisione, tondo).firstOrNull { it.isNotBlank() }
            val precedente = nodi[id]
            // Un riferimento successivo al solo ID (es. B --> C) non deve cancellare
            // la forma e l'etichetta già dichiarate in B{Decisione}.
            if (labelEsplicita.isNullOrBlank() && precedente != null) return id
            val forma = when {
                decisione.isNotBlank() -> FormaNodo.DECISIONE
                tondo.isNotBlank() -> FormaNodo.TONDO
                else -> FormaNodo.RETTANGOLO
            }
            val label = labelEsplicita ?: id
            nodi[id] = NodoDiagramma(id, label.trim().replace("<br/>", " ").replace("<br>", " "), forma)
            return id
        }

        sorgente.lineSequence().map { it.substringBefore("%%").trim() }
            .filter { it.isNotBlank() && !it.startsWith("flowchart", true) && !it.startsWith("graph ", true) }
            .forEach { line ->
                if (line.contains("-->") || line.contains("---")) {
                    val edgeLabel = Regex("""\|([^|]+)\|""").find(line)?.groupValues?.get(1)?.trim()
                    val withoutLabel = line.replace(Regex("""\|[^|]*\|"""), " ")
                    val parts = Regex("""\s*(?:-->|---)\s*""").split(withoutLabel)
                    if (parts.size >= 2) {
                        val ids = parts.mapNotNull { part ->
                            val match = token.find(part) ?: return@mapNotNull null
                            registra(match)
                        }
                        ids.zipWithNext().forEach { (from, to) ->
                            collegamenti += CollegamentoDiagramma(from, to, edgeLabel)
                        }
                    }
                } else {
                    token.findAll(line).forEach(::registra)
                }
            }
        return ModelloDiagramma(nodi.values.toList(), collegamenti.distinct(), direzione)
    }
}

@Composable
internal fun DiagrammaMermaid(sorgente: String, modifier: Modifier = Modifier) {
    val modello = remember(sorgente) { ParserDiagrammaMermaid.parse(sorgente) }
    val textMeasurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, color = scheme.onPrimaryContainer)
    val nodes = modello.nodi
    if (nodes.isEmpty()) return
    val columns = if (modello.direzione == "LR" || modello.direzione == "RL") min(nodes.size, 4) else 2
    val rows = (nodes.size + columns - 1) / columns
    val nodeWidth = 148f
    val nodeHeight = 66f
    val gapX = 28f
    val gapY = 34f
    val canvasWidth = columns * nodeWidth + (columns - 1) * gapX + 16f
    val canvasHeight = rows * nodeHeight + (rows - 1) * gapY + 16f
    val positions = nodes.mapIndexed { index, node ->
        val visualIndex = if (modello.direzione == "RL" || modello.direzione == "BT") nodes.lastIndex - index else index
        val col = visualIndex % columns
        val row = visualIndex / columns
        node.id to Offset(8f + col * (nodeWidth + gapX), 8f + row * (nodeHeight + gapY))
    }.toMap()
    val byId = nodes.associateBy { it.id }

    Box(modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Canvas(Modifier.width(canvasWidth.dp).height(canvasHeight.dp)) {
            val sx = size.width / canvasWidth
            val sy = size.height / canvasHeight
            val scale = min(sx, sy)
            fun center(id: String): Offset {
                val p = positions[id] ?: Offset.Zero
                return Offset((p.x + nodeWidth / 2f) * scale, (p.y + nodeHeight / 2f) * scale)
            }
            modello.collegamenti.forEach { edge ->
                val from = center(edge.da)
                val to = center(edge.a)
                val horizontal = kotlin.math.abs(to.x - from.x) > kotlin.math.abs(to.y - from.y)
                val forward = if (horizontal) to.x >= from.x else to.y >= from.y
                val sign = if (forward) 1f else -1f
                val start = if (horizontal) Offset(from.x + sign * nodeWidth * scale / 2, from.y)
                    else Offset(from.x, from.y + sign * nodeHeight * scale / 2)
                val end = if (horizontal) Offset(to.x - sign * nodeWidth * scale / 2, to.y)
                    else Offset(to.x, to.y - sign * nodeHeight * scale / 2)
                drawLine(scheme.outline, start, end, strokeWidth = 1.6f)
                val arrow = Path().apply {
                    moveTo(end.x, end.y)
                    if (horizontal) {
                        lineTo(end.x - sign * 8f, end.y - 5f)
                        lineTo(end.x - sign * 8f, end.y + 5f)
                    } else {
                        lineTo(end.x - 5f, end.y - sign * 8f)
                        lineTo(end.x + 5f, end.y - sign * 8f)
                    }
                    close()
                }
                drawPath(arrow, scheme.outline)
                edge.etichetta?.let { label ->
                    val layout = textMeasurer.measure(label, TextStyle(color = scheme.onSurfaceVariant, fontSize = 10.sp))
                    drawText(layout, topLeft = Offset((start.x + end.x) / 2f + 4f, (start.y + end.y) / 2f))
                }
            }
            nodes.forEach { node ->
                val p = positions[node.id] ?: Offset.Zero
                val left = p.x * scale
                val top = p.y * scale
                val width = nodeWidth * scale
                val height = nodeHeight * scale
                when (node.forma) {
                    FormaNodo.DECISIONE -> {
                        val diamond = Path().apply {
                            moveTo(left + width / 2f, top)
                            lineTo(left + width, top + height / 2f)
                            lineTo(left + width / 2f, top + height)
                            lineTo(left, top + height / 2f)
                            close()
                        }
                        drawPath(diamond, scheme.primaryContainer)
                        drawPath(diamond, scheme.outlineVariant, style = Stroke(width = 1.2f))
                    }
                    FormaNodo.TONDO -> {
                        drawOval(scheme.primaryContainer, topLeft = Offset(left, top), size = Size(width, height))
                        drawOval(scheme.outlineVariant, topLeft = Offset(left, top), size = Size(width, height), style = Stroke(width = 1.2f))
                    }
                    FormaNodo.RETTANGOLO -> {
                        drawRoundRect(
                            color = scheme.primaryContainer,
                            topLeft = Offset(left, top),
                            size = Size(width, height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(13f, 13f),
                        )
                        drawRoundRect(
                            color = scheme.outlineVariant,
                            topLeft = Offset(left, top),
                            size = Size(width, height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(13f, 13f),
                            style = Stroke(width = 1.2f),
                        )
                    }
                }
                val label = textMeasurer.measure(
                    node.etichetta,
                    style = style,
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = (width - 16f).toInt().coerceAtLeast(40), maxHeight = (height - 12f).toInt().coerceAtLeast(24)),
                    maxLines = 2,
                )
                drawText(label, topLeft = Offset(left + (width - label.size.width) / 2f, top + (height - label.size.height) / 2f))
            }
        }
    }
}
