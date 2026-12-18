package com.mijia.acmonitor.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.crypto.AppPreferences
import com.mijia.acmonitor.data.crypto.ThemeMode
import com.mijia.acmonitor.data.mijia.AcHealthStatus
import com.mijia.acmonitor.data.mijia.AcHistoryBundle
import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.DiagnosticLevel
import com.mijia.acmonitor.data.mijia.HistoryPoint
import com.mijia.acmonitor.data.mijia.HistoryTimeRange
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsCalculator
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsResult
import com.mijia.acmonitor.data.mijia.MockMijiaRepository
import com.mijia.acmonitor.data.mijia.PropHistoryMetric
import com.mijia.acmonitor.ui.theme.BadgeTone
import com.mijia.acmonitor.ui.theme.Fluent2Theme
import com.mijia.acmonitor.ui.theme.FluentBadge
import com.mijia.acmonitor.ui.theme.FluentCard
import com.mijia.acmonitor.ui.theme.FluentDevicePillBar
import com.mijia.acmonitor.ui.theme.FluentHomeDropdown
import com.mijia.acmonitor.ui.theme.FluentInfoTile
import com.mijia.acmonitor.ui.theme.FluentPrimaryButton
import com.mijia.acmonitor.ui.theme.FluentSecondaryButton
import com.mijia.acmonitor.ui.theme.FluentSectionLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    preferences: AppPreferences,
    onSelectHome: (String) -> Unit,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelectHistoryRange: (HistoryTimeRange) -> Unit,
    onSelectHistoryMetric: (PropHistoryMetric) -> Unit,
    onLoadHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val pullState = rememberPullToRefreshState()
    val isRefreshing = uiState.isLoadingDevices || uiState.isRefreshingSnapshot

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground),
    ) {
        // Top Header: Home selector + Mock badge + Manual Refresh + Settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                FluentHomeDropdown(
                    homes = uiState.homes,
                    selectedHomeId = uiState.selectedHomeId,
                    totalDeviceCount = uiState.allDevices.size,
                    onSelectHome = onSelectHome,
                )
                if (preferences.mockMode) {
                    FluentBadge(text = "Mock", tone = BadgeTone.WARNING)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (preferences.autoRefreshEnabled) {
                    FluentBadge(
                        text = "${preferences.autoRefreshIntervalSec}s",
                        tone = BadgeTone.BRAND,
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.brandPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "手动刷新",
                            tint = colors.textPrimary,
                        )
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "设置与账号",
                        tint = colors.textPrimary,
                    )
                }
            }
        }

        // AC Device Switcher
        if (uiState.visibleDevices.isNotEmpty()) {
            FluentDevicePillBar(
                devices = uiState.visibleDevices,
                selectedDid = uiState.selectedDeviceDid,
                onSelectDevice = onSelectDevice,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(10.dp))
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    color = colors.brandPrimary,
                    containerColor = colors.elevatedSurface,
                )
            },
            modifier = Modifier.weight(1f),
        ) {
            DashboardBody(
                uiState = uiState,
                onRefresh = onRefresh,
                onSelectHistoryRange = onSelectHistoryRange,
                onSelectHistoryMetric = onSelectHistoryMetric,
                onLoadHistory = onLoadHistory,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

@Composable
private fun DashboardBody(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onSelectHistoryRange: (HistoryTimeRange) -> Unit,
    onSelectHistoryMetric: (PropHistoryMetric) -> Unit,
    onLoadHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val snapshot = uiState.snapshot

    if (!uiState.errorMessage.isNullOrBlank() && snapshot == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            FluentCard(modifier = Modifier.fillMaxWidth()) {
                FluentBadge(text = "拉取失败", tone = BadgeTone.DANGER)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = uiState.errorMessage,
                    style = Fluent2Theme.typography.body,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                FluentPrimaryButton(
                    text = "重试",
                    onClick = onRefresh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }

    if (uiState.visibleDevices.isEmpty() && !uiState.isLoadingDevices) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            FluentCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "当前家庭下未检测到空调设备",
                    style = Fluent2Theme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "你可以切换顶部「全部家庭」，或在右上角设置中开启「显示账号下全部设备」。",
                    style = Fluent2Theme.typography.body,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                FluentPrimaryButton(
                    text = "打开设置",
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }

    if (snapshot == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(color = colors.brandPrimary)
                Text(
                    text = "正在读取空调底层数据...",
                    style = Fluent2Theme.typography.body,
                    color = colors.textSecondary,
                )
            }
        }
        return
    }

    val activeHistory = uiState.historyBundle?.takeIf { it.did == snapshot.device.did }
    val diagnostics = remember(snapshot) { HvacDiagnosticsCalculator.analyze(snapshot) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!uiState.errorMessage.isNullOrBlank()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Fluent2Theme.shapes.control)
                        .background(colors.dangerBackground)
                        .padding(12.dp),
                ) {
                    Text(
                        text = uiState.errorMessage,
                        style = Fluent2Theme.typography.caption,
                        color = colors.dangerText,
                    )
                }
            }
        }

        // 1. Hero Temperature Card
        item {
            TemperatureHeroCard(snapshot = snapshot, diagnostics = diagnostics)
        }

        // 2. Hidden Hardware Sensors Card (moved right under Hero Temp Card; temperature fields first)
        if (hasHardwareSensors(snapshot) || diagnostics.effectiveDewPointTemp != null) {
            item {
                HardwareSensorsCard(snapshot = snapshot, diagnostics = diagnostics)
            }
        }

        // 3. Visual HVAC Diagnostics Card
        item {
            HvacDiagnosticsCard(snapshot = snapshot, diagnostics = diagnostics)
        }

        // 4. Running State Card
        item {
            RunningStateCard(snapshot = snapshot)
        }

        // 5. Bento 2-column Row: Energy & Health
        item {
            EnergyAndHealthRow(snapshot = snapshot, history = activeHistory)
        }

        // 6. Selectable Cloud History Card
        item {
            AcHistorySectionCard(
                range = uiState.historyRange,
                metric = uiState.selectedHistoryMetric,
                history = activeHistory,
                isLoading = uiState.isLoadingHistory,
                error = uiState.historyError,
                onSelectRange = onSelectHistoryRange,
                onSelectMetric = onSelectHistoryMetric,
                onLoadHistory = onLoadHistory,
            )
        }

        // 6. Device metadata & Last Updated footer
        item {
            SnapshotFooter(snapshot = snapshot)
        }
    }
}

