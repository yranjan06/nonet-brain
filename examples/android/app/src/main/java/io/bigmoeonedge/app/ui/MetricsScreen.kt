package io.bigmoeonedge.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.bigmoeonedge.app.chat.AnswerLanguage
import io.bigmoeonedge.app.chat.LanguageFigures
import io.bigmoeonedge.app.chat.LanguageStats
import java.util.Locale

/**
 * Engine: the live figures of the current (or last) answer (MetricsLive.kt), then every language's
 * figures with every model, measured on this phone: the comparison the research behind the app is about.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricsScreen(modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    val stats by LanguageStats.all.collectAsStateWithLifecycle()
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Engine") },
                navigationIcon = { Box(Modifier.padding(start = 16.dp)) { BrandMark(wordmark = false) } },
                colors = shellTopBarColors(),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            LiveCard()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("BY LANGUAGE · MEASURED ON THIS PHONE", fontFamily = MonoFont, fontSize = 11.sp, letterSpacing = 1.sp, color = tokens.muted)
                val models = stats.keys.map { it.substringBeforeLast('|') }.distinct()
                if (models.isEmpty()) {
                    Text("No answers yet. Ask the same question in Hindi, Hinglish and English to compare them.", fontSize = 14.sp, color = tokens.muted)
                }
                models.forEach { m -> LanguageTable(m, AnswerLanguage.values().map { it to stats["$m|${it.id}"] }) }
                Text(
                    "tok/s is the engine's speed. words/s is what a reader gets: Hindi spends about 2.5 tokens on a word, " +
                        "English about 1.4. cache is the share of the experts a word needed that were already in memory. " +
                        "first word is the time to the first token. Speeds are totals over totals, so long answers count by their length.",
                    fontSize = 12.sp, lineHeight = 17.sp, color = tokens.muted,
                )
                if (models.isNotEmpty()) TextButton(onClick = { LanguageStats.clear() }) { Text("Start the figures again") }
            }
        }
    }
}

private val Cols = listOf("" to 1.3f, "n" to 0.6f, "tok/s" to 1f, "words/s" to 1.2f, "tok/word" to 1.2f, "cache" to 1f, "1st word" to 1.2f)

@Composable
private fun LanguageTable(model: String, rows: List<Pair<AnswerLanguage, LanguageFigures?>>) {
    Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, tokens.text), RoundedCornerShape(2.dp))) {
        Text(model.removeSuffix(".gguf"), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(10.dp))
        HorizontalDivider(color = tokens.text, thickness = 1.dp)
        TableRow(Cols.map { it.first }, header = true)
        rows.forEach { (l, f) ->
            HorizontalDivider(color = tokens.line, thickness = 0.5.dp)
            val us = Locale.US
            TableRow(
                listOf(
                    l.label,
                    f?.answers?.toString() ?: "–",
                    f?.let { String.format(us, "%.2f", it.tokS) } ?: "–",
                    f?.let { String.format(us, "%.2f", it.wordsS) } ?: "–",
                    f?.takeIf { it.words > 0 }?.let { String.format(us, "%.2f", it.tokensPerWord) } ?: "–",
                    f?.takeIf { it.hitPct >= 0 }?.let { String.format(us, "%.0f%%", it.hitPct) } ?: "–",
                    f?.takeIf { it.firstTokenS > 0 }?.let { String.format(us, "%.0f s", it.firstTokenS) } ?: "–",
                ),
            )
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp)) {
        cells.forEachIndexed { i, c ->
            Text(
                c,
                fontFamily = if (i == 0) TextFont else MonoFont,
                fontSize = if (header) 10.sp else 12.sp,
                fontWeight = if (header || i == 0) FontWeight.Medium else FontWeight.Normal,
                color = if (header) tokens.muted else tokens.text,
                maxLines = 1,
                modifier = Modifier.weight(Cols[i].second),
            )
        }
    }
}
