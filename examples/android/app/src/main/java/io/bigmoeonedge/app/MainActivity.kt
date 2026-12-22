package io.bigmoeonedge.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import io.bigmoeonedge.app.ui.tokens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.bigmoeonedge.app.ui.MonoFont
import io.bigmoeonedge.app.ui.TabMark
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import io.bigmoeonedge.app.chat.Chat
import io.bigmoeonedge.app.chat.LanguageStats
import io.bigmoeonedge.app.data.AppPrefs
import io.bigmoeonedge.app.engine.BigCores
import io.bigmoeonedge.app.engine.Engine
import io.bigmoeonedge.app.text.Words
import io.bigmoeonedge.app.ui.ChatNav
import io.bigmoeonedge.app.ui.BmoeTheme
import androidx.compose.foundation.layout.Column
import io.bigmoeonedge.app.ui.ChatScreen
import io.bigmoeonedge.app.ui.EngineStatusLine
import io.bigmoeonedge.app.ui.SetupScreen
import io.bigmoeonedge.app.data.Setup
import io.bigmoeonedge.app.ui.MetricsScreen
import io.bigmoeonedge.app.ui.ModelsScreen
import io.bigmoeonedge.app.ui.rememberImeVisible

/**
 * NoNet Brain: three screens in the bar over the one engine (chat, the engine's live figures, models),
 * plus the first run; each a client of bmoe-server on loopback. The server starts
 * with the app (plain chat: `--chat-only`) and stays up in a foreground service; the model it
 * holds is loaded from Models.
 */
class MainActivity : ComponentActivity() {

    private val requestNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Chat.init(this)
        LanguageStats.init(this)
        // The engine is started in onStart, which follows every onCreate.
        setContent {
            val theme by AppPrefs.theme(this).collectAsStateWithLifecycle()
            // NoNet Brain is paper and ink whatever the system theme: the look was designed light only.
            BmoeTheme(AppPrefs.paletteFor(theme, systemDark = false)) {
                Surface(color = MaterialTheme.colorScheme.background) { Root() }
            }
        }
    }

    /**
     * Back in front: the engine is started again if it went away meanwhile (MIUI ends a background
     * service with its process, and the activity, kept, never runs onCreate again). Starting a
     * running engine does nothing.
     */
    override fun onStart() {
        super.onStart()
        Engine.start(this)
    }
}

/**
 * Machine's mark: the gauge the web UI's sidebar shows for it (ui/src/components/Icon.svelte, `gauge`),
 * drawn from the same paths with a stroke weighted to sit beside the bar's filled icons.
 */