@Composable
private fun TemperatureHeroCard(
    snapshot: AirConditionerSnapshot,
    diagnostics: HvacDiagnosticsResult,
) {
    val colors = Fluent2Theme.colors
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snapshot.device.name,
                    style = Fluent2Theme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = buildString {
                    if (snapshot.device.homeName.isNotBlank()) append(snapshot.device.homeName)
                    if (snapshot.device.roomName.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(snapshot.device.roomName)
                    }
                    if (isNotEmpty()) append(" · ")
                    append(snapshot.device.model)
                }
                Text(
                    text = subtitle,
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val powerTone = when (snapshot.isOn) {
                true -> BadgeTone.SUCCESS
                false -> BadgeTone.NEUTRAL
                null -> BadgeTone.WARNING
            }
            val powerText = when (snapshot.isOn) {
                true -> "运行中"
                false -> "已关机"
                null -> "状态未知"
            }
            FluentBadge(
                text = powerText,
                tone = powerTone,
                dotColor = when (snapshot.isOn) {
                    true -> colors.successText
                    false -> colors.textTertiary
                    null -> colors.warningText
                },
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.subtleSurface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "设定温度",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
                Text(
                    text = formatTemp(snapshot.targetTemperature),
                    style = Fluent2Theme.typography.displayNumeric,
                    color = colors.textPrimary,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.brandTint)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "内机实测环境温度",
                    style = Fluent2Theme.typography.caption,
                    color = colors.brandPrimary,
                )
                Text(
                    text = formatTemp(snapshot.indoorTemperature),
                    style = Fluent2Theme.typography.displayNumeric,
                    color = colors.brandPrimary,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val delta = snapshot.temperatureDelta
            val deltaText = if (delta != null) {
                val sign = if (delta >= 0) "+" else "-"
                "温差 Δ $sign${String.format(Locale.US, "%.1f", abs(delta))}°C"
            } else {
                "温差 Δ 无数据"
            }
            val deltaTone = when {
                delta == null -> BadgeTone.NEUTRAL
                abs(delta) <= 1.5 -> BadgeTone.SUCCESS
                else -> BadgeTone.BRAND
            }
            FluentBadge(text = deltaText, tone = deltaTone)

            snapshot.relativeHumidity?.let { hum ->
                FluentBadge(text = "湿度 ${hum.toInt()}%", tone = BadgeTone.NEUTRAL)
            }

            diagnostics.effectiveDewPointTemp?.let { dew ->
                val suffix = if (diagnostics.dewPointIsCalculated) " (算)" else ""
                FluentBadge(text = "露点 ${formatOneDecimal(dew)}°C$suffix", tone = BadgeTone.NEUTRAL)
            }

            snapshot.modeText?.let { mode ->
                FluentBadge(text = mode, tone = BadgeTone.NEUTRAL)
            }
        }
    }
}

