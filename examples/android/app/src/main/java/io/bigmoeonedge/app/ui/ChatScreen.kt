package io.bigmoeonedge.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.bigmoeonedge.app.chat.AnswerFigures
import io.bigmoeonedge.app.chat.AnswerLanguage
import io.bigmoeonedge.app.chat.Chat
import io.bigmoeonedge.app.chat.ChatItem
import io.bigmoeonedge.app.chat.LanguageFigures
import io.bigmoeonedge.app.chat.LanguageStats
import io.bigmoeonedge.app.engine.Engine
import io.bigmoeonedge.app.engine.LocalModel
import kotlinx.coroutines.launch
import java.util.Locale

/** Where the chat sends the person: the other screens. */
data class ChatNav(
    val openModels: () -> Unit,
    val openSetting: (String) -> Unit,
    val openPlan: () -> Unit = {},
    val openMetrics: () -> Unit = {},
)

/** NoNet Brain's corners: square, as on e-paper. */
private val Square = RoundedCornerShape(2.dp)

/** Fast is the small dense model, Smart the 8B mixture of experts: recognised by their file names. */
private fun isFast(m: LocalModel) = m.name.startsWith("LFM2-350M", ignoreCase = true)
private fun isSmart(m: LocalModel) = m.name.contains("LFM2.5-8B", ignoreCase = true)

/**
 * The chat, as NoNet Brain's design draws it: the Fast/Smart switch, a strip with the engine's live
 * speed and cache figures (tap for the Engine screen), the answer language with each language's own
 * measured figures, the conversation, and the composer. One conversation at a time; + starts a new one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(modifier: Modifier = Modifier, nav: ChatNav) {
    val chat by Chat.state.collectAsStateWithLifecycle()
    val engine by Engine.state.collectAsStateWithLifecycle()
    val stats by LanguageStats.all.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var lang by remember { mutableStateOf(LanguageStats.language()) }
    var text by rememberSaveable { mutableStateOf("") }
    // Answers already counted, and the language each was asked in, are kept by LanguageStats: the ones on
    // screen the first time the chat shows are history, not new figures.
    remember { LanguageStats.markHistory(chat.figures.keys) }
    val modelName = engine.info?.model?.name.orEmpty()
    LaunchedEffect(chat.figures.keys) {
        for ((id, f) in chat.figures) {
            if (!LanguageStats.firstTime(id)) continue
            val answer = chat.items.firstOrNull { it.id == id }?.text.orEmpty()
            AnswerFigures.of(f.summary, answer)?.let { LanguageStats.add(modelName, LanguageStats.askedIn, it) }
        }
    }

    val local = engine.models?.local.orEmpty().filter { it.role == "model" || it.role.isEmpty() }
    val fast = local.firstOrNull(::isFast)
    val smart = local.firstOrNull(::isSmart)
    val loadedPath = engine.info?.model?.path

    fun send() {
        val prompt = text.trim()
        if (prompt.isEmpty() || chat.running) return
        val l = lang
        LanguageStats.askedIn = l
        // The language is asked for in the conversation's own system prompt, set before the message goes.
        val go = { Chat.send(prompt, think = false) { ok -> if (ok) text = "" } }
        if (chat.system != l.system) Chat.setSystem(l.system) { ok -> if (ok) go() } else go()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { BrandMark() },
                actions = {
                    ModeSwitch(
                        fastOn = fast != null && loadedPath == fast.path,
                        smartOn = smart != null && loadedPath == smart.path,
                        enabled = !engine.loading && !chat.running,
                        onFast = { if (fast == null) nav.openModels() else scope.launch { Engine.load(fast.path) } },
                        onSmart = { if (smart == null) nav.openModels() else scope.launch { Engine.load(smart.path) } },
                    )
                    IconButton(onClick = { Chat.newConversation() }) { Icon(Icons.Filled.Add, contentDescription = "New chat") }
                },
                colors = shellTopBarColors(),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            EngineStrip(modelName, engine.live.avgTokensPerSecond, engine.live.cacheHitPct, engine.loading, nav.openMetrics)
            LanguageRow(lang, modelName, stats) { l -> lang = l; LanguageStats.setLanguage(l) }
            if (engine.info?.model == null && !engine.loading) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No model is loaded.", fontWeight = FontWeight.Medium)
                    TextButton(onClick = nav.openModels) { Text("Models") }
                }
            }
            Messages(chat.items, chat.figures.mapValues { it.value.summary }, Modifier.weight(1f))
            chat.error?.let { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(e, color = tokens.err, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { Chat.clearError() }) { Text("OK") }
                }
            }
            Composer(
                text = text,
                placeholder = lang.placeholder,
                running = chat.running,
                canSend = engine.info?.model != null && !engine.loading,
                onText = { text = it },
                onSend = ::send,
                onStop = { Chat.stop() },
            )
        }
    }
}

@Composable
private fun ModeSwitch(fastOn: Boolean, smartOn: Boolean, enabled: Boolean, onFast: () -> Unit, onSmart: () -> Unit) {
    Row(Modifier.border(BorderStroke(1.5.dp, tokens.onShell), Square)) {
        SegButton("Fast", fastOn, enabled, onFast)
        SegButton("Smart", smartOn, enabled, onSmart)
    }
}

@Composable
private fun SegButton(label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    // Selected is inverted, as on an e-reader; the change is a short ink fade, not a jump.
    val bg by animateColorAsState(if (on) tokens.onShell else Color.Transparent, tween(220), label = "seg-bg")
    val fg by animateColorAsState(if (on) tokens.shell else tokens.onShell, tween(220), label = "seg-fg")
    Box(
        Modifier
            .background(bg)
            .clickable(enabled = enabled && !on, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontWeight = FontWeight.Medium, fontSize = 15.sp)
    }
}

/** The engine's line: the loaded model and the live speed and cache figures; a tap opens the Engine screen. */
@Composable
private fun EngineStrip(model: String, tokS: Double, hitPct: Double, loading: Boolean, onOpen: () -> Unit) {
    // The live speed eases between readings instead of flickering token by token.
    val shownTokS by animateFloatAsState(tokS.toFloat().coerceAtLeast(0f), tween(400), label = "tok-s")
    val figures = buildList {
        if (loading) add("loading…")
        if (tokS > 0) add(String.format(Locale.US, "%.1f tok/s", shownTokS))
        if (hitPct >= 0) add(String.format(Locale.US, "cache %.0f%%", hitPct))
    }.joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).border(BorderStroke(1.dp, tokens.lineStrong), RoundedCornerShape(0.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(model.removeSuffix(".gguf").ifEmpty { "no model" }, fontFamily = MonoFont, fontSize = 11.sp, maxLines = 1, modifier = Modifier.weight(1f))
        Text("$figures →", fontFamily = MonoFont, fontSize = 11.sp, maxLines = 1)
    }
}

