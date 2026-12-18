package com.mijia.acmonitor.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mijia.acmonitor.AppContainer
import com.mijia.acmonitor.data.crypto.AppPreferences
import com.mijia.acmonitor.data.crypto.ThemeMode
import com.mijia.acmonitor.data.mijia.MijiaSession
import com.mijia.acmonitor.ui.dashboard.DashboardScreen
import com.mijia.acmonitor.ui.dashboard.DashboardViewModel
import com.mijia.acmonitor.ui.home.HomeMonitorScreen
import com.mijia.acmonitor.ui.home.HomeMonitorViewModel
import com.mijia.acmonitor.ui.inspector.RawInspectorScreen
import com.mijia.acmonitor.ui.login.LoginScreen
import com.mijia.acmonitor.ui.login.LoginViewModel
import com.mijia.acmonitor.ui.theme.BadgeTone
import com.mijia.acmonitor.ui.theme.Fluent2Theme
import com.mijia.acmonitor.ui.theme.FluentBadge
import com.mijia.acmonitor.ui.theme.FluentCard
import com.mijia.acmonitor.ui.theme.FluentSecondaryButton
import com.mijia.acmonitor.ui.theme.FluentSwitch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private enum class MainTab(val label: String, val icon: ImageVector) {
    DASHBOARD("空调看板", Icons.Default.Home),
    INSPECTOR("属性透视", Icons.AutoMirrored.Filled.List),
    HOME_MONITOR("全屋监测", Icons.Default.Info),
}

