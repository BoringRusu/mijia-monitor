package com.mijia.acmonitor.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    val windowState = rememberWindowState(
        width = 1220.dp,
        height = 820.dp,
        position = WindowPosition.Aligned(Alignment.Center),
    )

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "米家空调底层状态监测 · Fluent 2 Desktop",
    ) {
        val scope = rememberCoroutineScope()
        val appState = remember { DesktopAppState(scope) }

        LaunchedEffect(Unit) {
            appState.start()
        }
        DisposableEffect(Unit) {
            onDispose { appState.dispose() }
        }

        DesktopApp(appState = appState)
    }
}