/**
 * The answer language, each button with that language's own figures for this model, measured on this
 * phone: words a second (what a reader gets; Hindi spends more tokens on a word) and the share of the
 * experts a word needed that were already in memory.
 */
@Composable
private fun LanguageRow(lang: AnswerLanguage, model: String, stats: Map<String, LanguageFigures>, onPick: (AnswerLanguage) -> Unit) {
    // The figures come in as a parameter, not read from LanguageStats here: read here, a new answer's
    // figures never redrew the row, since none of its parameters had changed.
    val noneYet = stats.isEmpty()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        AnswerLanguage.values().forEach { l ->
            val on = l == lang
            val f = stats["$model|${l.id}"]
            val figures = f?.let {
                String.format(Locale.US, "%.1f w/s · %s", it.wordsS, if (it.hitPct >= 0) String.format(Locale.US, "%.0f%%", it.hitPct) else "–")
            } ?: if (noneYet) "not measured" else "–"
            val bg by animateColorAsState(if (on) tokens.text else Color.Transparent, tween(220), label = "lang-bg")
            val fg by animateColorAsState(if (on) tokens.bg else tokens.text, tween(220), label = "lang-fg")
            val sub by animateColorAsState(if (on) tokens.bg else tokens.muted, tween(220), label = "lang-sub")
            Column(
                Modifier.weight(1f)
                    .border(BorderStroke(1.5.dp, tokens.text), Square)
                    .background(bg)
                    .clickable { onPick(l) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(l.label, color = fg, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                Text(figures, color = sub, fontFamily = MonoFont, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

/** The conversation: the person's messages on the right in a box, the answers as text with their figures. */
@Composable
private fun Messages(items: List<ChatItem>, figures: Map<String, org.json.JSONObject>, modifier: Modifier) {
    val list = rememberLazyListState()
    // Follow the answer as it grows, to the very end of the list (the spacer after the last item), but
    // only while the person is at the bottom: one who scrolled up to read is left where they are, and
    // is followed again once they come back down.
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) follow = false else if (!list.canScrollForward) follow = true }
    LaunchedEffect(items.size, items.lastOrNull()?.text?.length, items.lastOrNull()?.reasoning?.length) {
        if (items.isNotEmpty() && follow) list.scrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
    }
    // A new message from the person always brings the end into view.
    LaunchedEffect(items.count { it.kind == ChatItem.KIND_USER }) { follow = true }
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 16.dp), state = list, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Spacer(Modifier.height(8.dp)) }
        items(items, key = { it.id }) { item ->
            // A new message fades and slides in; reordering never happens, so only appearance animates.
            Box(Modifier.animateItem(fadeInSpec = tween(260), placementSpec = null, fadeOutSpec = null)) {
            when (item.kind) {
                ChatItem.KIND_USER -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        item.text, fontSize = 16.sp,
                        modifier = Modifier.widthIn(max = 300.dp).border(BorderStroke(1.5.dp, tokens.text), Square).padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
                ChatItem.KIND_ASSISTANT -> Answer(item, figures[item.id])
                else -> Text(item.text, fontSize = 12.sp, color = if (item.level == "error") tokens.err else tokens.muted)
            }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun Answer(item: ChatItem, summary: org.json.JSONObject?) {
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // What the model reasoned is never hidden: live while it is all there is, folded once done.
        if (item.reasoning.isNotBlank()) Thinking(item.reasoning, live = item.streaming && item.text.isEmpty())
        when {
            item.text.isEmpty() && item.streaming -> if (item.reasoning.isBlank()) Text("…", color = tokens.muted)
            // Plain text while it streams: laying the whole answer out as markdown again for every new
            // token took a full core on the phone and slowed the engine beside it. Markdown once, at the end.
            item.streaming -> Text(item.text, fontSize = 17.sp, lineHeight = 27.2.sp) // ChatMarkdown's 1.6
            else -> ChatMarkdown(item.text, fontSize = 17.sp)
        }
        // While it writes, a blinking ink block where the next word lands.
        if (item.streaming) {
            val blink = rememberInfiniteTransition(label = "cursor")
            val alpha by blink.animateFloat(1f, 0f, infiniteRepeatable(tween(530), RepeatMode.Reverse), label = "cursor-alpha")
            Box(Modifier.size(width = 9.dp, height = 18.dp).alpha(alpha).background(tokens.text))
        }
        val a = summary?.let { AnswerFigures.of(it, item.text) }
        if (!item.streaming && a != null) {
            val parts = buildList {
                add(String.format(Locale.US, "%.1f tok/s", a.tokS))
                if (a.words > 0) add(String.format(Locale.US, "%.1f words/s", a.wordsS))
                if (a.hitPct >= 0) add(String.format(Locale.US, "cache %.0f%%", a.hitPct))
                if (a.firstTokenS > 0) add(String.format(Locale.US, "first word %.0f s", a.firstTokenS))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(parts.joinToString(" · "), fontFamily = MonoFont, fontSize = 11.sp, color = tokens.muted, modifier = Modifier.weight(1f))
                TextButton(onClick = { clipboard.setText(AnnotatedString(item.text)) }) { Text("Copy", fontSize = 12.sp) }
            }
        }
    }
}

/**
 * The model's reasoning, in the muted ink of a margin note. While it is all the model has written, its
 * newest lines show as they come; once the answer starts, it folds to one line that opens on a tap.
 */
@Composable
private fun Thinking(reasoning: String, live: Boolean) {
    var open by remember { mutableStateOf(false) }
    val words = reasoning.trim().split(Regex("\\s+")).size
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, tokens.lineStrong), Square)
            .clickable(enabled = !live) { open = !open }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val head = if (live) "THINKING · $words words" else "THOUGHT · $words words · ${if (open) "hide" else "show"}"
        Text(head, fontFamily = MonoFont, fontSize = 10.sp, color = tokens.muted)
        if (live) Text(reasoning.trim().takeLast(LIVE_CHARS), fontSize = 13.sp, lineHeight = 19.sp, color = tokens.muted, maxLines = 6)
        else if (open) Text(reasoning.trim(), fontSize = 13.sp, lineHeight = 19.sp, color = tokens.muted)
    }
}

/** How much of the newest reasoning shows while it streams: a few lines, not the whole trace. */
private const val LIVE_CHARS = 360

@Composable
private fun Composer(
    text: String,
    placeholder: String,
    running: Boolean,
    canSend: Boolean,
    onText: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = text, onValueChange = onText, placeholder = { Text(placeholder) },
            shape = Square, maxLines = 5, modifier = Modifier.weight(1f),
        )
        // Material's 24 dp side padding left a 72 dp button too little room, and the label wrapped
        // ("Sen d"): a narrower padding and one line.
        val pad = PaddingValues(horizontal = 8.dp)
        val size = Modifier.size(width = 76.dp, height = 52.dp)
        if (running) {
            OutlinedButton(onClick = onStop, shape = Square, contentPadding = pad, modifier = size) { Text("Stop", maxLines = 1, softWrap = false) }
        } else {
            Button(onClick = onSend, enabled = canSend && text.isNotBlank(), shape = Square, colors = primaryButtonColors(), contentPadding = pad, modifier = size) {
                Text("Send", maxLines = 1, softWrap = false)
            }
        }
    }
}
