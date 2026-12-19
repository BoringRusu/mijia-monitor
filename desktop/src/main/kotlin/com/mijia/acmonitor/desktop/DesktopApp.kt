package com.mijia.acmonitor.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.desktop.platform.EfficiencyModePolicy
import com.mijia.acmonitor.desktop.platform.ThemeMode
import com.mijia.acmonitor.desktop.ui.DashboardView
import com.mijia.acmonitor.desktop.ui.DataCompareView
import com.mijia.acmonitor.desktop.ui.HomeMonitorView
import com.mijia.acmonitor.desktop.ui.LoginView
import com.mijia.acmonitor.desktop.ui.RawInspectorView
import com.mijia.acmonitor.desktop.ui.theme.BadgeTone
import com.mijia.acmonitor.desktop.ui.theme.Fluent2Theme
import com.mijia.acmonitor.desktop.ui.theme.FluentBadge
import com.mijia.acmonitor.desktop.ui.theme.FluentHomeDropdown
import com.mijia.acmonitor.desktop.ui.theme.FluentSecondaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSwitch

@Composable
fun DesktopApp(
    appState: DesktopAppState,
    canHideToTray: Boolean = false,
    onHideToTray: () -> Unit = {},
) {
    val state by appState.uiState.collectAsState()

    Fluent2Theme(themeMode = state.prefs.themeMode) {
        val colors = Fluent2Theme.colors
        if (!state.initialized) {
            Box(modifier = Modifier.fillMaxSize().background(colors.canvasBackground))
            return@Fluent2Theme
        }

        val showMainWorkspace = state.prefs.mockMode || state.session != null
        if (!showMainWorkspace) {
            LoginView(
                state = state,
                onRefreshQr = appState::refreshQr,
                onSaveQrToDesktop = appState::saveQrToDesktop,
                onEnableMockMode = { appState.setMockMode(true) },
            )
        } else {
            Row(modifier = Modifier.fillMaxSize().background(colors.canvasBackground)) {
                FluentSidebar(
                    state = state,
                    onSelectHome = appState::selectHome,
                    onSelectTab = appState::selectTab,
                    onSetThemeMode = appState::setThemeMode,
                    onSetAutoRefresh = appState::setAutoRefresh,
                    onSetLocalHistory = appState::setLocalHistoryEnabled,
                    onSetMinimizeToTrayOnClose = appState::setMinimizeToTrayOnClose,
                    onSetEfficiencyModePolicy = appState::setEfficiencyModePolicy,
                    canHideToTray = canHideToTray,
                    onHideToTray = onHideToTray,
                    onSetShowAllDevices = appState::setShowAllDevices,
                    onSetMockMode = appState::setMockMode,
                    onLogout = appState::logout,
                )

                Box(modifier = Modifier.fillMaxHeight().width(1.dp).background(colors.strokeDefault))

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (state.activeTab) {
                        DesktopTab.DASHBOARD -> DashboardView(
                            state = state,
                            onSelectDevice = appState::selectDevice,
                            onRefresh = appState::refreshSelectedSnapshot,
                            onSelectHistoryRange = appState::selectHistoryRange,
                            onSelectHistoryMetric = appState::selectHistoryMetric,
                            onLoadHistory = appState::loadHistory,
                            onToggleShowAllDevices = { appState.setShowAllDevices(!state.prefs.showAllDevices) },
                            onSetRecordingInterval = appState::setRecordingInterval,
                            onSetRecordingStageTag = appState::setRecordingStageTag,
                            onStartRecording = appState::startRecording,
                            onStopRecording = { appState.stopRecording() },
                            onOpenRecordingFolder = appState::openRecordingFolder,
                            onOpenMetricHistory = appState::openMetricHistory,
                            onCloseMetricHistory = appState::closeMetricHistory,
                            onSelectInspectedRange = appState::selectInspectedRange,
                            onEnableLocalHistory = { appState.setLocalHistoryEnabled(true) },
                            onClearLocalHistory = appState::clearSelectedLocalHistory,
                        )
                        DesktopTab.COMPARE -> DataCompareView(
                            state = state,
                            onSelectDevice = appState::selectDevice,
                            onSetCompareSource = appState::setCompareSource,
                            onSetCompareChartMode = appState::setCompareChartMode,
                            onSetCompareRange = appState::setCompareRange,
                            onToggleMetric = appState::toggleCompareMetric,
                            onApplyPreset = appState::setCompareMetricsPreset,
                            onRefreshCsvList = { appState.refreshAvailableCsvFiles() },
                            onSelectCsv = appState::selectCompareCsv,
                            onEnableLocalHistory = { appState.setLocalHistoryEnabled(true) },
                        )
                        DesktopTab.INSPECTOR -> RawInspectorView(
                            state = state,
                            onSelectDevice = appState::selectDevice,
                            onRefresh = appState::refreshSelectedSnapshot,
                        )
                        DesktopTab.HOME_MONITOR -> HomeMonitorView(
                            state = state,
                            onSelectCategory = appState::selectHomeCategory,
                            onRefresh = appState::refreshHomeMonitorCategory,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FluentSidebar(
    state: DesktopUiState,
    onSelectHome: (String) -> Unit,
    onSelectTab: (DesktopTab) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAutoRefresh: (Boolean, Int) -> Unit,
    onSetLocalHistory: (Boolean, Int) -> Unit,
    onSetMinimizeToTrayOnClose: (Boolean) -> Unit,
    onSetEfficiencyModePolicy: (EfficiencyModePolicy) -> Unit,
    canHideToTray: Boolean,
    onHideToTray: () -> Unit,
    onSetShowAllDevices: (Boolean) -> Unit,
    onSetMockMode: (Boolean) -> Unit,
    onLogout: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    Column(
        modifier = Modifier
            .width(236.dp)
            .fillMaxHeight()
            .background(colors.sidebarSurface)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "米家空调监测",
                        style = Fluent2Theme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    FluentBadge(
                        text = if (state.prefs.mockMode) "Mock" else "直连",
                        tone = if (state.prefs.mockMode) BadgeTone.WARNING else BadgeTone.SUCCESS,
                    )
                }
                Text(
                    text = state.session?.let { "账号 ${it.userId} (cn)" } ?: "Fluent 2 Desktop",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
            }

            FluentHomeDropdown(
                homes = state.homes,
                selectedHomeId = state.prefs.selectedHomeId,
                totalDeviceCount = state.allDevices.size,
                onSelectHome = onSelectHome,
            )

            HorizontalDivider(color = colors.strokeSubtle)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DesktopTab.entries.forEach { tab ->
                    val selected = tab == state.activeTab
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Fluent2Theme.shapes.control)
                            .background(if (selected) colors.brandTint else colors.sidebarSurface)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 10.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(16.dp)
                                .clip(Fluent2Theme.shapes.pill)
                                .background(if (selected) colors.brandPrimary else colors.sidebarSurface),
                        )
                        Text(
                            text = tab.badgeIcon,
                            style = Fluent2Theme.typography.bodyStrong,
                            color = if (selected) colors.brandPrimary else colors.textSecondary,
                        )
                        Text(
                            text = tab.label,
                            style = Fluent2Theme.typography.bodyStrong,
                            color = if (selected) colors.brandPrimary else colors.textPrimary,
                        )
                    }
                }
            }
        }

        // Bottom Settings Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HorizontalDivider(color = colors.strokeSubtle)

            // Theme Mode Switcher
            Text("外观主题", style = Fluent2Theme.typography.caption, color = colors.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = state.prefs.themeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(Fluent2Theme.shapes.control)
                            .background(if (selected) colors.brandTint else colors.cardSurface)
                            .border(1.dp, if (selected) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.control)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSetThemeMode(mode) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            style = Fluent2Theme.typography.caption,
                            color = if (selected) colors.brandPrimary else colors.textPrimary,
                        )
                    }
                }
            }

            // Auto Refresh Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自动刷新", style = Fluent2Theme.typography.caption, color = colors.textPrimary)
                    Text("≥ 15s", style = Fluent2Theme.typography.caption, color = colors.textTertiary)
                }
                FluentSwitch(
                    checked = state.prefs.autoRefreshEnabled,
                    onCheckedChange = { onSetAutoRefresh(it, state.prefs.autoRefreshIntervalSec) },
                )
            }
            if (state.prefs.autoRefreshEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(15, 30, 60).forEach { sec ->
                        val selected = state.prefs.autoRefreshIntervalSec == sec
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(Fluent2Theme.shapes.control)
                                .background(if (selected) colors.brandTint else colors.cardSurface)
                                .border(1.dp, if (selected) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.control)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onSetAutoRefresh(true, sec) }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${sec}s", style = Fluent2Theme.typography.caption, color = if (selected) colors.brandPrimary else colors.textPrimary)
                        }
                    }
                }
            }

            // Local 7-Day Trend History Recorder Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("本地趋势记录", style = Fluent2Theme.typography.caption, color = colors.textPrimary)
                    Text(
                        text = if (state.prefs.localHistoryEnabled) "记录中 · 留存7天" else "关闭仅看实时",
                        style = Fluent2Theme.typography.caption,
                        color = if (state.prefs.localHistoryEnabled) colors.brandPrimary else colors.textTertiary,
                    )
                }
                FluentSwitch(
                    checked = state.prefs.localHistoryEnabled,
                    onCheckedChange = { onSetLocalHistory(it, state.prefs.localHistoryIntervalSec) },
                )
            }
            if (state.prefs.localHistoryEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(15, 30, 60).forEach { sec ->
                        val selected = state.prefs.localHistoryIntervalSec == sec
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(Fluent2Theme.shapes.control)
                                .background(if (selected) colors.brandTint else colors.cardSurface)
                                .border(1.dp, if (selected) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.control)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onSetLocalHistory(true, sec) }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${sec}s", style = Fluent2Theme.typography.caption, color = if (selected) colors.brandPrimary else colors.textPrimary)
                        }
                    }
                }
            }

            // System Tray Background Mode Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("后台托盘运行", style = Fluent2Theme.typography.caption, color = colors.textPrimary)
                    Text(
                        text = if (state.prefs.minimizeToTrayOnClose) "点关闭隐藏至托盘" else "点关闭直接退出",
                        style = Fluent2Theme.typography.caption,
                        color = if (state.prefs.minimizeToTrayOnClose) colors.brandPrimary else colors.textTertiary,
                    )
                }
                FluentSwitch(
                    checked = state.prefs.minimizeToTrayOnClose,
                    onCheckedChange = onSetMinimizeToTrayOnClose,
                )
            }
            if (canHideToTray) {
                FluentSecondaryButton(
                    text = "立即隐藏到托盘",
                    onClick = onHideToTray,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Windows Efficiency Mode (EcoQoS) Selector
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("效率模式 (EcoQoS)", style = Fluent2Theme.typography.caption, color = colors.textPrimary)
                Text(
                    text = when {
                        state.isEfficiencyModeActive -> "当前已生效 · 降频节能"
                        state.prefs.efficiencyModePolicy == EfficiencyModePolicy.BACKGROUND_ONLY -> "隐藏到托盘后自动启用"
                        state.prefs.efficiencyModePolicy == EfficiencyModePolicy.ALWAYS -> "前台与后台均启用节能"
                        else -> "已关闭，保持常规调度"
                    },
                    style = Fluent2Theme.typography.caption,
                    color = if (state.isEfficiencyModeActive) colors.brandPrimary else colors.textTertiary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EfficiencyModePolicy.entries.forEach { policy ->
                    val selected = state.prefs.efficiencyModePolicy == policy
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(Fluent2Theme.shapes.control)
                            .background(if (selected) colors.brandTint else colors.cardSurface)
                            .border(1.dp, if (selected) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.control)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSetEfficiencyModePolicy(policy) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = policy.label,
                            style = Fluent2Theme.typography.caption,
                            color = if (selected) colors.brandPrimary else colors.textPrimary,
                        )
                    }
                }
            }

            // Show All Devices + Mock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("显示全部设备", style = Fluent2Theme.typography.caption, color = colors.textPrimary)
                FluentSwitch(
                    checked = state.prefs.showAllDevices,
                    onCheckedChange = onSetShowAllDevices,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Mock 模式", style = Fluent2Theme.typography.caption, color = colors.textPrimary)
                FluentSwitch(
                    checked = state.prefs.mockMode,
                    onCheckedChange = onSetMockMode,
                )
            }

            FluentSecondaryButton(
                text = if (state.session != null) "退出并清除凭证" else "退出 Mock 扫码",
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
