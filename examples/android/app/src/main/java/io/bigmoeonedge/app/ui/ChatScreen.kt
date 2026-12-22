package io.bigmoeonedge.app.ui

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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
import io.bigmoeonedge.app.chat.Prefill
import io.bigmoeonedge.app.data.liveTokensPerSecond
import io.bigmoeonedge.app.engine.Engine
import io.bigmoeonedge.app.engine.LocalModel
import kotlinx.coroutines.launch
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Where the chat sends the person: the other screens. */
data class ChatNav(
    val openModels: () -> Unit,
    val openSetting: (String) -> Unit,
    val openPlan: () -> Unit = {},
    val openMetrics: () -> Unit = {},
)

/** Fast is the small dense model, Smart the 8B mixture of experts: recognised by their file names. */
private fun isFast(m: LocalModel) = m.name.startsWith("LFM2-350M", ignoreCase = true)
private fun isSmart(m: LocalModel) = m.name.contains("LFM2.5-8B", ignoreCase = true)

/**
 * The chat, in NoNet Brain's "Braun paper" look: the mark and the Fast/Smart slide switch; a panel of
 * live figures whose ticks are the newest tokens (each as tall as what it read from flash, the one
 * being written red); the answer language as a three-stop slider with each language's own figures;
 * the conversation; and the composer with its one red button.
 */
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
    val smartOn = when {
        smart != null && loadedPath == smart.path -> true
        fast != null && loadedPath == fast.path -> false
        else -> null
    }
    // The model last loaded, so a question asked after the engine freed it (idle for a while) loads it
    // again instead of leaving a grey Send button that looks stuck.
    var lastPath by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(loadedPath) { if (loadedPath != null) lastPath = loadedPath }
    // Why the chat on screen is a new one, when the app started it (another language or model).
    var fresh by remember { mutableStateOf<String?>(null) }
    var reloading by remember { mutableStateOf(false) }

    /** Load [path], starting a new chat first when one is going: a chat keeps the model it began with. */
    fun loadModel(path: String, label: String) {
        if (chat.items.isNotEmpty()) {
            Chat.newConversation()
            fresh = "NEW CHAT · $label · A CHAT KEEPS ONE MODEL"
        }
        scope.launch { Engine.load(path) }
    }

    fun send() {
        val prompt = text.trim()
        if (prompt.isEmpty() || chat.running || reloading) return
        val l = lang
        LanguageStats.askedIn = l
        // A conversation keeps one language, asked for in its system prompt. Asking in another language
        // once it has answers starts a new conversation: the model keeps to the language its earlier
        // answers are in, and a changed system prompt makes the engine read the whole history again.
        val go = { Chat.send(prompt, think = false) { ok -> if (ok) text = "" } }
        val ask = {
            if (chat.system == l.system) go()
            else {
                if (chat.items.isNotEmpty()) {
                    Chat.newConversation()
                    fresh = "NEW CHAT · ${l.name} · A CHAT KEEPS ONE LANGUAGE"
                }
                Chat.setSystem(l.system) { ok -> if (ok) go() }
            }
        }
        val path = lastPath
        if (engine.info?.model == null && path != null) {
            // The engine freed the model while idle: load it again, then ask.
            reloading = true
            scope.launch {
                Engine.load(path)
                withTimeoutOrNull(RELOAD_WAIT_MS) { Engine.state.first { it.info?.ready == true && it.info?.model?.path == path } }
                reloading = false
                if (Engine.current.info?.model?.path == path) ask()
            }
        } else {
            ask()
        }
    }

    Column(modifier.fillMaxSize().background(tokens.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandMark()
            Spacer(Modifier.weight(1f))
            BraunSwitch(
                left = "FAST", right = "SMART", rightOn = smartOn,
                enabled = !engine.loading && !chat.running,
                // Before the engine has listed the phone's models (just after launch) a tap waits for the
                // list instead of sending the person to Models as if the model were missing.
                onLeft = { if (fast != null) loadModel(fast.path, "FAST") else if (engine.models != null) nav.openModels() },
                onRight = { if (smart != null) loadModel(smart.path, "SMART") else if (engine.models != null) nav.openModels() },
            )
            // A labelled button, not a bare +: it starts a new chat (the model then reads nothing old).
            Text(
                "NEW", style = PanelLabel, color = tokens.text, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp).border(BorderStroke(1.dp, tokens.lineStrong), Corner)
                    .clickable(enabled = !chat.running, role = Role.Button, onClickLabel = "Start a new chat") { Chat.newConversation(); fresh = null }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        LivePanel(engine.live, modelName, engine.loading || reloading, chat.running, chat.prefill, nav.openMetrics)
        LanguageSlider(lang, modelName, stats) { l -> lang = l; LanguageStats.setLanguage(l) }
        // The small model cannot write Hindi (measured: it loops on nonsense); say so where it is chosen.
        if (smartOn == false && lang != AnswerLanguage.ENGLISH) {
            Text(
                "Fast (350M) writes Hindi and Hinglish poorly. For ${lang.label}, switch to Smart.",
                fontSize = 12.sp, lineHeight = 16.sp, color = tokens.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }
        fresh?.takeIf { chat.items.size <= 2 }?.let { Text(it, style = PanelLabel, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        // With no model loaded, the status line above the bar says so and offers Models: not repeated here.
        if (chat.items.isEmpty()) {
            Ask(lang, Modifier.weight(1f)) { text = it }
        } else {
            Messages(chat.items, chat.figures.mapValues { it.value.summary }, Modifier.weight(1f))
        }
        chat.error?.let { e ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e, color = tokens.err, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { Chat.clearError() }) { Text("OK", color = tokens.text) }
            }
        }
        Composer(
            text = text,
            placeholder = lang.placeholder,
            running = chat.running,
            canSend = (engine.info?.model != null || lastPath != null) && !engine.loading && !reloading,
            onText = { text = it },
            onSend = ::send,
            onStop = { Chat.stop() },
        )
    }
}

/**
 * The live panel: the newest tokens as ticks, then the speed in thin numerals beside the cache and
 * what a token read from flash. Tapping it opens the Engine screen.
 */
@Composable
private fun LivePanel(t: io.bigmoeonedge.app.data.Telemetry, model: String, loading: Boolean, live: Boolean, prefill: Prefill?, onOpen: () -> Unit) {
    // Before the first word the engine reads the prompt; on a phone a long conversation takes minutes,
    // so the panel shows how far it has read instead of sitting still (it looked frozen).
    val reading = live && prefill != null && prefill.reading
    val since = remember(prefill?.total, prefill?.cached) { System.currentTimeMillis() }
    val seconds by produceState(0, since, reading) {
        while (reading) { value = ((System.currentTimeMillis() - since) / 1000).toInt(); delay(1000) }
    }
    if (reading) {
        val todo = (prefill!!.total - prefill.cached).coerceAtLeast(1)
        PanelCard(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).clickable(onClick = onOpen)) {
            Text(model.removeSuffix(".gguf"), fontFamily = MonoFont, fontSize = 11.sp, color = tokens.text, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("READING · ${seconds} s · ${prefill.processed} / $todo TOKENS", style = PanelLabel, maxLines = 1, modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiveDot(true)
                    Text("LIVE", style = PanelLabel, color = tokens.text)
                }
            }
            ProgressTicks(prefill.share)
            Row(verticalAlignment = Alignment.Bottom) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Text("${(prefill.share * 100).toInt()}%", style = numeral(44), color = tokens.text)
                    Text("read", fontFamily = MonoFont, fontSize = 11.sp, color = tokens.muted, modifier = Modifier.padding(bottom = 4.dp))
                }
                Figure(if (prefill.cached > 0) "${prefill.cached}" else "0", "already held", alignEnd = true)
            }
        }
        return
    }
    val us = Locale.US
    val streamed = t.recentReadMib.any { it > 0 }
    val tokS = if (live) t.liveTokensPerSecond() else t.avgTokensPerSecond
    val shownTokS by animateFloatAsState(tokS.toFloat().coerceAtLeast(0f), tween(400), label = "tok-s")
    val mbPerTok = t.recentReadMib.takeLast(8).takeIf { it.isNotEmpty() }?.average()
    val head = when {
        loading -> "LOADING THE MODEL…"
        model.isEmpty() -> "LOAD FAST OR SMART TO START"
        t.recentReadMib.isEmpty() -> "TICKS: THE NEWEST TOKENS"
        streamed -> "LAST ${minOf(32, t.recentReadMib.size)} TOKENS · MB FROM FLASH"
        else -> "LAST ${minOf(32, t.recentReadMib.size)} TOKENS · ALL IN RAM"
    }
    PanelCard(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).clickable(onClick = onOpen)) {
        // Which file answers, always in view: Fast and Smart are names, this is the model itself.
        Text(model.removeSuffix(".gguf").ifEmpty { "no model loaded" }, fontFamily = MonoFont, fontSize = 11.sp, color = tokens.text, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(head, style = PanelLabel, maxLines = 1, modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiveDot(live)
                Text(if (live) "LIVE" else "IDLE", style = PanelLabel, color = tokens.text)
            }
        }
        TokenTicks(t.recentReadMib, live)
        Row(verticalAlignment = Alignment.Bottom) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Text(if (tokS > 0) String.format(us, "%.2f", shownTokS) else "–", style = numeral(44), color = tokens.text)
                Text("tok/s", fontFamily = MonoFont, fontSize = 11.sp, color = tokens.muted, modifier = Modifier.padding(bottom = 4.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Figure(if (t.cacheHitPct >= 0) String.format(us, "%.0f%%", t.cacheHitPct) else "–", "cache", alignEnd = true)
                Figure(mbPerTok?.let { String.format(us, "%.0f", it) } ?: "–", "MB/tok", alignEnd = true)
            }
        }
    }
}