@Composable
private fun RunningStateCard(snapshot: AirConditionerSnapshot) {
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        FluentSectionLabel(title = "运行状态")
        Spacer(Modifier.height(12.dp))

        val switchText = when (snapshot.isOn) {
            true -> "开启"
            false -> "关闭"
            null -> "该机型不支持"
        }
        val modeText = snapshot.modeText ?: "该机型不支持"
        val fanText = buildString {
            append(snapshot.fanLevelText ?: "该机型不支持")
            snapshot.fanPercent?.let { append(" · $it%") }
        }
        val swingText = buildSwingText(snapshot.verticalSwing, snapshot.horizontalSwing)
        val heaterText = when {
            snapshot.heaterOn == true && snapshot.realHeaterOn == false -> "开启 (实际未工作)"
            snapshot.heaterOn == true && snapshot.realHeaterOn == true -> "开启 (工作中)"
            snapshot.heaterOn == true -> "开启"
            snapshot.heaterOn == false -> "关闭"
            else -> "该机型不支持"
        }
        val ecoText = when (snapshot.ecoOn) {
            true -> "开启"
            false -> "关闭"
            null -> "该机型不支持"
        }

        val colors = Fluent2Theme.colors
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FluentInfoTile(
                    label = "电源状态",
                    value = switchText,
                    valueColor = if (snapshot.isOn == true) colors.successText else colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                FluentInfoTile(
                    label = "运行模式",
                    value = modeText,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FluentInfoTile(
                    label = "风速档位",
                    value = fanText,
                    modifier = Modifier.weight(1f),
                )
                FluentInfoTile(
                    label = "扫风",
                    value = swingText,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FluentInfoTile(
                    label = "电辅热",
                    value = heaterText,
                    valueColor = if (snapshot.realHeaterOn == true || snapshot.heaterOn == true) {
                        colors.warningText
                    } else {
                        colors.textPrimary
                    },
                    modifier = Modifier.weight(1f),
                )
                FluentInfoTile(
                    label = "节能模式 (ECO)",
                    value = ecoText,
                    valueColor = if (snapshot.ecoOn == true) colors.successText else colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun EnergyAndHealthRow(
    snapshot: AirConditionerSnapshot,
    history: AcHistoryBundle?,
) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Energy Card
        FluentCard(modifier = Modifier.weight(1f)) {
            FluentSectionLabel(title = "能耗监测")
            Spacer(Modifier.height(10.dp))

            Text(
                text = if (snapshot.powerWatts != null) "实时功率" else "外机估算功率",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            val estVa = snapshot.estimatedOutdoorPowerVa
            when {
                snapshot.powerWatts != null -> {
                    Text(
                        text = "${formatOneDecimal(snapshot.powerWatts)} W",
                        style = Fluent2Theme.typography.metricLarge,
                        color = colors.textPrimary,
                    )
                }
                estVa != null -> {
                    Text(
                        text = "≈ ${estVa.toInt()} VA",
                        style = Fluent2Theme.typography.metricLarge,
                        color = colors.brandPrimary,
                    )
                    Text(
                        text = "外机 ${snapshot.outdoorVoltage?.toInt()}V · ${formatOneDecimal(snapshot.outdoorCurrent ?: 0.0)}A",
                        style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                        color = colors.textSecondary,
                    )
                }
                else -> {
                    Text(
                        text = "该机型不支持",
                        style = Fluent2Theme.typography.bodyStrong,
                        color = colors.textTertiary,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            val latestCloudDayKwh = history?.dailyEnergyKwh?.lastOrNull()?.value
            Text(
                text = if (snapshot.energyKwh != null) "累计电量" else "云端今日电量",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            when {
                snapshot.energyKwh != null -> {
                    Text(
                        text = "${String.format(Locale.US, "%.2f", snapshot.energyKwh)} kWh",
                        style = Fluent2Theme.typography.metricMedium,
                        color = colors.textPrimary,
                    )
                }
                latestCloudDayKwh != null -> {
                    Text(
                        text = "${String.format(Locale.US, "%.2f", latestCloudDayKwh)} kWh",
                        style = Fluent2Theme.typography.metricMedium,
                        color = colors.textPrimary,
                    )
                }
                else -> {
                    Text(
                        text = "该机型不支持",
                        style = Fluent2Theme.typography.bodyStrong,
                        color = colors.textTertiary,
                    )
                }
            }
        }

        // Health Card
        FluentCard(modifier = Modifier.weight(1f)) {
            FluentSectionLabel(title = "健康与保护")
            Spacer(Modifier.height(10.dp))

            val (badgeText, badgeTone) = when (snapshot.healthStatus) {
                AcHealthStatus.NORMAL -> "设备正常" to BadgeTone.SUCCESS
                AcHealthStatus.WARNING -> "设备离线" to BadgeTone.WARNING
                AcHealthStatus.FAULT -> "故障码 ${snapshot.faultCode ?: ""}" to BadgeTone.DANGER
                AcHealthStatus.UNKNOWN -> "未知状态" to BadgeTone.NEUTRAL
            }
            FluentBadge(text = badgeText, tone = badgeTone)

            Spacer(Modifier.height(10.dp))

            Text(
                text = "故障码 / 保护标志",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            Text(
                text = buildString {
                    append(snapshot.faultDescription ?: "无")
                    snapshot.protectionFlagText?.let { append(" · $it") }
                },
                style = Fluent2Theme.typography.metricMedium,
                color = when (snapshot.healthStatus) {
                    AcHealthStatus.FAULT -> colors.dangerText
                    AcHealthStatus.NORMAL -> colors.successText
                    else -> colors.textTertiary
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = if (snapshot.frostDefrostHint != null) "四通阀 / 化霜" else "累计运行",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            Text(
                text = snapshot.frostDefrostHint
                    ?: snapshot.runningDurationHours?.let { "${formatOneDecimal(it)} h" }
                    ?: if (snapshot.device.isOnline) "云端在线" else "离线",
                style = Fluent2Theme.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HardwareSensorsCard(
    snapshot: AirConditionerSnapshot,
    diagnostics: HvacDiagnosticsResult,
) {
    val colors = Fluent2Theme.colors
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        FluentSectionLabel(
            title = "底层硬件传感",
            trailing = "温度优先 · MIoT machine-state",
        )
        Spacer(Modifier.height(12.dp))

        // Temperature-related sensors placed FIRST for immediate scanning
        val items = buildList {
            snapshot.indoorPipeTemp?.let { add("室内盘管温度" to "${formatOneDecimal(it)} °C") }
            snapshot.indoorCoilDeltaTemp?.let { delta ->
                val sign = if (delta >= 0) "+" else "-"
                add("室内盘管温差" to "$sign${formatOneDecimal(abs(delta))} °C")
            }
            snapshot.outdoorTemp?.let { add("室外环境温度" to "${formatOneDecimal(it)} °C") }
            snapshot.outdoorPipeTemp?.let { add("外机盘管温度" to "${formatOneDecimal(it)} °C") }
            snapshot.outdoorExhaustTemp?.let { add("外机排气温度" to "${formatOneDecimal(it)} °C") }
            diagnostics.effectiveDewPointTemp?.let { dew ->
                val tag = if (diagnostics.dewPointIsCalculated) " (计算)" else ""
                add("露点温度$tag" to "${formatOneDecimal(dew)} °C")
            }
            snapshot.moduleTemp?.let { add("电控模块温度" to "${formatOneDecimal(it)} °C") }

            // Mechanical & electrical sensors follow
            snapshot.compressorFrequency?.let { add("压缩机频率" to "${formatOneDecimal(it)} Hz") }
            snapshot.expansionValve?.let { pulses ->
                val pctStr = diagnostics.eevPercent?.let { " (${it.toInt()}%)" }.orEmpty()
                add("电子膨胀阀开度" to "$pulses P$pctStr")
            }
            snapshot.indoorFanSpeedRpm?.let { add("内机风机转速" to "$it RPM") }
            snapshot.realIndoorFanLevel?.let { add("内机实际风档" to it) }
            snapshot.outdoorFanLevel?.let { add("外机风扇档位" to it) }
            snapshot.fourWayValveOn?.let { add("四通阀开关" to if (it) "开启" else "关闭") }
            if (snapshot.outdoorVoltage != null && snapshot.outdoorCurrent != null) {
                add("外机电压 / 电流" to "${snapshot.outdoorVoltage.toInt()} V / ${formatOneDecimal(snapshot.outdoorCurrent)} A")
            }
            snapshot.runningDurationHours?.let { add("累计运行时长" to "${formatOneDecimal(it)} h") }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val firstColor = if (pair[0].first == "室内盘管温差") colors.brandPrimary else colors.textPrimary
                    FluentInfoTile(
                        label = pair[0].first,
                        value = pair[0].second,
                        valueColor = firstColor,
                        modifier = Modifier.weight(1f),
                    )
                    if (pair.size > 1) {
                        val secondColor = if (pair[1].first == "室内盘管温差") colors.brandPrimary else colors.textPrimary
                        FluentInfoTile(
                            label = pair[1].first,
                            value = pair[1].second,
                            valueColor = secondColor,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HvacDiagnosticsCard(
    snapshot: AirConditionerSnapshot,
    diagnostics: HvacDiagnosticsResult,
) {
    val colors = Fluent2Theme.colors
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "暖通工况诊断",
                    style = Fluent2Theme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = diagnostics.regime.detail,
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
            }
            FluentBadge(
                text = diagnostics.regime.title,
                tone = diagnosticLevelToBadgeTone(diagnostics.regime.level),
            )
        }

        if (diagnostics.coolingFreezeWarning) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.dangerBackground)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "防冻结预警：制冷运行时室内盘管温度低于 2°C，请检查滤网是否脏堵",
                    style = Fluent2Theme.typography.caption,
                    color = colors.dangerText,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Visual Gauge Bars
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val eevPct = diagnostics.eevPercent
            if (snapshot.expansionValve != null && eevPct != null) {
                DiagnosticGaugeBar(
                    title = "电子膨胀阀开度",
                    valueText = "${snapshot.expansionValve} P / 480 P (${String.format(Locale.US, "%.0f", eevPct)}%)",
                    statusText = diagnostics.eevStageLabel ?: "",
                    fraction = (eevPct / 100.0).toFloat(),
                    barColor = colors.brandPrimary,
                    level = DiagnosticLevel.INFO,
                )
            }

            val frostDelta = diagnostics.outdoorFrostDelta
            if (frostDelta != null) {
                val frac = (abs(frostDelta) / 15.0).toFloat().coerceIn(0.05f, 1f)
                val sign = if (frostDelta >= 0) "+" else "-"
                DiagnosticGaugeBar(
                    title = "外机结霜温差 (环温 − 外盘)",
                    valueText = "$sign${formatOneDecimal(abs(frostDelta))} °C",
                    statusText = diagnostics.frostRiskLabel ?: "",
                    fraction = frac,
                    barColor = diagnosticLevelColor(diagnostics.frostLevel),
                    level = diagnostics.frostLevel,
                )
            }

            val superheat = diagnostics.exhaustSuperheatDelta
            if (superheat != null) {
                val frac = (superheat / 60.0).toFloat().coerceIn(0.05f, 1f)
                DiagnosticGaugeBar(
                    title = "排气过热趋势 (排气 − 冷凝)",
                    valueText = "${formatOneDecimal(superheat)} °C",
                    statusText = diagnostics.exhaustSuperheatLabel ?: "",
                    fraction = frac,
                    barColor = diagnosticLevelColor(diagnostics.exhaustLevel),
                    level = diagnostics.exhaustLevel,
                    healthyRangeStart = 12f / 60f,
                    healthyRangeEnd = 38f / 60f,
                )
            }

            val ipmRise = diagnostics.ipmTempRise
            if (ipmRise != null) {
                val frac = (ipmRise / 70.0).toFloat().coerceIn(0.05f, 1f)
                DiagnosticGaugeBar(
                    title = "IPM 电控模块温升 (模块 − 环温)",
                    valueText = "+${formatOneDecimal(ipmRise)} °C (模块 ${formatOneDecimal(snapshot.moduleTemp ?: 0.0)}°C)",
                    statusText = diagnostics.ipmStatusLabel ?: "",
                    fraction = frac,
                    barColor = diagnosticLevelColor(diagnostics.ipmLevel),
                    level = diagnostics.ipmLevel,
                )
            }
        }

        // Derived Efficiency & Cost Tiles
        val derivedTiles = buildList {
            diagnostics.estimatedActiveWatts?.let { watts ->
                val heaterTag = if (snapshot.realHeaterOn == true) " +辅热" else ""
                val prefix = if (snapshot.powerWatts == null) "≈ " else ""
                add("估算实时有功" to "$prefix${watts.toInt()} W$heaterTag")
            }
            diagnostics.estimatedHourlyCostYuan?.let { yuan ->
                add("预估电费 (0.55元/度)" to "≈ ${String.format(Locale.US, "%.2f", yuan)} 元/时")
            }
            diagnostics.historicalAvgKw?.let { avgKw ->
                add("历史平均功耗" to "${String.format(Locale.US, "%.2f", avgKw)} kW")
            }
            diagnostics.effectiveDewPointTemp?.let { dew ->
                val source = if (diagnostics.dewPointIsCalculated) "Magnus 公式" else "传感器原生"
                add("露点温度 ($source)" to "${formatOneDecimal(dew)} °C")
            }
        }
        if (derivedTiles.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                derivedTiles.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FluentInfoTile(
                            label = pair[0].first,
                            value = pair[0].second,
                            modifier = Modifier.weight(1f),
                        )
                        if (pair.size > 1) {
                            FluentInfoTile(
                                label = pair[1].first,
                                value = pair[1].second,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticGaugeBar(
    title: String,
    valueText: String,
    statusText: String,
    fraction: Float,
    barColor: Color,
    level: DiagnosticLevel,
    healthyRangeStart: Float? = null,
    healthyRangeEnd: Float? = null,
) {
    val colors = Fluent2Theme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = valueText,
                style = Fluent2Theme.typography.metricMedium,
                color = colors.textPrimary,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(Fluent2Theme.shapes.pill)
                .background(colors.strokeSubtle),
        ) {
            if (healthyRangeStart != null && healthyRangeEnd != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val startX = size.width * healthyRangeStart.coerceIn(0f, 1f)
                    val endX = size.width * healthyRangeEnd.coerceIn(0f, 1f)
                    drawRect(
                        color = colors.successBackground,
                        topLeft = Offset(startX, 0f),
                        size = Size((endX - startX).coerceAtLeast(2f), size.height),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.04f, 1f))
                    .fillMaxHeight()
                    .clip(Fluent2Theme.shapes.pill)
                    .background(barColor),
            )
        }

        if (statusText.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FluentBadge(
                    text = statusText,
                    tone = diagnosticLevelToBadgeTone(level),
                )
            }
        }
    }
}

@Composable
private fun diagnosticLevelColor(level: DiagnosticLevel): Color {
    val colors = Fluent2Theme.colors
    return when (level) {
        DiagnosticLevel.GOOD -> colors.successText
        DiagnosticLevel.INFO -> colors.brandPrimary
        DiagnosticLevel.WARNING -> colors.warningText
        DiagnosticLevel.DANGER -> colors.dangerText
    }
}

private fun diagnosticLevelToBadgeTone(level: DiagnosticLevel): BadgeTone {
    return when (level) {
        DiagnosticLevel.GOOD -> BadgeTone.SUCCESS
        DiagnosticLevel.INFO -> BadgeTone.BRAND
        DiagnosticLevel.WARNING -> BadgeTone.WARNING
        DiagnosticLevel.DANGER -> BadgeTone.DANGER
    }
}

@Composable
private fun AcHistorySectionCard(
    range: HistoryTimeRange,
    metric: PropHistoryMetric,
    history: AcHistoryBundle?,
    isLoading: Boolean,
    error: String?,
    onSelectRange: (HistoryTimeRange) -> Unit,
    onSelectMetric: (PropHistoryMetric) -> Unit,
    onLoadHistory: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "云端历史记录",
                    style = Fluent2Theme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = "按需拉取电量、室温与底层变动日志",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
            }
            FluentSecondaryButton(
                text = if (isLoading) "加载中..." else if (history == null) "加载历史" else "刷新",
                onClick = onLoadHistory,
                enabled = !isLoading,
            )
        }

        Spacer(Modifier.height(12.dp))

        // Selectable Time Range Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HistoryTimeRange.entries.forEach { item ->
                val selected = item == range
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.pill)
                        .background(if (selected) colors.brandTint else colors.subtleSurface)
                        .border(
                            1.dp,
                            if (selected) colors.brandPrimary else colors.strokeDefault,
                            Fluent2Theme.shapes.pill,
                        )
                        .clickable { onSelectRange(item) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = item.label,
                        style = Fluent2Theme.typography.caption,
                        color = if (selected) colors.brandPrimary else colors.textPrimary,
                    )
                }
            }
        }

        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = error,
                style = Fluent2Theme.typography.caption,
                color = colors.dangerText,
            )
        }

        if (isLoading && history == null) {
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.brandPrimary)
                Text(
                    text = "正在查询云端统计与属性历史...",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
            }
            return@FluentCard
        }

        if (history == null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "点击「加载历史」或任一时间范围，即可查询该空调在小米云端的每日用电、每小时室温与底层运行记录。",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            return@FluentCard
        }

        // 1) Daily Energy Bar Chart
        Spacer(Modifier.height(14.dp))
        val dayPoints = history.dailyEnergyKwh.filter { it.value != null }
        val totalKwh = dayPoints.sumOf { it.value ?: 0.0 }
        FluentSectionLabel(
            title = "每日用电量 (${history.range.label})",
            trailing = if (dayPoints.isNotEmpty()) "合计 ${String.format(Locale.US, "%.2f", totalKwh)} kWh" else "无云端电量统计",
        )
        if (dayPoints.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            DailyEnergyBarChart(points = dayPoints, barColor = colors.brandPrimary, trackColor = colors.subtleSurface)
            Spacer(Modifier.height(4.dp))
            val firstDay = formatShortDate(dayPoints.first().timestampSec)
            val lastDay = formatShortDate(dayPoints.last().timestampSec)
            val latestVal = dayPoints.last().value ?: 0.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = firstDay, style = Fluent2Theme.typography.timestamp, color = colors.textTertiary)
                Text(
                    text = "最新一天 ${String.format(Locale.US, "%.2f", latestVal)} kWh ($lastDay)",
                    style = Fluent2Theme.typography.timestamp,
                    color = colors.textSecondary,
                )
            }
        }

        // 2) Hourly Temperature Line Chart
        Spacer(Modifier.height(14.dp))
        val tempPoints = history.hourlyIndoorTemp.filter { it.value != null }
        val minT = tempPoints.minOfOrNull { it.value ?: 0.0 }
        val maxT = tempPoints.maxOfOrNull { it.value ?: 0.0 }
        FluentSectionLabel(
            title = "每小时环境温度趋势",
            trailing = if (minT != null && maxT != null) {
                "最低 ${formatOneDecimal(minT)}°C · 最高 ${formatOneDecimal(maxT)}°C"
            } else {
                "无每小时温度统计"
            },
        )
        if (tempPoints.size >= 2) {
            Spacer(Modifier.height(8.dp))
            HourlyTempLineChart(points = tempPoints, lineColor = colors.successText, gridColor = colors.strokeSubtle)
        }

        // 3) Property Change Event Stream
        Spacer(Modifier.height(14.dp))
        FluentSectionLabel(
            title = "底层属性变动记录",
            trailing = "${history.propHistory.size} 条",
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PropHistoryMetric.entries.forEach { m ->
                val selected = m == metric
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.control)
                        .background(if (selected) colors.brandTint else colors.subtleSurface)
                        .border(
                            1.dp,
                            if (selected) colors.brandPrimary else colors.strokeSubtle,
                            Fluent2Theme.shapes.control,
                        )
                        .clickable { onSelectMetric(m) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = m.label,
                        style = Fluent2Theme.typography.caption,
                        color = if (selected) colors.brandPrimary else colors.textSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        if (history.propHistory.isEmpty()) {
            Text(
                text = "当前型号或该时段未上报「${metric.label} (${metric.key})」属性变动日志（部分机型如 m27 仅保存电量与室温统计）。",
                style = Fluent2Theme.typography.caption,
                color = colors.textTertiary,
            )
        } else {
            val dateTimeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                history.propHistory.reversed().take(12).forEach { pt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Fluent2Theme.shapes.control)
                            .background(colors.subtleSurface)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = dateTimeFmt.format(Date(pt.timestampSec * 1000L)),
                            style = Fluent2Theme.typography.timestamp,
                            color = colors.textSecondary,
                        )
                        val display = if (metric.unit.isNotBlank()) "${pt.rawText} ${metric.unit}" else pt.rawText
                        Text(
                            text = display,
                            style = Fluent2Theme.typography.metricMedium,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyEnergyBarChart(
    points: List<HistoryPoint>,
    barColor: Color,
    trackColor: Color,
) {
    val maxVal = (points.maxOfOrNull { it.value ?: 0.0 } ?: 1.0).coerceAtLeast(0.1)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(Fluent2Theme.shapes.control)
            .background(trackColor)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val count = points.size.coerceAtLeast(1)
            val gap = if (count > 16) 3.dp.toPx() else 6.dp.toPx()
            val totalGap = gap * (count - 1)
            val barWidth = ((size.width - totalGap) / count).coerceAtLeast(4f)
            points.forEachIndexed { idx, pt ->
                val v = (pt.value ?: 0.0).coerceAtLeast(0.0)
                val ratio = (v / maxVal).toFloat().coerceIn(0.04f, 1f)
                val h = size.height * ratio
                val x = idx * (barWidth + gap)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun HourlyTempLineChart(
    points: List<HistoryPoint>,
    lineColor: Color,
    gridColor: Color,
) {
    val vals = points.mapNotNull { it.value }
    val minV = vals.minOrNull() ?: 0.0
    val maxV = vals.maxOrNull() ?: 1.0
    val span = (maxV - minV).coerceAtLeast(0.5)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(Fluent2Theme.shapes.control)
            .background(gridColor.copy(alpha = 0.25f))
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = Path()
            val count = vals.size
            vals.forEachIndexed { idx, v ->
                val x = if (count <= 1) 0f else (idx.toFloat() / (count - 1)) * size.width
                val yNorm = ((v - minV) / span).toFloat().coerceIn(0f, 1f)
                val y = size.height - yNorm * size.height
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            // Last point dot
            if (vals.isNotEmpty()) {
                val lastNorm = ((vals.last() - minV) / span).toFloat().coerceIn(0f, 1f)
                drawCircle(
                    color = lineColor,
                    radius = 4.dp.toPx(),
                    center = Offset(size.width, size.height - lastNorm * size.height),
                )
            }
        }
    }
}

@Composable
private fun SnapshotFooter(snapshot: AirConditionerSnapshot) {
    val colors = Fluent2Theme.colors
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    val timeText = formatter.format(Date(snapshot.updatedAtMs))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "最后更新：$timeText",
            style = Fluent2Theme.typography.timestamp,
            color = colors.textTertiary,
        )
        Text(
            text = "可读属性 ${snapshot.allReadableProperties.size} 项",
            style = Fluent2Theme.typography.timestamp,
            color = colors.textTertiary,
        )
    }
}

private fun hasHardwareSensors(snapshot: AirConditionerSnapshot): Boolean {
    return snapshot.outdoorTemp != null ||
        snapshot.indoorPipeTemp != null ||
        snapshot.outdoorPipeTemp != null ||
        snapshot.outdoorExhaustTemp != null ||
        snapshot.compressorFrequency != null ||
        snapshot.expansionValve != null ||
        snapshot.moduleTemp != null ||
        snapshot.indoorFanSpeedRpm != null ||
        snapshot.dewPointTemp != null
}

private fun formatTemp(temp: Double?): String {
    return if (temp == null) "-- °C" else "${formatOneDecimal(temp)}°C"
}

private fun formatOneDecimal(value: Double): String {
    return String.format(Locale.US, "%.1f", value)
}

private fun formatShortDate(timestampSec: Long): String {
    val fmt = SimpleDateFormat("MM-dd", Locale.getDefault())
    return fmt.format(Date(timestampSec * 1000L))
}

private fun buildSwingText(vertical: Boolean?, horizontal: Boolean?): String {
    if (vertical == null && horizontal == null) return "该机型不支持"
    val parts = buildList {
        if (vertical != null) add(if (vertical) "上下开" else "上下关")
        if (horizontal != null) add(if (horizontal) "左右开" else "左右关")
    }
    return parts.joinToString(" · ")
}

@Preview(showBackground = true)
@Composable
private fun DashboardPreviewLight() {
    val mock = remember { MockMijiaRepository() }
    val (homes, devices) = remember { mock.loadHomesAndDevices() }
    val snap = remember { mock.loadSnapshot(devices.first()) }
    val hist = remember { mock.loadAcHistory(devices.first().did, HistoryTimeRange.LAST_7D, PropHistoryMetric.COMPRESSOR_FREQ) }
    Fluent2Theme(themeMode = ThemeMode.LIGHT) {
        DashboardScreen(
            uiState = DashboardUiState(
                homes = homes,
                allDevices = devices,
                visibleDevices = devices,
                selectedDeviceDid = devices.first().did,
                snapshot = snap,
                historyBundle = hist,
            ),
            preferences = AppPreferences(mockMode = true),
            onSelectHome = {},
            onSelectDevice = {},
            onRefresh = {},
            onSelectHistoryRange = {},
            onSelectHistoryMetric = {},
            onLoadHistory = {},
            onOpenSettings = {},
        )
    }
}
