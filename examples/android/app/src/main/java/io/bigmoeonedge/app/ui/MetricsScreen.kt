package io.bigmoeonedge.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Engine: the live figures of the current (or last) answer, from the server's token and done events
 * (the live card, MetricsLive.kt): speed, what each token waited for, what it found in memory.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricsScreen(modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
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
        }
    }
}