/**
 * The answer language as a three-stop slider: a hairline across, a dot per language, the chosen one
 * filled; under each, that language's words a second for the loaded model, measured on this phone.
 */
@Composable
private fun LanguageSlider(lang: AnswerLanguage, model: String, stats: Map<String, LanguageFigures>, onPick: (AnswerLanguage) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 56.dp).padding(top = 30.dp).height(1.dp).background(tokens.lineStrong))
        Row(Modifier.fillMaxWidth()) {
            AnswerLanguage.values().forEach { l ->
                val on = l == lang
                // The figures come in as a parameter, not read from LanguageStats here: read here, a new
                // answer's figures never redrew the row, since none of its parameters had changed.
                val f = stats["$model|${l.id}"]
                val dot by animateFloatAsState(if (on) 16f else 10f, tween(220), label = "lang-dot")
                Column(
                    Modifier.weight(1f).heightIn(min = 64.dp)
                        .clickable(role = Role.RadioButton) { onPick(l) }
                        .semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(l.label, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = tokens.text)
                    Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(dot.dp).background(if (on) tokens.text else tokens.bg, CircleShape)
                                .border(BorderStroke(1.5.dp, tokens.text), CircleShape),
                        )
                    }
                    Text(
                        f?.let { String.format(Locale.US, "%.1f w/s", it.wordsS) } ?: "not yet",
                        fontFamily = MonoFont, fontSize = 10.sp, color = tokens.muted,
                    )
                }
            }
        }
    }
}

