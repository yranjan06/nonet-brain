package io.bigmoeonedge.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.bigmoeonedge.app.data.Tone
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared UI atoms used by the screens. */


/** The ok and warn colours of the current appearance: what a state's colour is picked from. */
@Composable
fun okColor(): Color = tokens.ok

@Composable
fun warnColor(): Color = tokens.warn

/** The tint a state colour sits on in a badge or a banner, from the same token table. */
@Composable
fun tintFor(colour: Color): Color = with(tokens) {
    when (colour) {
        ok -> okTint
        warn -> warnTint
        err -> errTint
        accent, accentInk -> accentTint
        else -> colour.copy(alpha = 0.14f)
    }
}

/** A verdict's or a state's colour, from the tone a code picked; [Tone.NONE] is the muted text. */
@Composable
fun toneColor(t: Tone): Color = when (t) {
    Tone.OK -> okColor()
    Tone.WARN -> warnColor()
    Tone.ERR -> MaterialTheme.colorScheme.error
    Tone.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** A small label on its colour's tint: a state, a source, a role. */
@Composable
fun Chip(text: String, colour: Color) {
    Surface(color = tintFor(colour), shape = Corner) {
        Text(
            text, fontSize = 12.sp, fontFamily = CapsFont, color = colour, maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}





/**
 * Where models are loaded or downloaded, the engine's state when that cannot happen, and the way
 * back: an engine that is down says why and offers to start, so nobody has to find Start engine in
 * Settings. While it starts (no reason yet) it says only that; a crash it came back from is said
 * once, until the next load.
 */
@Composable
fun EngineDown(engine: io.bigmoeonedge.app.engine.EngineUi) {
    val context = androidx.compose.ui.platform.LocalContext.current
    engine.crashNote?.let { Text(it, color = tokens.muted, fontSize = 13.sp) }
    if (engine.serverUp) return
    val why = engine.serverError?.lineSequence()?.firstOrNull()?.take(120)
    if (why == null) {
        Text("Starting the engine…", color = tokens.muted, fontSize = 13.sp)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(why, color = tokens.err, fontSize = 13.sp, modifier = Modifier.weight(1f))
        OutlinedButton(shape = Corner, onClick = { io.bigmoeonedge.app.engine.Engine.start(context) }) { Text("Start engine") }
    }
}
