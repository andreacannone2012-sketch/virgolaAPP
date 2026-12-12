package it.frumorn.tratto.ui.lezione

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color

/** Render leggero del Markdown didattico più comune, senza WebView o HTML eseguibile. */
@Composable
internal fun MarkdownLumen(contenuto: String) {
    val testo = remember(contenuto) {
        buildAnnotatedString {
            var bloccoCodice = false
            val righe = contenuto.lines()
            righe.forEachIndexed { index, originale ->
                val riga = originale.trimEnd()
                val trim = riga.trim()
                when {
                    trim.startsWith("```") -> bloccoCodice = !bloccoCodice
                    bloccoCodice -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x14000000))) {
                        append(riga)
                    }
                    trim.startsWith("### ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp)) { append(trim.removePrefix("### ")) }
                    trim.startsWith("## ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp)) { append(trim.removePrefix("## ")) }
                    trim.startsWith("# ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp)) { append(trim.removePrefix("# ")) }
                    trim.startsWith("- ") || trim.startsWith("* ") -> {
                        append("• ")
                        appendInlineMarkdown(trim.drop(2))
                    }
                    Regex("""^\d+\.\s+""").containsMatchIn(trim) -> {
                        val match = Regex("""^(\d+\.\s+)(.*)$""").find(trim)
                        if (match != null) {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(match.groupValues[1]) }
                            appendInlineMarkdown(match.groupValues[2])
                        } else append(trim)
                    }
                    trim.startsWith("> ") -> withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) {
                        append(trim.removePrefix("> "))
                    }
                    else -> appendInlineMarkdown(riga)
                }
                if (index != righe.lastIndex) append("\n")
            }
        }
    }
    Text(testo, style = MaterialTheme.typography.bodyLarge)
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInlineMarkdown(testo: String) {
    val regex = Regex("""\*\*(.+?)\*\*|__(.+?)__|~~(.+?)~~""")
    var cursor = 0
    regex.findAll(testo).forEach { match ->
        if (match.range.first > cursor) append(testo.substring(cursor, match.range.first))
        val contenuto = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
        when {
            match.value.startsWith("~~") -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(contenuto) }
            else -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(contenuto) }
        }
        cursor = match.range.last + 1
    }
    if (cursor < testo.length) append(testo.substring(cursor))
}
