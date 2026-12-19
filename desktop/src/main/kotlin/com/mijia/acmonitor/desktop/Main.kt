package com.mijia.acmonitor.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.mijia.acmonitor.desktop.platform.DesktopTrayIcon
import com.mijia.acmonitor.desktop.platform.EfficiencyModePolicy
import com.mijia.acmonitor.desktop.platform.TrayVisualState
import java.awt.Frame
import java.awt.SystemTray
import java.util.Locale

fun main() = application {
    val windowState = rememberWindowState(
        width = 1220.dp,
        height = 820.dp,
        position = WindowPosition.Aligned(Alignment.Center),
    )

    val scope = rememberCoroutineScope()
    val appState = remember { DesktopAppState(scope) }
    val state by appState.uiState.collectAsState()

    var isWindowVisible by remember { mutableStateOf(true) }
    var hasShownTrayHint by remember { mutableStateOf(false) }
    var awtWindow by remember { mutableStateOf<java.awt.Window?>(null) }

    val isTraySupported = remember {
        runCatching { SystemTray.isSupported() }.getOrDefault(false)
    }
    val trayState = rememberTrayState()

    val idleIcon = remember { DesktopTrayIcon.createPainter(TrayVisualState.IDLE) }
    val localHistoryIcon = remember { DesktopTrayIcon.createPainter(TrayVisualState.LOCAL_HISTORY) }
    val recordingIcon = remember { DesktopTrayIcon.createPainter(TrayVisualState.CSV_RECORDING) }

    LaunchedEffect(Unit) {
        appState.start()
    }
    DisposableEffect(Unit) {
        onDispose { appState.dispose() }
    }

    fun hideToTray() {
        isWindowVisible = false
        appState.setWindowVisible(false)
        if (!hasShownTrayHint && isTraySupported) {
            hasShownTrayHint = true
            trayState.sendNotification(
                Notification(
                    title = "米家空调监测已转入后台",
                    message = "本地趋势记录与 CSV 录制将继续运行；双击托盘图标恢复窗口，右键可彻底退出。",
                    type = Notification.Type.Info,
                ),
            )
        }
    }

    fun restoreWindow() {
        windowState.isMinimized = false
        appState.setWindowVisible(true)
        isWindowVisible = true
        awtWindow?.let { w ->
            w.isVisible = true
            if (w is Frame) {
                w.extendedState = w.extendedState and Frame.ICONIFIED.inv()
            }
            w.toFront()
            w.requestFocus()
        }
    }

    fun quitApplication() {
        appState.dispose()
        exitApplication()
    }

    val selectedDeviceName = state.snapshot?.device?.name
        ?: state.visibleDevices.firstOrNull { it.did == state.selectedDeviceDid }?.name
        ?: state.allDevices.firstOrNull { it.did == state.selectedDeviceDid }?.name
    val indoorTempC = state.snapshot?.indoorTemperature
    val isLoggedInOrMock = state.prefs.mockMode || state.session != null

    if (isTraySupported) {
        val activeTrayIcon = when {
            state.recording.isRecording -> recordingIcon
            state.prefs.localHistoryEnabled -> localHistoryIcon
            else -> idleIcon
        }
        val trayTooltip = DesktopTrayIcon.buildTooltip(
            deviceName = selectedDeviceName,
            indoorTempC = indoorTempC,
            isRecordingCsv = state.recording.isRecording,
            csvSampleCount = state.recording.sampleCount,
            isLocalHistoryEnabled = state.prefs.localHistoryEnabled,
            localHistoryIntervalSec = state.prefs.localHistoryIntervalSec,
            isEfficiencyModeActive = state.isEfficiencyModeActive,
        )
        val baseStatusMenuText = when {
            state.recording.isRecording -> "状态：CSV 录制中 (已采 ${state.recording.sampleCount} 条)"
            state.prefs.localHistoryEnabled -> "状态：本地趋势记录中 (每 ${state.prefs.localHistoryIntervalSec}s)"
            else -> "状态：待机中"
        }
        val statusMenuText = if (state.isEfficiencyModeActive) {
            "$baseStatusMenuText · 效率模式"
        } else {
            baseStatusMenuText
        }

        Tray(
            state = trayState,
            icon = activeTrayIcon,
            tooltip = trayTooltip,
            onAction = { restoreWindow() },
            menu = {
                Item(
                    text = statusMenuText,
                    enabled = false,
                    onClick = {},
                )
                if (!selectedDeviceName.isNullOrBlank()) {
                    val tempSuffix = indoorTempC?.let { String.format(Locale.US, " · %.1f°C", it) }.orEmpty()
                    Item(
                        text = "当前设备：$selectedDeviceName$tempSuffix",
                        enabled = false,
                        onClick = {},
                    )
                }
                Separator()
                Item(
                    text = if (isWindowVisible) "隐藏到系统托盘" else "显示主窗口",
                    onClick = { if (isWindowVisible) hideToTray() else restoreWindow() },
                )
                CheckboxItem(
                    text = "本地趋势记录 (7天)",
                    checked = state.prefs.localHistoryEnabled,
                    enabled = isLoggedInOrMock,
                    onCheckedChange = { appState.setLocalHistoryEnabled(it) },
                )
                CheckboxItem(
                    text = "关闭窗口时最小化到托盘",
                    checked = state.prefs.minimizeToTrayOnClose,
                    onCheckedChange = { appState.setMinimizeToTrayOnClose(it) },
                )
                CheckboxItem(
                    text = "后台效率模式 (EcoQoS)",
                    checked = state.prefs.efficiencyModePolicy != EfficiencyModePolicy.OFF,
                    onCheckedChange = { enabled ->
                        appState.setEfficiencyModePolicy(
                            if (enabled) EfficiencyModePolicy.BACKGROUND_ONLY else EfficiencyModePolicy.OFF,
                        )
                    },
                )
                Separator()
                Item(
                    text = "彻底退出",
                    onClick = { quitApplication() },
                )
            },
        )
    }

    if (isWindowVisible) {
        Window(
            onCloseRequest = {
                if (state.prefs.minimizeToTrayOnClose && isTraySupported) {
                    hideToTray()
                } else {
                    quitApplication()
                }
            },
            state = windowState,
            title = "米家空调底层状态监测 · Fluent 2 Desktop",
            icon = idleIcon,
        ) {
            val currentWindow = this.window
            DisposableEffect(currentWindow) {
                awtWindow = currentWindow
                onDispose { awtWindow = null }
            }
            DesktopApp(
                appState = appState,
                canHideToTray = isTraySupported,
                onHideToTray = { hideToTray() },
            )
        }
    }
}
