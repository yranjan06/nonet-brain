package io.bigmoeonedge.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.bigmoeonedge.app.chat.AnswerLanguage
import io.bigmoeonedge.app.chat.Chat
import io.bigmoeonedge.app.chat.LanguageFigures
import io.bigmoeonedge.app.chat.LanguageStats
import io.bigmoeonedge.app.data.liveTokensPerSecond
import io.bigmoeonedge.app.engine.BigCores
import io.bigmoeonedge.app.engine.Engine
import java.util.Locale

/** The dial's scale: tokens a second, 0 to this. The 8B model on a 6 GB phone stays well inside it. */
private const val DIAL_MAX_TOK_S = 4.0

/** Above this the dial's scale is the small model's: tens of tokens a second. */
private const val DIAL_MAX_FAST_TOK_S = 40.0

/**
 * Engine, in the "Braun paper" look: the speed on a tick dial, the newest tokens' flash reads as bars,
 * where each token's time went (MetricsLive.kt), then every language's figures with every model,
 * measured on this phone: the comparison the research behind the app is about.
 */
@Composable
fun MetricsScreen(modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    val stats by LanguageStats.all.collectAsStateWithLifecycle()
    val engine by Engine.state.collectAsStateWithLifecycle()
    val chat by Chat.state.collectAsStateWithLifecycle()
    val t = engine.live
    val live = chat.running
    val us = Locale.US
    val model = engine.info?.model
    Column(modifier.fillMaxSize().background(tokens.bg).statusBarsPadding().verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            Text("Engine", style = numeral(40), color = tokens.text)
            Text(model?.name?.removeSuffix(".gguf") ?: "no model", style = PanelLabel, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
            if (model != null) {
                // The cores the engine was started on (BigCores), read from this phone, not assumed.
                val cores = BigCores.list().let { c -> if (c.isEmpty()) "" else " · ON CORES ${c.first()}–${c.last()}" }
                Text((if (model.streaming) "EXPERTS FROM FLASH" else "ALL IN MEMORY") + cores, style = PanelLabel, maxLines = 1)
            }
        }
        HorizontalDivider(color = tokens.lineStrong, thickness = 1.dp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))

        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val tokS = if (live) t.liveTokensPerSecond() else t.avgTokensPerSecond
            val max = if (tokS > DIAL_MAX_TOK_S) DIAL_MAX_FAST_TOK_S else DIAL_MAX_TOK_S
            PanelCard(Modifier.weight(1f).height(200.dp)) {
                Text(String.format(us, "SPEED · 0–%.0f", max), style = PanelLabel)
                TickDial(
                    value = tokS.coerceAtLeast(0.0), max = max,
                    description = if (tokS > 0) String.format(us, "%.2f tokens a second, on a scale to %.0f", tokS, max) else "No speed yet",
                    modifier = Modifier.size(136.dp).align(Alignment.CenterHorizontally),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (tokS > 0) String.format(us, "%.2f", tokS) else "–", style = numeral(32), color = tokens.text)
                        Text("tok/s", fontFamily = MonoFont, fontSize = 10.sp, color = tokens.muted)
                    }
                }
            }
            PanelCard(Modifier.weight(1f).height(200.dp)) {
                Text("FLASH · ${t.recentReadMib.size} TOKENS", style = PanelLabel, maxLines = 1)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val mb = t.recentReadMib.takeIf { it.isNotEmpty() }?.average()
                    Text(mb?.let { String.format(us, "%.0f", it) } ?: "–", style = numeral(32), color = tokens.text)
                    Text("MB/tok", fontFamily = MonoFont, fontSize = 10.sp, color = tokens.muted, modifier = Modifier.padding(bottom = 3.dp))
                }
                FlashBars(t.recentReadMib, live, Modifier.weight(1f))
                Text(
                    if (t.cacheHitPct >= 0) String.format(us, "cache %.0f%% so far", t.cacheHitPct) else "no expert cache",
                    fontFamily = MonoFont, fontSize = 10.sp, color = tokens.muted,
                )
            }
        }

        LiveCard()

        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("BY LANGUAGE · MEASURED ON THIS PHONE", style = PanelLabel)
            // Every model on the phone gets its table, measured or not, so Fast and Smart always sit side by
            // side (figures are lost with an uninstall; an empty table says "not measured yet", not "gone").
            val measured = stats.keys.map { it.substringBeforeLast('|') }.distinct()
            val onPhone = engine.models?.local.orEmpty().filter { it.role == "model" || it.role.isEmpty() }.map { it.name }
            val models = (measured + onPhone).map { it.removeSuffix(".gguf") }.distinct()
            if (measured.isEmpty()) {
                Text("No answers yet. Ask the same question in Hindi, Hinglish and English, with Fast and with Smart, to compare them.", fontSize = 14.sp, color = tokens.muted)
            }
            models.forEach { m ->
                val key = measured.firstOrNull { it.removeSuffix(".gguf") == m } ?: m
                LanguageTable(m, AnswerLanguage.values().map { it to stats["$key|${it.id}"] })
            }
            Text(
                "tok/s is the engine's speed. words/s is what a reader gets: Hindi spends about 2.5 tokens on a word, " +
                    "English about 1.4. cache is the share of the experts a word needed that were already in memory. " +
                    "first word is the time to the first token. Speeds are totals over totals, so long answers count by their length.",
                fontSize = 12.sp, lineHeight = 17.sp, color = tokens.muted,
            )
            if (measured.isNotEmpty()) TextButton(onClick = { LanguageStats.clear() }) { Text("Start the figures again", color = tokens.text) }
        }
    }
}

private val Cols = listOf("" to 1.3f, "n" to 0.6f, "tok/s" to 1f, "words/s" to 1.2f, "tok/word" to 1.2f, "cache" to 1f, "1st word" to 1.2f)

@Composable
private fun LanguageTable(model: String, rows: List<Pair<AnswerLanguage, LanguageFigures?>>) {
    Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, tokens.lineStrong), SheetCorner)) {
        Text(model.removeSuffix(".gguf"), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        HorizontalDivider(color = tokens.lineStrong, thickness = 1.dp)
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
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
