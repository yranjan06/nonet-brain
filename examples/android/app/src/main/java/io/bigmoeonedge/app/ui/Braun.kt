package io.bigmoeonedge.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// NoNet Brain's "Braun paper" parts: hairline cards, a slide switch, tick rows and a tick dial,
// ink on paper with one red for what is live. Every mark is drawn from a measured figure.

/** A hairline card with wide corners: the panel every group of figures sits on. */
@Composable
fun PanelCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.border(BorderStroke(1.dp, tokens.lineStrong), SheetCorner).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/**
 * A two-position slide switch, as on a Braun panel: [left] and [right] either side, the knob on the
 * side that is on. A tap asks for the other side.
 */
@Composable
fun BraunSwitch(left: String, right: String, rightOn: Boolean?, enabled: Boolean, onLeft: () -> Unit, onRight: () -> Unit) {
    val knob by animateFloatAsState(if (rightOn == true) 1f else 0f, tween(220), label = "switch")
    val label = when (rightOn) {
        true -> "$right is on. Switch to $left"
        false -> "$left is on. Switch to $right"
        null -> "Choose $left or $right"
    }
    // Each label picks its own side and the track flips to the other: with no side on yet (nothing
    // loaded), a tap on the left label must not pick the right one.
    Row(
        Modifier.heightIn(min = 44.dp).semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            left, style = PanelLabel, color = if (rightOn == false) tokens.text else tokens.muted,
            fontWeight = if (rightOn == false) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.clickable(enabled = enabled && rightOn != false, role = Role.Button) { onLeft() }.padding(horizontal = 6.dp, vertical = 14.dp),
        )
        Box(
            Modifier.clickable(enabled = enabled, role = Role.Switch) { if (rightOn == true) onLeft() else onRight() }
                .padding(vertical = 11.dp).size(width = 44.dp, height = 22.dp)
                .border(BorderStroke(1.5.dp, tokens.text), RoundedCornerShape(11.dp)),
        ) {
            Box(
                Modifier.padding(2.dp).offset(x = 22.dp * knob).size(15.dp).alpha(if (rightOn == null) 0.3f else 1f)
                    .background(tokens.text, CircleShape).align(Alignment.CenterStart),
            )
        }
        Text(
            right, style = PanelLabel, color = if (rightOn == true) tokens.text else tokens.muted,
            fontWeight = if (rightOn == true) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.clickable(enabled = enabled && rightOn != true, role = Role.Button) { onRight() }.padding(horizontal = 6.dp, vertical = 14.dp),
        )
    }
}

/** A dot that is red and breathing while the engine writes, an ink ring while it rests. */
@Composable
fun LiveDot(live: Boolean, size: Dp = 7.dp) {
    if (live) {
        val pulse = rememberInfiniteTransition(label = "live")
        val a by pulse.animateFloat(1f, 0.35f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "live-a")
        Box(Modifier.size(size).alpha(a).background(LiveRed, CircleShape))
    } else {
        Box(Modifier.size(size).border(BorderStroke(1.dp, tokens.text), CircleShape))
    }
}

/**
 * The newest tokens as a row of ticks, like a tuning scale: each tick one token, as tall as what it
 * read from flash; the token being written is red. On a model that runs from memory every tick is
 * short: nothing was read.
 */
@Composable
fun TokenTicks(reads: List<Double>, live: Boolean, modifier: Modifier = Modifier, count: Int = 32, height: Dp = 26.dp) {
    val shown = reads.takeLast(count)
    val top = (shown.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val ink = tokens.text
    val faint = tokens.line
    val red = LiveRed
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = "Flash read by the last ${shown.size} tokens" }) {
        val step = size.width / count
        val w = 3.dp.toPx()
        for (i in 0 until count) {
            val j = i - (count - shown.size)
            val x = step * i + (step - w) / 2
            val (h, c) = if (j < 0) {
                5.dp.toPx() to faint
            } else {
                val frac = (shown[j] / top).toFloat()
                (6.dp.toPx() + frac * (size.height - 6.dp.toPx())) to (if (live && j == shown.lastIndex) red else ink)
            }
            drawRect(c, topLeft = Offset(x, size.height - h), size = androidx.compose.ui.geometry.Size(w, h))
        }
    }
}