@Composable
fun MainApp(container: AppContainer) {
    val prefs by container.sessionStore.preferencesFlow.collectAsState(initial = AppPreferences())
    var session by remember { mutableStateOf<MijiaSession?>(null) }
    var sessionLoaded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        session = container.sessionStore.loadSession()
        sessionLoaded = true
    }

    Fluent2Theme(themeMode = prefs.themeMode) {
        val colors = Fluent2Theme.colors
        if (!sessionLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvasBackground),
            )
            return@Fluent2Theme
        }

        val showMainWorkspace = prefs.mockMode || session != null
        if (!showMainWorkspace) {
            val loginViewModel: LoginViewModel = viewModel(
                factory = LoginViewModel.Factory(
                    authRepository = container.authRepository,
                    sessionStore = container.sessionStore,
                ),
            )
            loginViewModel.onLoginSuccessCallback = { newSession ->
                session = newSession
            }
            val loginState by loginViewModel.uiState.collectAsState()
            val context = LocalContext.current

            LoginScreen(
                uiState = loginState,
                onEnsureStarted = { loginViewModel.ensureQrStarted() },
                onRefreshQr = { loginViewModel.refreshQr() },
                onSaveQrToGallery = { loginViewModel.saveQrToGallery(context) },
                onEnableMockMode = {
                    loginViewModel.cancelPolling()
                    scope.launch { container.sessionStore.setMockMode(true) }
                },
            )
        } else {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = DashboardViewModel.Factory(
                    deviceRepository = container.deviceRepository,
                    mockRepository = container.mockRepository,
                    sessionStore = container.sessionStore,
                ),
            )
            val homeMonitorViewModel: HomeMonitorViewModel = viewModel(
                factory = HomeMonitorViewModel.Factory(
                    deviceRepository = container.deviceRepository,
                    mockRepository = container.mockRepository,
                    sessionStore = container.sessionStore,
                ),
            )
            val dashboardState by dashboardViewModel.uiState.collectAsState()
            val homeMonitorState by homeMonitorViewModel.uiState.collectAsState()

            LaunchedEffect(session, prefs) {
                dashboardViewModel.syncContext(session, prefs)
            }

            LaunchedEffect(dashboardState.authExpired, homeMonitorState.authExpired) {
                if (dashboardState.authExpired || homeMonitorState.authExpired) {
                    session = null
                }
            }

            // Foreground-only auto-refresh (>= 15s), stops automatically when app leaves foreground.
            val lifecycleOwner = LocalLifecycleOwner.current
            var isResumed by remember { mutableStateOf(true) }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> isResumed = true
                        Lifecycle.Event.ON_PAUSE -> isResumed = false
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            LaunchedEffect(
                isResumed,
                prefs.autoRefreshEnabled,
                prefs.autoRefreshIntervalSec,
                dashboardState.selectedDeviceDid,
            ) {
                if (isResumed && prefs.autoRefreshEnabled && dashboardState.selectedDeviceDid != null) {
                    val waitMs = prefs.autoRefreshIntervalSec.coerceAtLeast(15) * 1000L
                    while (isActive) {
                        delay(waitMs)
                        dashboardViewModel.refreshSelectedSnapshot()
                    }
                }
            }

            AuthenticatedShell(
                session = session,
                prefs = prefs,
                dashboardViewModel = dashboardViewModel,
                homeMonitorViewModel = homeMonitorViewModel,
                onLogout = {
                    scope.launch {
                        container.sessionStore.clearSession()
                        container.sessionStore.setMockMode(false)
                        dashboardViewModel.resetStateOnLogout()
                        homeMonitorViewModel.reset()
                        session = null
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    session: MijiaSession?,
    prefs: AppPreferences,
    dashboardViewModel: DashboardViewModel,
    homeMonitorViewModel: HomeMonitorViewModel,
    onLogout: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val uiState by dashboardViewModel.uiState.collectAsState()
    val homeUiState by homeMonitorViewModel.uiState.collectAsState()
    var activeTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab, session, prefs.mockMode, uiState.allDevices, uiState.selectedHomeId) {
        if (activeTab == MainTab.HOME_MONITOR) {
            homeMonitorViewModel.syncContext(
                session = session,
                mockMode = prefs.mockMode,
                homes = uiState.homes,
                allDevices = uiState.allDevices,
                selectedHomeId = uiState.selectedHomeId,
            )
        }
    }

    Scaffold(
        containerColor = colors.canvasBackground,
        bottomBar = {
            FluentBottomBar(
                activeTab = activeTab,
                onSelectTab = { activeTab = it },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding),
        ) {
            when (activeTab) {
                MainTab.DASHBOARD -> DashboardScreen(
                    uiState = uiState,
                    preferences = prefs,
                    onSelectHome = dashboardViewModel::selectHome,
                    onSelectDevice = dashboardViewModel::selectDevice,
                    onRefresh = dashboardViewModel::refreshSelectedSnapshot,
                    onSelectHistoryRange = dashboardViewModel::selectHistoryRange,
                    onSelectHistoryMetric = dashboardViewModel::selectHistoryMetric,
                    onLoadHistory = dashboardViewModel::loadHistory,
                    onOpenSettings = { showSettingsSheet = true },
                )
                MainTab.INSPECTOR -> RawInspectorScreen(
                    uiState = uiState,
                    onSelectDevice = dashboardViewModel::selectDevice,
                    onRefresh = dashboardViewModel::refreshSelectedSnapshot,
                )
                MainTab.HOME_MONITOR -> HomeMonitorScreen(
                    uiState = homeUiState,
                    homes = uiState.homes,
                    allDevices = uiState.allDevices,
                    selectedHomeId = uiState.selectedHomeId,
                    mockMode = prefs.mockMode,
                    onSelectHome = dashboardViewModel::selectHome,
                    onSelectCategory = { cat ->
                        homeMonitorViewModel.selectCategory(
                            category = cat,
                            session = session,
                            mockMode = prefs.mockMode,
                            allDevices = uiState.allDevices,
                            selectedHomeId = uiState.selectedHomeId,
                        )
                    },
                    onRefresh = {
                        homeMonitorViewModel.refreshCurrentCategory(
                            session = session,
                            mockMode = prefs.mockMode,
                            allDevices = uiState.allDevices,
                            selectedHomeId = uiState.selectedHomeId,
                        )
                    },
                    onOpenSettings = { showSettingsSheet = true },
                )
            }
        }
    }

    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = colors.elevatedSurface,
        ) {
            SettingsSheetContent(
                session = session,
                prefs = prefs,
                onSetAutoRefresh = dashboardViewModel::setAutoRefresh,
                onSetShowAllDevices = dashboardViewModel::setShowAllDevices,
                onSetThemeMode = dashboardViewModel::setThemeMode,
                onSetMockMode = dashboardViewModel::setMockMode,
                onLogout = {
                    showSettingsSheet = false
                    onLogout()
                },
            )
        }
    }
}