/**
 * Questions to start with, in the chosen answer language and its script: a Devanagari question sent with
 * Hinglish chosen pulled the answer into Devanagari (the model follows the script it reads).
 */
private val SUGGESTIONS = mapOf(
    AnswerLanguage.HINDI to listOf("भारत में मानसून कैसे आता है?", "चाय कैसे बनाते हैं?", "पानी क्यों बहता है?"),
    AnswerLanguage.HINGLISH to listOf("Bharat mein monsoon kaise aata hai?", "20,000 ki salary ka budget kaise banaun?", "Chai kaise banate hain?"),
    AnswerLanguage.ENGLISH to listOf("How does the monsoon reach India?", "Write a short story about a cat who cooks.", "Why is the sky blue?"),
)

/** Before the first question: the invitation in three languages, and questions in the chosen language. */
@Composable
private fun Ask(lang: AnswerLanguage, modifier: Modifier, onPick: (String) -> Unit) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("पूछो", fontFamily = TextFont, fontWeight = FontWeight.SemiBold, fontSize = 44.sp, lineHeight = 50.sp, color = tokens.text)
        Row {
            Text("Pucho · Ask", style = numeral(40), color = tokens.text)
            Text(".", style = numeral(40), color = LiveRed)
        }
        Text("RUNS ON THIS PHONE · NO INTERNET", style = PanelLabel, modifier = Modifier.padding(bottom = 6.dp))
        val tag = when (lang) {
            AnswerLanguage.HINDI -> "HI"
            AnswerLanguage.HINGLISH -> "HG"
            AnswerLanguage.ENGLISH -> "EN"
        }
        SUGGESTIONS.getValue(lang).forEach { q ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).border(BorderStroke(1.dp, tokens.lineStrong), Corner)
                    .clickable { onPick(q) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tag, fontFamily = MonoFont, fontSize = 10.sp, color = tokens.muted)
                Text(q, fontSize = 15.sp, lineHeight = 20.sp, color = tokens.text)
            }
        }
    }
}

/** The conversation: the person's messages on the right in a hairline bubble, the answers as text with their figures. */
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
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 20.dp), state = list, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Spacer(Modifier.height(4.dp)) }
        items(items, key = { it.id }) { item ->
            // A new message fades and slides in; reordering never happens, so only appearance animates.
            Box(Modifier.animateItem(fadeInSpec = tween(260), placementSpec = null, fadeOutSpec = null)) {
                when (item.kind) {
                    ChatItem.KIND_USER -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        Text(
                            AnswerLanguage.shown(item.text), fontSize = 15.sp, lineHeight = 22.sp, color = tokens.text,
                            modifier = Modifier.widthIn(max = 290.dp).border(BorderStroke(1.dp, tokens.lineStrong), BubbleCorner).padding(horizontal = 14.dp, vertical = 10.dp),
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
            item.streaming -> StreamingAnswer(item.text)
            else -> ChatMarkdown(item.text, fontSize = 17.sp)
        }
        // While it writes, a red block where the next word lands: the one live mark in the answer.
        if (item.streaming) {
            val blink = rememberInfiniteTransition(label = "cursor")
            val alpha by blink.animateFloat(1f, 0.15f, infiniteRepeatable(tween(530), RepeatMode.Reverse), label = "cursor-alpha")
            Box(Modifier.size(width = 8.dp, height = 18.dp).alpha(alpha).background(LiveRed))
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
                TextButton(onClick = { clipboard.setText(AnnotatedString(item.text)) }) { Text("Copy", fontSize = 12.sp, color = tokens.text) }
            }
        }
    }
}