/**
 * How far the engine has read the prompt, as the same row of ticks: inked up to [share], the leading
 * tick red, the rest faint.
 */
@Composable
fun ProgressTicks(share: Float, modifier: Modifier = Modifier, count: Int = 32, height: Dp = 26.dp) {
    val ink = tokens.text
    val faint = tokens.line
    val red = LiveRed
    val done = (share.coerceIn(0f, 1f) * count).toInt()
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = "Read ${(share * 100).toInt()} percent of the prompt" }) {
        val step = size.width / count
        val w = 3.dp.toPx()
        for (i in 0 until count) {
            val x = step * i + (step - w) / 2
            val (h, c) = when {
                i < done -> 16.dp.toPx() to ink
                i == done -> size.height to red
                else -> 5.dp.toPx() to faint
            }
            drawRect(c, topLeft = Offset(x, size.height - h), size = androidx.compose.ui.geometry.Size(w, h))
        }
    }
}

/**
 * A dial of ticks round a 0..[max] scale, inked up to [value], with a red point at the value and
 * [center] in the middle (the figure itself). [description] says the reading for a screen reader.
 */
@Composable
fun TickDial(value: Double, max: Double, description: String, modifier: Modifier = Modifier, ticks: Int = 48, center: @Composable BoxScope.() -> Unit) {
    val frac by animateFloatAsState((value / max).coerceIn(0.0, 1.0).toFloat(), tween(400), label = "dial")
    val ink = tokens.text
    val faint = tokens.line
    val red = LiveRed
    Box(modifier.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension / 2
            val c = Offset(size.width / 2, size.height / 2)
            for (i in 0 until ticks) {
                val on = i.toFloat() / ticks < frac
                val len = (if (on) 9.dp else 5.dp).toPx()
                val a = 2 * PI * i / ticks - PI / 2
                val outer = r - 2.dp.toPx()
                val p1 = Offset(c.x + (outer * cos(a)).toFloat(), c.y + (outer * sin(a)).toFloat())
                val p2 = Offset(c.x + ((outer - len) * cos(a)).toFloat(), c.y + ((outer - len) * sin(a)).toFloat())
                drawLine(if (on) ink else faint, p1, p2, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Butt)
            }
            val a = 2 * PI * frac - PI / 2
            val rd = r - 18.dp.toPx()
            drawCircle(red, radius = 4.dp.toPx(), center = Offset(c.x + (rd * cos(a)).toFloat(), c.y + (rd * sin(a)).toFloat()))
        }
        center()
    }
}

/** Bars for the newest tokens: each as tall as what it read from flash, the newest red while live. */
@Composable
fun FlashBars(reads: List<Double>, live: Boolean, modifier: Modifier = Modifier) {
    val top = (reads.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val ink = tokens.text
    val red = LiveRed
    val base = tokens.lineStrong
    Canvas(modifier.fillMaxWidth().semantics { contentDescription = "Flash read by the last ${reads.size} tokens, as bars" }) {
        val n = RECENT_BARS
        val gap = 1.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        val shown = reads.takeLast(n)
        shown.forEachIndexed { i, v ->
            val x = (n - shown.size + i) * (w + gap)
            val h = (3.dp.toPx() + (v / top).toFloat() * (size.height - 3.dp.toPx()))
            drawRect(if (live && i == shown.lastIndex) red else ink, topLeft = Offset(x, size.height - h), size = androidx.compose.ui.geometry.Size(w, h))
        }
        drawLine(base, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
    }
}

/** How many tokens [FlashBars] draws: every one [io.bigmoeonedge.app.data.Telemetry] keeps. */
private const val RECENT_BARS = io.bigmoeonedge.app.data.RECENT_TOKENS

/** A figure in thin numerals with its unit beneath, as the panels read: "88%" over "cache". */
@Composable
fun Figure(value: String, unit: String, size: Int = 20, alignEnd: Boolean = false) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(value, style = numeral(size), color = tokens.text)
        Text(unit, fontFamily = MonoFont, fontSize = 11.sp, color = tokens.muted)
    }
}

/** A short horizontal rule under the current tab, as the line-art panels mark it. */
@Composable
fun TabMark(on: Boolean) {
    Box(Modifier.width(18.dp).height(2.dp).background(if (on) tokens.text else Color.Transparent))
}