@Composable
private fun FluentBottomBar(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
) {
    val colors = Fluent2Theme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardSurface)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.strokeDefault)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val bg = if (selected) colors.brandTint else colors.cardSurface
                val fg = if (selected) colors.brandPrimary else colors.textSecondary
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(Fluent2Theme.shapes.control)
                        .background(bg)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = fg,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = tab.label,
                        style = Fluent2Theme.typography.bodyStrong,
                        color = fg,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSheetContent(
    session: MijiaSession?,
    prefs: AppPreferences,
    onSetAutoRefresh: (Boolean, Int) -> Unit,
    onSetShowAllDevices: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetMockMode: (Boolean) -> Unit,
    onLogout: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "设置与账号管理",
                    style = Fluent2Theme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = if (session != null) {
                        "小米账号 ID: ${session.userId} (cn)"
                    } else {
                        "当前处于 Mock 预览模式"
                    },
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
            }
            FluentBadge(
                text = if (prefs.mockMode) "Mock" else "直连云端",
                tone = if (prefs.mockMode) BadgeTone.WARNING else BadgeTone.SUCCESS,
            )
        }

        // Theme selector
        FluentCard(backgroundColor = colors.subtleSurface) {
            Text(
                text = "外观主题 (Fluent 2)",
                style = Fluent2Theme.typography.bodyStrong,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val options = listOf(
                    ThemeMode.SYSTEM to "跟随系统",
                    ThemeMode.LIGHT to "浅色",
                    ThemeMode.DARK to "深色",
                )
                options.forEach { (mode, label) ->
                    val selected = prefs.themeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(Fluent2Theme.shapes.control)
                            .background(if (selected) colors.brandTint else colors.cardSurface)
                            .border(
                                1.dp,
                                if (selected) colors.brandPrimary else colors.strokeDefault,
                                Fluent2Theme.shapes.control,
                            )
                            .clickable { onSetThemeMode(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = Fluent2Theme.typography.bodyStrong,
                            color = if (selected) colors.brandPrimary else colors.textPrimary,
                        )
                    }
                }
            }
        }

        // Foreground auto refresh (>= 15s)
        FluentCard(backgroundColor = colors.subtleSurface) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "停留时自动刷新",
                        style = Fluent2Theme.typography.bodyStrong,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "仅在前台生效，退出即停（最低 15 秒防风控）",
                        style = Fluent2Theme.typography.caption,
                        color = colors.textSecondary,
                    )
                }
                FluentSwitch(
                    checked = prefs.autoRefreshEnabled,
                    onCheckedChange = { onSetAutoRefresh(it, prefs.autoRefreshIntervalSec) },
                )
            }
            if (prefs.autoRefreshEnabled) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(15, 30, 60).forEach { sec ->
                        val selected = prefs.autoRefreshIntervalSec == sec
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(Fluent2Theme.shapes.control)
                                .background(if (selected) colors.brandTint else colors.cardSurface)
                                .border(
                                    1.dp,
                                    if (selected) colors.brandPrimary else colors.strokeDefault,
                                    Fluent2Theme.shapes.control,
                                )
                                .clickable { onSetAutoRefresh(true, sec) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${sec}s",
                                style = Fluent2Theme.typography.bodyStrong,
                                color = if (selected) colors.brandPrimary else colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        // Device filter + Mock switch
        FluentCard(backgroundColor = colors.subtleSurface) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "显示账号下全部设备",
                        style = Fluent2Theme.typography.bodyStrong,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "若某冷门空调未被自动识别，可临时开启查看",
                        style = Fluent2Theme.typography.caption,
                        color = colors.textSecondary,
                    )
                }
                FluentSwitch(
                    checked = prefs.showAllDevices,
                    onCheckedChange = onSetShowAllDevices,
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = colors.strokeSubtle,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mock 预览模式",
                        style = Fluent2Theme.typography.bodyStrong,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "使用模拟多家庭与空调数据展示界面效果",
                        style = Fluent2Theme.typography.caption,
                        color = colors.textSecondary,
                    )
                }
                FluentSwitch(
                    checked = prefs.mockMode,
                    onCheckedChange = onSetMockMode,
                )
            }
        }

        FluentSecondaryButton(
            text = if (session != null) "重新登录 / 退出并清除凭证" else "退出 Mock 并扫码登录",
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