private val MachineIcon: ImageVector = ImageVector.Builder("machine", 24.dp, 24.dp, 24f, 24f).apply {
    listOf("M4 16a8 8 0 1 1 16 0", "M12 16l3.5-5", "M4 16h2", "M18 16h2").forEach {
        addPath(
            addPathNodes(it), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }
}.build()

/** A screen and the bar item that shows it as current. NoNet Brain's bar: Chat, Engine (the live figures), Models. */
private enum class Screen(val label: String, val icon: ImageVector?) {
    CHAT("Chat", Icons.Filled.Email),
    METRICS("Engine", MachineIcon),
    MODELS("Models", Icons.AutoMirrored.Filled.List),
    /** The first run: getting a first model onto the phone. Under Models, where it would otherwise be found. */
    SETUP("Get started", null),
}

/** The bar item lit while [this] is shown. */
private val Screen.barItem: Screen get() = when (this) {
    Screen.SETUP -> Screen.MODELS
    else -> this
}

/**
 * The defaults NoNet Brain was measured with on a 6 GB phone with two big cores: no thinking span (it
 * delays every answer by a minute or more), a 1500 MiB expert cache, one compute thread per big core
 * (the engine runs on those alone, see BigCores), and an answer cap, so a small model that falls into
 * a loop stops instead of running for minutes. Sampling is left as measured: a repeat penalty would
 * change the 8B model's Hindi answers too. Each is set once, and never over a value the person set
 * themselves.
 */
private val NONET_DEFAULTS: Map<String, Any> = mapOf(
    "think" to false,
    "cache-mb" to 1500,
    "threads" to (BigCores.list().size.takeIf { it > 0 } ?: 2),
    "n-predict" to 1024,
)

@Composable
private fun Root() {
    var screen by rememberSaveable { mutableStateOf(Screen.CHAT) }
    // NoNet Brain has no settings screen: a link to a setting (the context warning) opens the Engine figures.
    val openSetting = { _: String -> screen = Screen.METRICS }
    // With nothing on the phone and nothing coming there is nothing to chat with: the first listing of
    // a launch then opens the first run instead. Once: a person who then goes to Chat stays there.
    var firstListingSeen by rememberSaveable { mutableStateOf(false) }
    val models by remember { Engine.state.map { it.models }.distinctUntilChanged() }.collectAsStateWithLifecycle(null)
    LaunchedEffect(models) {
        val m = models ?: return@LaunchedEffect
        if (firstListingSeen) return@LaunchedEffect
        firstListingSeen = true
        if (screen == Screen.CHAT && Setup.firstRun(m.local.size, downloading = m.catalog.any { it.serverStatus == "downloading" })) {
            screen = Screen.SETUP
        }
    }
    // A measurement or a load shows its progress in the status line; there is no Wizard to jump to.
    val config by remember { Engine.state.map { it.config }.distinctUntilChanged() }.collectAsStateWithLifecycle(null)
    LaunchedEffect(config) {
        val c = config ?: return@LaunchedEffect
        val missing = NONET_DEFAULTS.filterKeys { it !in c.userKeys }
        if (missing.isNotEmpty()) Engine.setConfig(missing)
    }
    // While the keyboard is up the window is resized above it, and the bars would ride on top of it,
    // taking the room the field being typed into needs (and covering a screen's own button). Nobody
    // switches screens mid-sentence: the bars step aside and come back when the keyboard goes.
    val typing = rememberImeVisible()
    // Back returns to the conversation before it leaves the app: without this, the Back that closes the
    // keyboard after a value is typed, made once too often, put the app away as if it had closed.
    // The first run keeps the system's Back, and Metrics has its own.
    BackHandler(enabled = screen != Screen.CHAT && screen != Screen.SETUP) { screen = Screen.CHAT }

    Scaffold(
        bottomBar = {
            // The status line sits on every screen, above the bar a thumb reaches: one place, one look.
            if (!typing) Column {
                EngineStatusLine(onChat = screen == Screen.CHAT, onOpenModels = { screen = Screen.MODELS }, onOpenSetting = openSetting)
                // The bar is paper with a hairline above it; the screens in mono caps, the current one
                // marked by a short rule beneath, as the line-art panels mark a tab.
                HorizontalDivider(color = tokens.lineStrong, thickness = 1.dp)
                Row(Modifier.fillMaxWidth().background(tokens.bg).navigationBarsPadding().height(56.dp)) {
                    Screen.values().forEach { s ->
                        if (s.icon == null) return@forEach
                        val on = screen.barItem == s
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .clickable(role = Role.Tab) { screen = s }
                                .semantics { selected = on },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                s.label.uppercase(), fontFamily = MonoFont, fontSize = 11.sp, letterSpacing = 1.5.sp,
                                fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                                color = if (on) tokens.text else tokens.muted,
                            )
                            Spacer(Modifier.height(6.dp))
                            TabMark(on)
                        }
                    }
                }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (screen) {
            Screen.CHAT -> ChatScreen(
                m,
                ChatNav(
                    openModels = { screen = Screen.MODELS }, openSetting = openSetting,
                    openPlan = { screen = Screen.METRICS }, openMetrics = { screen = Screen.METRICS },
                ),
            )
            Screen.MODELS -> ModelsScreen(m, onOpenChat = { screen = Screen.CHAT })
            Screen.METRICS -> MetricsScreen(m, onBack = { screen = Screen.CHAT })
            Screen.SETUP -> SetupScreen(m, onOpenChat = { screen = Screen.CHAT }, onOpenModels = { screen = Screen.MODELS })
        }
    }
}