/**
 * An answer as it streams, already formatted. Laying the whole answer out as markdown again for every
 * token took a full core on the phone and slowed the engine beside it, and plain text showed the raw
 * marks (** and #). So: the finished paragraphs as markdown, which Compose redraws only when a new one
 * completes, and the paragraph being written through [streamingMarkdown], cheap enough for every token.
 */
@Composable
private fun StreamingAnswer(text: String) {
    val cut = text.lastIndexOf("\n\n")
    val done = if (cut >= 0) text.substring(0, cut) else ""
    val tail = if (cut >= 0) text.substring(cut + 2) else text
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (done.isNotBlank()) ChatMarkdown(done, fontSize = 17.sp)
        if (tail.isNotEmpty()) Text(streamingMarkdown(tail), fontSize = 17.sp, lineHeight = 27.2.sp, color = tokens.text) // ChatMarkdown's 1.6
    }
}

private val HEADING = Regex("^#{1,6}\\s+")
private val BULLET = Regex("^\\s*[-*]\\s+")

/**
 * Light markdown for the paragraph still being written: a heading's #s and a bold run's ** are
 * dropped and their words set semibold, a list's - or * becomes a bullet. An unclosed ** stays bold to
 * the end of what has arrived, as it will be once the closing marks come.
 */
internal fun streamingMarkdown(s: String): AnnotatedString = buildAnnotatedString {
    s.split('\n').forEachIndexed { i, raw ->
        if (i > 0) append('\n')
        var line = raw
        val heading = HEADING.find(line)
        if (heading != null) line = line.substring(heading.value.length)
        val bullet = BULLET.find(line)
        if (bullet != null) {
            append("• ")
            line = line.substring(bullet.value.length)
        }
        if (heading != null) pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
        var bold = false
        var rest = line
        while (true) {
            val at = rest.indexOf("**")
            if (at < 0) {
                append(rest)
                break
            }
            append(rest.substring(0, at))
            if (bold) pop() else pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
            bold = !bold
            rest = rest.substring(at + 2)
        }
        if (bold) pop()
        if (heading != null) pop()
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
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, tokens.line), SheetCorner)
            .clickable(enabled = !live) { open = !open }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val head = if (live) "THINKING · $words words" else "THOUGHT · $words words · ${if (open) "hide" else "show"}"
        Text(head, style = PanelLabel)
        if (live) Text(reasoning.trim().takeLast(LIVE_CHARS), fontSize = 13.sp, lineHeight = 19.sp, color = tokens.muted, maxLines = 6)
        else if (open) Text(reasoning.trim(), fontSize = 13.sp, lineHeight = 19.sp, color = tokens.muted)
    }
}

/** How long a question waits for the model it reloads: Smart loads in about a minute on a 6 GB phone. */
private const val RELOAD_WAIT_MS = 180_000L

/** How much of the newest reasoning shows while it streams: a few lines, not the whole trace. */
private const val LIVE_CHARS = 360

/** The field, pill-ended, and the one red button: an arrow to send, a square to stop. */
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
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = text, onValueChange = onText, placeholder = { Text(placeholder, color = tokens.muted) },
            shape = Corner, maxLines = 5, modifier = Modifier.weight(1f),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = tokens.text, unfocusedBorderColor = tokens.lineStrong,
                focusedTextColor = tokens.text, unfocusedTextColor = tokens.text, cursorColor = tokens.text,
            ),
        )
        val active = running || (canSend && text.isNotBlank())
        val label = if (running) "Stop the answer" else "Send"
        Box(
            Modifier.size(52.dp).background(if (active) LiveRed else tokens.line, CircleShape)
                .clickable(enabled = active, role = Role.Button) { if (running) onStop() else onSend() }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            if (running) Box(Modifier.size(14.dp).background(Color.White, SmallCornerTiny))
            else Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, tint = if (active) Color.White else tokens.muted, modifier = Modifier.size(28.dp))
        }
    }
}

/** The stop square's slight rounding. */
private val SmallCornerTiny = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
