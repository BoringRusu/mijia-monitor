package com.mijia.acmonitor.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.data.mijia.AcHealthStatus
import com.mijia.acmonitor.data.mijia.AcHistoryBundle
import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.DiagnosticLevel
import com.mijia.acmonitor.data.mijia.HistoryPoint
import com.mijia.acmonitor.data.mijia.HistoryTimeRange
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsCalculator
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsResult
import com.mijia.acmonitor.data.mijia.PropHistoryMetric
import com.mijia.acmonitor.desktop.DesktopUiState
import com.mijia.acmonitor.desktop.TelemetryRecordingState
import com.mijia.acmonitor.desktop.platform.LocalHistoryRange
import com.mijia.acmonitor.desktop.platform.LocalMetricKey
import com.mijia.acmonitor.desktop.ui.theme.BadgeTone
import com.mijia.acmonitor.desktop.ui.theme.Fluent2Theme
import com.mijia.acmonitor.desktop.ui.theme.FluentBadge
import com.mijia.acmonitor.desktop.ui.theme.FluentCard
import com.mijia.acmonitor.desktop.ui.theme.FluentDevicePillBar
import com.mijia.acmonitor.desktop.ui.theme.FluentInfoTile
import com.mijia.acmonitor.desktop.ui.theme.FluentPrimaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSecondaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSectionLabel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun DashboardView(
    state: DesktopUiState,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelectHistoryRange: (HistoryTimeRange) -> Unit,
    onSelectHistoryMetric: (PropHistoryMetric) -> Unit,
    onLoadHistory: () -> Unit,
    onToggleShowAllDevices: () -> Unit,
    onSetRecordingInterval: (Int) -> Unit,
    onSetRecordingStageTag: (String) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onOpenRecordingFolder: () -> Unit,
    onOpenMetricHistory: (LocalMetricKey) -> Unit,
    onCloseMetricHistory: () -> Unit,
    onSelectInspectedRange: (LocalHistoryRange) -> Unit,
    onEnableLocalHistory: () -> Unit,
    onClearLocalHistory: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val isRefreshing = state.isLoadingDevices || state.isRefreshingSnapshot
    val showTrendHint = state.prefs.localHistoryEnabled || state.localHistorySamples.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top Toolbar: Device pills + Refresh button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (state.visibleDevices.isNotEmpty()) {
                    FluentDevicePillBar(
                        devices = state.visibleDevices,
                        selectedDid = state.selectedDeviceDid,
                        onSelectDevice = onSelectDevice,
                        deviceStatuses = state.pillStatuses,
                    )
                } else {
                    Text(
                        text = "空调实时看板",
                        style = Fluent2Theme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.prefs.autoRefreshEnabled) {
                    FluentBadge(
                        text = "自动 ${state.prefs.autoRefreshIntervalSec}s",
                        tone = BadgeTone.BRAND,
                    )
                }
                FluentPrimaryButton(
                    text = if (isRefreshing) "刷新中..." else "刷新数据",
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                )
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.dangerBackground)
                    .padding(12.dp),
            ) {
                Text(
                    text = state.errorMessage,
                    style = Fluent2Theme.typography.caption,
                    color = colors.dangerText,
                )
            }
        }

        val snapshot = state.snapshot
        if (state.visibleDevices.isEmpty() && !state.isLoadingDevices) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FluentCard(modifier = Modifier.fillMaxWidth(0.55f)) {
                    Text(
                        text = "当前家庭下未检测到空调设备",
                        style = Fluent2Theme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "请在左侧切换为「全部家庭」，或开启「显示账号下全部设备」。",
                        style = Fluent2Theme.typography.body,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    FluentSecondaryButton(
                        text = "切换显示全部设备",
                        onClick = onToggleShowAllDevices,
                    )
                }
            }
            return
        }

        if (snapshot == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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

        val diagnostics = remember(snapshot) { HvacDiagnosticsCalculator.analyze(snapshot) }
        val activeHistory = state.historyBundle?.takeIf { it.did == snapshot.device.did }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val wideMode = maxWidth >= 820.dp
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TelemetryRecorderBar(
                    recording = state.recording,
                    currentDeviceName = snapshot.device.name,
                    currentDeviceDid = snapshot.device.did,
                    onSetInterval = onSetRecordingInterval,
                    onSetStageTag = onSetRecordingStageTag,
                    onStartRecording = onStartRecording,
                    onStopRecording = onStopRecording,
                    onOpenFolder = onOpenRecordingFolder,
                )

                if (wideMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // Left Column: Hero Temp + Hardware Sensors (Temp First) + Running State
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            TemperatureHeroCard(
                                snapshot = snapshot,
                                diagnostics = diagnostics,
                                showTrendHint = showTrendHint,
                                onOpenMetricHistory = onOpenMetricHistory,
                            )
                            if (hasHardwareSensors(snapshot) || diagnostics.effectiveDewPointTemp != null) {
                                HardwareSensorsCard(
                                    snapshot = snapshot,
                                    diagnostics = diagnostics,
                                    showTrendHint = showTrendHint,
                                    onOpenMetricHistory = onOpenMetricHistory,
                                )
                            }
                            RunningStateCard(snapshot)
                        }

                        // Right Column: Visual HVAC Diagnostics + Energy & Health + Cloud History
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            HvacDiagnosticsCard(snapshot, diagnostics)
                            EnergyAndHealthRow(
                                snapshot = snapshot,
                                history = activeHistory,
                                showTrendHint = showTrendHint,
                                onOpenMetricHistory = onOpenMetricHistory,
                            )
                            AcHistorySectionCard(
                                range = state.historyRange,
                                metric = state.selectedHistoryMetric,
                                history = activeHistory,
                                isLoading = state.isLoadingHistory,
                                error = state.historyError,
                                onSelectRange = onSelectHistoryRange,
                                onSelectMetric = onSelectHistoryMetric,
                                onLoadHistory = onLoadHistory,
                            )
                        }
                    }
                } else {
                    TemperatureHeroCard(
                        snapshot = snapshot,
                        diagnostics = diagnostics,
                        showTrendHint = showTrendHint,
                        onOpenMetricHistory = onOpenMetricHistory,
                    )
                    if (hasHardwareSensors(snapshot) || diagnostics.effectiveDewPointTemp != null) {
                        HardwareSensorsCard(
                            snapshot = snapshot,
                            diagnostics = diagnostics,
                            showTrendHint = showTrendHint,
                            onOpenMetricHistory = onOpenMetricHistory,
                        )
                    }
                    HvacDiagnosticsCard(snapshot, diagnostics)
                    RunningStateCard(snapshot)
                    EnergyAndHealthRow(
                        snapshot = snapshot,
                        history = activeHistory,
                        showTrendHint = showTrendHint,
                        onOpenMetricHistory = onOpenMetricHistory,
                    )
                    AcHistorySectionCard(
                        range = state.historyRange,
                        metric = state.selectedHistoryMetric,
                        history = activeHistory,
                        isLoading = state.isLoadingHistory,
                        error = state.historyError,
                        onSelectRange = onSelectHistoryRange,
                        onSelectMetric = onSelectHistoryMetric,
                        onLoadHistory = onLoadHistory,
                    )
                }

                SnapshotFooter(snapshot)
            }
        }

        val inspected = state.inspectedMetric
        if (inspected != null) {
            MetricHistoryDialog(
                metric = inspected,
                deviceName = snapshot.device.name,
                samples = state.localHistorySamples,
                range = state.inspectedRange,
                isRecordingEnabled = state.prefs.localHistoryEnabled,
                onSelectRange = onSelectInspectedRange,
                onEnableRecording = onEnableLocalHistory,
                onClearHistory = onClearLocalHistory,
                onDismiss = onCloseMetricHistory,
            )
        }
    }
}

@Composable
private fun TemperatureHeroCard(
    snapshot: AirConditionerSnapshot,
    diagnostics: HvacDiagnosticsResult,
    showTrendHint: Boolean,
    onOpenMetricHistory: (LocalMetricKey) -> Unit,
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
                val subtitle = listOf(snapshot.device.homeName, snapshot.device.roomName, snapshot.device.model)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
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

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.subtleSurface)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onOpenMetricHistory(LocalMetricKey.TARGET_TEMP) }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("设定温度", style = Fluent2Theme.typography.caption, color = colors.textSecondary)
                    if (showTrendHint) {
                        Text("↗", style = Fluent2Theme.typography.caption, color = colors.textTertiary)
                    }
                }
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
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onOpenMetricHistory(LocalMetricKey.INDOOR_TEMP) }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("内机实测环境温度", style = Fluent2Theme.typography.caption, color = colors.brandPrimary)
                    if (showTrendHint) {
                        Text("↗", style = Fluent2Theme.typography.caption, color = colors.brandPrimary)
                    }
                }
                Text(
                    text = formatTemp(snapshot.indoorTemperature),
                    style = Fluent2Theme.typography.displayNumeric,
                    color = colors.brandPrimary,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        TemperatureSpectrumBar(
            indoorTemp = snapshot.indoorTemperature,
            targetTemp = snapshot.targetTemperature,
        )

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val delta = snapshot.temperatureDelta
            val deltaText = if (delta != null) {
                val sign = if (delta >= 0) "+" else "-"
                "温差 Δ $sign${formatOneDecimal(abs(delta))}°C"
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

private data class SensorTileSpec(
    val label: String,
    val value: String,
    val valueColor: Color? = null,
    val barFraction: Float? = null,
    val barColor: Color? = null,
    val metricKey: LocalMetricKey? = null,
)

@Composable
private fun HardwareSensorsCard(
    snapshot: AirConditionerSnapshot,
    diagnostics: HvacDiagnosticsResult,
    showTrendHint: Boolean,
    onOpenMetricHistory: (LocalMetricKey) -> Unit,
) {
    val colors = Fluent2Theme.colors
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        FluentSectionLabel(
            title = "底层硬件传感",
            trailing = if (showTrendHint) "点击任意指标看趋势 · MIoT" else "温度优先 · MIoT machine-state",
        )
        Spacer(Modifier.height(10.dp))

        HardwareTempComparisonChart(
            snapshot = snapshot,
            showTrendHint = showTrendHint,
            onClickMetric = onOpenMetricHistory,
        )
        Spacer(Modifier.height(10.dp))

        val items = buildList {
            snapshot.indoorPipeTemp?.let {
                add(
                    SensorTileSpec(
                        label = "室内盘管温度",
                        value = "${formatOneDecimal(it)} °C",
                        barFraction = ((it + 10.0) / 80.0).toFloat().coerceIn(0.04f, 1f),
                        barColor = thermalColorForTemp(it),
                        metricKey = LocalMetricKey.INDOOR_PIPE_TEMP,
                    )
                )
            }
            snapshot.indoorCoilDeltaTemp?.let { delta ->
                val sign = if (delta >= 0) "+" else "-"
                add(
                    SensorTileSpec(
                        label = "室内盘管温差",
                        value = "$sign${formatOneDecimal(abs(delta))} °C",
                        valueColor = colors.brandPrimary,
                        barFraction = (abs(delta) / 35.0).toFloat().coerceIn(0.04f, 1f),
                        barColor = colors.brandPrimary,
                        metricKey = LocalMetricKey.INDOOR_COIL_DELTA,
                    )
                )
            }
            snapshot.outdoorTemp?.let {
                add(
                    SensorTileSpec(
                        label = "室外环境温度",
                        value = "${formatOneDecimal(it)} °C",
                        barFraction = ((it + 15.0) / 60.0).toFloat().coerceIn(0.04f, 1f),
                        barColor = thermalColorForTemp(it),
                        metricKey = LocalMetricKey.OUTDOOR_TEMP,
                    )
                )
            }
            snapshot.outdoorPipeTemp?.let {
                add(
                    SensorTileSpec(
                        label = "外机盘管温度",
                        value = "${formatOneDecimal(it)} °C",
                        barFraction = ((it + 15.0) / 70.0).toFloat().coerceIn(0.04f, 1f),
                        barColor = thermalColorForTemp(it),
                        metricKey = LocalMetricKey.OUTDOOR_PIPE_TEMP,
                    )
                )
            }
            snapshot.outdoorExhaustTemp?.let {
                add(
                    SensorTileSpec(
                        label = "外机排气温度",
                        value = "${formatOneDecimal(it)} °C",
                        barFraction = ((it - 10.0) / 95.0).toFloat().coerceIn(0.04f, 1f),
                        barColor = thermalColorForTemp(it),
                        metricKey = LocalMetricKey.OUTDOOR_EXHAUST_TEMP,
                    )
                )
            }
            diagnostics.effectiveDewPointTemp?.let { dew ->
                val tag = if (diagnostics.dewPointIsCalculated) " (计算)" else ""
                add(
                    SensorTileSpec(
                        label = "露点温度$tag",
                        value = "${formatOneDecimal(dew)} °C",
                        barFraction = ((dew + 10.0) / 40.0).toFloat().coerceIn(0.04f, 1f),
                        barColor = thermalColorForTemp(dew),
                        metricKey = LocalMetricKey.DEW_POINT,
                    )
                )
            }
            snapshot.moduleTemp?.let {
                add(
                    SensorTileSpec(
                        label = "电控模块温度",
                        value = "${formatOneDecimal(it)} °C",
                        barFraction = ((it - 5.0) / 80.0).toFloat().coerceIn(0.04f, 1f),
                        barColor = thermalColorForTemp(it),
                        metricKey = LocalMetricKey.MODULE_TEMP,
                    )
                )
            }
            snapshot.compressorFrequency?.let {
                add(
                    SensorTileSpec(
                        label = "压缩机频率",
                        value = "${formatOneDecimal(it)} Hz",
                        barFraction = (it / 100.0).toFloat().coerceIn(0.02f, 1f),
                        barColor = colors.brandPrimary,
                        metricKey = LocalMetricKey.COMPRESSOR_FREQ,
                    )
                )
            }
            snapshot.expansionValve?.let { pulses ->
                val pctStr = diagnostics.eevPercent?.let { " (${it.toInt()}%)" }.orEmpty()
                add(
                    SensorTileSpec(
                        label = "电子膨胀阀开度",
                        value = "$pulses P$pctStr",
                        barFraction = (pulses / 480.0).toFloat().coerceIn(0.03f, 1f),
                        barColor = colors.brandPrimary,
                        metricKey = LocalMetricKey.EXPANSION_VALVE,
                    )
                )
            }
            snapshot.indoorFanSpeedRpm?.let {
                add(
                    SensorTileSpec(
                        label = "内机风机转速",
                        value = "$it RPM",
                        barFraction = (it / 1500.0).toFloat().coerceIn(0.03f, 1f),
                        barColor = colors.successText,
                        metricKey = LocalMetricKey.INDOOR_FAN_RPM,
                    )
                )
            }
            snapshot.realIndoorFanLevel?.let { add(SensorTileSpec("内机实际风档", it)) }
            snapshot.outdoorFanLevel?.let { add(SensorTileSpec("外机风扇档位", it)) }
            snapshot.fourWayValveOn?.let { add(SensorTileSpec("四通阀开关", if (it) "开启" else "关闭")) }
            if (snapshot.outdoorVoltage != null && snapshot.outdoorCurrent != null) {
                add(
                    SensorTileSpec(
                        label = "外机电压 / 电流",
                        value = "${snapshot.outdoorVoltage.toInt()} V / ${formatOneDecimal(snapshot.outdoorCurrent)} A",
                        metricKey = LocalMetricKey.OUTDOOR_CURRENT,
                    )
                )
            }
            snapshot.runningDurationHours?.let { add(SensorTileSpec("累计运行时长", "${formatOneDecimal(it)} h")) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SensorMetricTile(
                        spec = pair[0],
                        showTrendHint = showTrendHint,
                        onOpenMetricHistory = onOpenMetricHistory,
                        modifier = Modifier.weight(1f),
                    )
                    if (pair.size > 1) {
                        SensorMetricTile(
                            spec = pair[1],
                            showTrendHint = showTrendHint,
                            onOpenMetricHistory = onOpenMetricHistory,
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
private fun SensorMetricTile(
    spec: SensorTileSpec,
    showTrendHint: Boolean,
    onOpenMetricHistory: (LocalMetricKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Fluent2Theme.colors
    val mKey = spec.metricKey
    Column(
        modifier = modifier
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .then(
                if (mKey != null) {
                    Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { onOpenMetricHistory(mKey) }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = spec.label,
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (mKey != null && showTrendHint) {
                Text("↗", style = Fluent2Theme.typography.caption, color = colors.textTertiary)
            }
        }
        Text(
            text = spec.value,
            style = Fluent2Theme.typography.metricMedium,
            color = spec.valueColor ?: colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (spec.barFraction != null && spec.barColor != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(Fluent2Theme.shapes.pill)
                    .background(colors.strokeSubtle),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(spec.barFraction)
                        .fillMaxHeight()
                        .clip(Fluent2Theme.shapes.pill)
                        .background(spec.barColor),
                )
            }
        }
    }
}

private data class DiagnosticExplanation(
    val key: String,
    val label: String,
    val value: String,
    val detail: String,
)

@Composable
private fun HvacDiagnosticsCard(
    snapshot: AirConditionerSnapshot,
    diagnostics: HvacDiagnosticsResult,
) {
    val colors = Fluent2Theme.colors
    var expandedKey by remember { mutableStateOf<String?>(null) }

    FluentCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("暖通工况诊断", style = Fluent2Theme.typography.titleMedium, color = colors.textPrimary)
                Text("${diagnostics.regime.detail} · 点击任一项查看原理说明", style = Fluent2Theme.typography.caption, color = colors.textSecondary)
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

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val eevPct = diagnostics.eevPercent
            if (snapshot.expansionValve != null && eevPct != null) {
                DiagnosticGaugeBar(
                    title = "电子膨胀阀开度",
                    valueText = "${snapshot.expansionValve} P / 480 P (${eevPct.toInt()}%)",
                    statusText = diagnostics.eevStageLabel.orEmpty(),
                    fraction = (eevPct / 100.0).toFloat(),
                    barColor = colors.brandPrimary,
                    level = DiagnosticLevel.INFO,
                    explanation = "典型脉宽范围：0–480 P（部分变频机型可达 500 P）。\n• 作用与影响：决定冷媒节流流量。开度过小（<60 P）虽节流降压明显，但高负荷下易使压缩机排气过热、回气不足；开度过大（>320 P 且持续高开）可能导致冷媒蒸发/冷凝不充分、温差缩小甚至回液。\n• 停机表现：关机或停机泄压期间通常会主动全开至 400–480 P，用来快速平衡高低压以便下次平稳启动。",
                    isExpanded = expandedKey == "eev",
                    onToggle = { expandedKey = if (expandedKey == "eev") null else "eev" },
                )
            }

            val frostDelta = diagnostics.outdoorFrostDelta
            if (frostDelta != null) {
                val sign = if (frostDelta >= 0) "+" else "-"
                DiagnosticGaugeBar(
                    title = "外机结霜温差 (环温 − 外盘)",
                    valueText = "$sign${formatOneDecimal(abs(frostDelta))} °C",
                    statusText = diagnostics.frostRiskLabel.orEmpty(),
                    fraction = (abs(frostDelta) / 15.0).toFloat().coerceIn(0.05f, 1f),
                    barColor = diagnosticLevelColor(diagnostics.frostLevel),
                    level = diagnostics.frostLevel,
                    explanation = "正常区间：冬季制热时外机盘管作为蒸发器吸热，通常低于室外环境温度 2–8 °C。\n• 结霜与化霜影响：当外盘管 ≤ 0 °C 且“环温 − 外盘”持续拉大到 > 10 °C，说明外机翅片表面可能已结霜、风阻增大导致吸热变差，制热能力下降，空调随后会切入逆向除霜模式（四通阀短时切换）。",
                    isExpanded = expandedKey == "frost",
                    onToggle = { expandedKey = if (expandedKey == "frost") null else "frost" },
                )
            }

            val superheat = diagnostics.exhaustSuperheatDelta
            if (superheat != null) {
                DiagnosticGaugeBar(
                    title = "排气过热趋势 (排气 − 冷凝)",
                    valueText = "${formatOneDecimal(superheat)} °C",
                    statusText = diagnostics.exhaustSuperheatLabel.orEmpty(),
                    fraction = (superheat / 60.0).toFloat().coerceIn(0.05f, 1f),
                    barColor = diagnosticLevelColor(diagnostics.exhaustLevel),
                    level = diagnostics.exhaustLevel,
                    healthyRangeStart = 12f / 60f,
                    healthyRangeEnd = 38f / 60f,
                    explanation = "参考稳态区间（绿色背景带）：约 12–38 °C。由于家用分体机未装冷媒压力传感器，此处以「压缩机排气温度 − 冷凝盘管温度」（制冷取外盘管、制热取内盘管）近似反映排气过热度趋势。\n• 过高（> 45 °C）：常见于冷媒偏少、膨胀阀开度偏小、风量过低或压缩机长期高频高负荷，持续过高会加速冷冻油劣化或触发高温保护降频。\n• 过低（< 8 °C 且压机运转中）：说明压缩机带液压缩风险升高，需结合膨胀阀开度与刚启动瞬态一起观察。",
                    isExpanded = expandedKey == "superheat",
                    onToggle = { expandedKey = if (expandedKey == "superheat") null else "superheat" },
                )
            }

            val ipmRise = diagnostics.ipmTempRise
            if (ipmRise != null) {
                DiagnosticGaugeBar(
                    title = "IPM 电控模块温升 (模块 − 环温)",
                    valueText = "+${formatOneDecimal(ipmRise)} °C (模块 ${formatOneDecimal(snapshot.moduleTemp ?: 0.0)}°C)",
                    statusText = diagnostics.ipmStatusLabel.orEmpty(),
                    fraction = (ipmRise / 70.0).toFloat().coerceIn(0.05f, 1f),
                    barColor = diagnosticLevelColor(diagnostics.ipmLevel),
                    level = diagnostics.ipmLevel,
                    explanation = "参考范围：变频器 IPM 功率模块相对室外环温的正常稳态温升约 +10 ~ +40 °C。\n• 影响与异常排查：温升与压缩机电流呈正相关。若温升超过 +55 °C 或模块绝对温度高于 80 °C，可能引发变频主板过热保护、主动限频甚至停机；常见诱因为外机安装位散热受阻、外风扇转速偏低或翅片脏堵。",
                    isExpanded = expandedKey == "ipm",
                    onToggle = { expandedKey = if (expandedKey == "ipm") null else "ipm" },
                )
            }
        }

        val derivedItems = buildList {
            diagnostics.estimatedActiveWatts?.let { watts ->
                val heaterTag = if (snapshot.realHeaterOn == true) " +辅热" else ""
                val prefix = if (snapshot.powerWatts == null) "≈ " else ""
                val desc = if (snapshot.powerWatts != null) {
                    "读取自机身实时有功功率传感器，直接反映当前总用电功率。"
                } else {
                    "计算公式：外机电压(${snapshot.outdoorVoltage?.toInt() ?: "--"}V) × 外机电流(${snapshot.outdoorCurrent?.let { formatOneDecimal(it) } ?: "--"}A) × 功率因数 0.96；不包含内机风机的少量功耗（约 15–35W）及未体现的外置电辅热。"
                }
                add(DiagnosticExplanation("derived_power", "估算实时有功", "$prefix${watts.toInt()} W$heaterTag", desc))
            }
            diagnostics.estimatedHourlyCostYuan?.let { yuan ->
                add(
                    DiagnosticExplanation(
                        key = "derived_cost",
                        label = "预估电费 (0.55元/度)",
                        value = "≈ ${String.format(Locale.US, "%.2f", yuan)} 元/时",
                        detail = "按当前功率折算每小时用电成本：实时功率(kW) × 0.55 元/kWh。若想看更准的长期能耗，可开启「本地趋势记录」观察功率均线。",
                    )
                )
            }
            diagnostics.historicalAvgKw?.let { avgKw ->
                add(
                    DiagnosticExplanation(
                        key = "derived_avg_kw",
                        label = "历史平均功耗",
                        value = "${String.format(Locale.US, "%.2f", avgKw)} kW",
                        detail = "计算公式：机内累计电量(${snapshot.energyKwh?.let { String.format(Locale.US, "%.1f", it) } ?: "--"} kWh) ÷ 累计运行时长(${snapshot.runningDurationHours?.let { formatOneDecimal(it) } ?: "--"} h)，反映这台空调自首次投运以来的长期平均每小时负荷。",
                    )
                )
            }
            diagnostics.effectiveDewPointTemp?.let { dew ->
                val source = if (diagnostics.dewPointIsCalculated) "Magnus 公式" else "传感器原生"
                val detail = if (diagnostics.dewPointIsCalculated) {
                    "由室内温度与相对湿度通过 Magnus 饱和水汽压公式计算得出：当冷表面（如内机盘管、冷风出风口叶片）低于该露点温度时就会产生冷凝水（夏天制冷主要靠低于露点除湿，冬天可用于判断冷墙结露临界点）。"
                } else {
                    "来自设备端直接上报的室内露点温度传感器；若内机盘管温度低于露点温度，空气中水汽会在换热器上凝结成水滴实现除湿。"
                }
                add(DiagnosticExplanation("derived_dew", "露点温度 ($source)", "${formatOneDecimal(dew)} °C", detail))
            }
        }
        if (derivedItems.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                derivedItems.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { item ->
                            val selected = expandedKey == item.key
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(Fluent2Theme.shapes.control)
                                    .background(if (selected) colors.brandTint else colors.subtleSurface)
                                    .border(
                                        1.dp,
                                        if (selected) colors.brandPrimary else colors.strokeSubtle,
                                        Fluent2Theme.shapes.control,
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { expandedKey = if (selected) null else item.key }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.label,
                                        style = Fluent2Theme.typography.caption,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (selected) "ⓘ ▴" else "ⓘ ▾",
                                        style = Fluent2Theme.typography.caption,
                                        color = if (selected) colors.brandPrimary else colors.textTertiary,
                                    )
                                }
                                Text(
                                    text = item.value,
                                    style = Fluent2Theme.typography.metricMedium,
                                    color = if (selected) colors.brandPrimary else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    val expandedInRow = pair.firstOrNull { it.key == expandedKey }
                    if (expandedInRow != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(Fluent2Theme.shapes.control)
                                .background(colors.cardSurface)
                                .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = expandedInRow.detail,
                                style = Fluent2Theme.typography.caption,
                                color = colors.textSecondary,
                            )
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
    explanation: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    healthyRangeStart: Float? = null,
    healthyRangeEnd: Float? = null,
) {
    val colors = Fluent2Theme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(
                1.dp,
                if (isExpanded) colors.brandPrimary else colors.strokeSubtle,
                Fluent2Theme.shapes.control,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isExpanded) "ⓘ ▴" else "ⓘ ▾",
                    style = Fluent2Theme.typography.caption,
                    color = if (isExpanded) colors.brandPrimary else colors.textTertiary,
                )
            }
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
                Row(modifier = Modifier.fillMaxSize()) {
                    val s = healthyRangeStart.coerceIn(0f, 1f)
                    val e = healthyRangeEnd.coerceIn(s, 1f)
                    if (s > 0f) Spacer(Modifier.weight(s))
                    Box(
                        modifier = Modifier
                            .weight((e - s).coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .background(colors.successBackground),
                    )
                    if (e < 1f) Spacer(Modifier.weight((1f - e).coerceAtLeast(0.001f)))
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FluentBadge(text = statusText, tone = diagnosticLevelToBadgeTone(level))
            }
        }

        if (isExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.cardSurface)
                    .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = explanation,
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun RunningStateCard(snapshot: AirConditionerSnapshot) {
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        FluentSectionLabel(title = "运行状态")
        Spacer(Modifier.height(10.dp))

        val switchText = when (snapshot.isOn) {
            true -> "开启"
            false -> "关闭"
            null -> "该机型不支持"
        }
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

        TwoColGrid(
            listOf(
                "电源状态" to switchText,
                "运行模式" to (snapshot.modeText ?: "该机型不支持"),
                "风速档位" to fanText,
                "扫风" to swingText,
                "电辅热" to heaterText,
                "节能模式 (ECO)" to ecoText,
            )
        )
    }
}

@Composable
private fun EnergyAndHealthRow(
    snapshot: AirConditionerSnapshot,
    history: AcHistoryBundle?,
    showTrendHint: Boolean,
    onOpenMetricHistory: (LocalMetricKey) -> Unit,
) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FluentCard(modifier = Modifier.weight(1f)) {
            FluentSectionLabel(
                title = "能耗监测",
                trailing = if (showTrendHint) "点击查看走势 ↗" else null,
            )
            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onOpenMetricHistory(LocalMetricKey.ACTIVE_POWER) }
                    .padding(vertical = 2.dp),
            ) {
                Text(
                    text = if (snapshot.powerWatts != null) "实时功率" else "外机估算功率",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
                val estVa = snapshot.estimatedOutdoorPowerVa
                when {
                    snapshot.powerWatts != null -> Text(
                        text = "${formatOneDecimal(snapshot.powerWatts)} W",
                        style = Fluent2Theme.typography.metricLarge,
                        color = colors.textPrimary,
                    )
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
                    else -> Text("该机型不支持", style = Fluent2Theme.typography.bodyStrong, color = colors.textTertiary)
                }
            }

            Spacer(Modifier.height(10.dp))
            val latestCloudDay = history?.dailyEnergyKwh?.lastOrNull()?.value
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onOpenMetricHistory(LocalMetricKey.ENERGY_KWH) }
                    .padding(vertical = 2.dp),
            ) {
                Text(
                    text = if (snapshot.energyKwh != null) "累计电量" else "云端今日电量",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
                when {
                    snapshot.energyKwh != null -> Text(
                        text = "${String.format(Locale.US, "%.2f", snapshot.energyKwh)} kWh",
                        style = Fluent2Theme.typography.metricMedium,
                        color = colors.textPrimary,
                    )
                    latestCloudDay != null -> Text(
                        text = "${String.format(Locale.US, "%.2f", latestCloudDay)} kWh",
                        style = Fluent2Theme.typography.metricMedium,
                        color = colors.textPrimary,
                    )
                    else -> Text("该机型不支持", style = Fluent2Theme.typography.bodyStrong, color = colors.textTertiary)
                }
            }
        }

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
            Text("故障码 / 保护标志", style = Fluent2Theme.typography.caption, color = colors.textSecondary)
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
                text = if (snapshot.frostDefrostHint != null) "四通阀 / 化霜" else "连接状态",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            Text(
                text = snapshot.frostDefrostHint ?: if (snapshot.device.isOnline) "云端在线" else "离线",
                style = Fluent2Theme.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
                Text("云端历史记录", style = Fluent2Theme.typography.titleMedium, color = colors.textPrimary)
                Text("按需拉取电量、室温与底层变动日志", style = Fluent2Theme.typography.caption, color = colors.textSecondary)
            }
            FluentSecondaryButton(
                text = if (isLoading) "加载中..." else if (history == null) "加载历史" else "刷新",
                onClick = onLoadHistory,
                enabled = !isLoading,
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HistoryTimeRange.entries.forEach { item ->
                val selected = item == range
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.pill)
                        .background(if (selected) colors.brandTint else colors.subtleSurface)
                        .border(1.dp, if (selected) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.pill)
                        .pointerHoverIcon(PointerIcon.Hand)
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
            Spacer(Modifier.height(8.dp))
            Text(error, style = Fluent2Theme.typography.caption, color = colors.dangerText)
        }

        if (isLoading && history == null) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.brandPrimary)
                Text("正在查询云端统计与属性历史...", style = Fluent2Theme.typography.caption, color = colors.textSecondary)
            }
            return@FluentCard
        }

        if (history == null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "点击「加载历史」或任一时间范围，即可查询小米云端的每日用电、每小时室温与底层运行记录。",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            return@FluentCard
        }

        Spacer(Modifier.height(12.dp))
        val dayPoints = history.dailyEnergyKwh.filter { it.value != null }
        val totalKwh = dayPoints.sumOf { it.value ?: 0.0 }
        FluentSectionLabel(
            title = "每日用电量 (${history.range.label})",
            trailing = if (dayPoints.isNotEmpty()) "合计 ${String.format(Locale.US, "%.2f", totalKwh)} kWh" else "无云端电量统计",
        )
        if (dayPoints.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FluentInteractiveBarChart(
                points = dayPoints,
                unit = "kWh",
                barColor = colors.brandPrimary,
                trackColor = colors.subtleSurface,
                datePattern = "MM-dd",
                decimals = 2,
                height = 148.dp,
            )
        }

        Spacer(Modifier.height(12.dp))
        val tempPoints = history.hourlyIndoorTemp.filter { it.value != null }
        val minT = tempPoints.minOfOrNull { it.value ?: 0.0 }
        val maxT = tempPoints.maxOfOrNull { it.value ?: 0.0 }
        FluentSectionLabel(
            title = "每小时环境温度趋势",
            trailing = if (minT != null && maxT != null) "最低 ${formatOneDecimal(minT)}°C · 最高 ${formatOneDecimal(maxT)}°C" else "无每小时温度统计",
        )
        if (tempPoints.size >= 2) {
            Spacer(Modifier.height(6.dp))
            FluentInteractiveLineChart(
                points = tempPoints,
                unit = "°C",
                lineColor = colors.successText,
                gridColor = colors.strokeDefault,
                timePattern = "MM-dd HH:mm",
                decimals = 1,
                height = 146.dp,
            )
        }

        Spacer(Modifier.height(12.dp))
        FluentSectionLabel(title = "底层属性变动记录", trailing = "${history.propHistory.size} 条")
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PropHistoryMetric.entries.forEach { m ->
                val selected = m == metric
                Box(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.control)
                        .background(if (selected) colors.brandTint else colors.subtleSurface)
                        .border(1.dp, if (selected) colors.brandPrimary else colors.strokeSubtle, Fluent2Theme.shapes.control)
                        .pointerHoverIcon(PointerIcon.Hand)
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
                text = "当前型号或该时段未上报「${metric.label} (${metric.key})」属性变动日志。",
                style = Fluent2Theme.typography.caption,
                color = colors.textTertiary,
            )
        } else {
            val numericPropPoints = history.propHistory.filter { it.value != null }
            val isNumericMetric = metric == PropHistoryMetric.TARGET_TEMP ||
                metric == PropHistoryMetric.COMPRESSOR_FREQ ||
                metric == PropHistoryMetric.OUTDOOR_CURRENT ||
                metric == PropHistoryMetric.INDOOR_PIPE
            if (isNumericMetric && numericPropPoints.size >= 2) {
                FluentInteractiveLineChart(
                    points = numericPropPoints,
                    unit = metric.unit,
                    lineColor = colors.brandPrimary,
                    gridColor = colors.strokeDefault,
                    timePattern = "MM-dd HH:mm",
                    decimals = if (metric == PropHistoryMetric.OUTDOOR_CURRENT) 2 else 1,
                    height = 132.dp,
                )
                Spacer(Modifier.height(8.dp))
            }

            val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                history.propHistory.reversed().take(10).forEach { pt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Fluent2Theme.shapes.control)
                            .background(colors.subtleSurface)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(fmt.format(Date(pt.timestampSec * 1000L)), style = Fluent2Theme.typography.timestamp, color = colors.textSecondary)
                        val display = if (metric.unit.isNotBlank()) "${pt.rawText} ${metric.unit}" else pt.rawText
                        Text(display, style = Fluent2Theme.typography.metricMedium, color = colors.textPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SnapshotFooter(snapshot: AirConditionerSnapshot) {
    val colors = Fluent2Theme.colors
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    val sourceText = if (snapshot.isLiveDirectRead) "实时直采 (MCU)" else "云端缓存/模拟"
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "最后更新：${formatter.format(Date(snapshot.updatedAtMs))} · $sourceText",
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

@Composable
private fun TwoColGrid(
    items: List<Pair<String, String>>,
    highlightLabel: String? = null,
    highlightColor: Color? = null,
) {
    val colors = Fluent2Theme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val c0 = if (pair[0].first == highlightLabel && highlightColor != null) highlightColor else colors.textPrimary
                FluentInfoTile(label = pair[0].first, value = pair[0].second, valueColor = c0, modifier = Modifier.weight(1f))
                if (pair.size > 1) {
                    val c1 = if (pair[1].first == highlightLabel && highlightColor != null) highlightColor else colors.textPrimary
                    FluentInfoTile(label = pair[1].first, value = pair[1].second, valueColor = c1, modifier = Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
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

private fun formatTemp(temp: Double?): String = if (temp == null) "-- °C" else "${formatOneDecimal(temp)}°C"
private fun formatOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)
private fun buildSwingText(vertical: Boolean?, horizontal: Boolean?): String {
    if (vertical == null && horizontal == null) return "该机型不支持"
    return buildList {
        if (vertical != null) add(if (vertical) "上下开" else "上下关")
        if (horizontal != null) add(if (horizontal) "左右开" else "左右关")
    }.joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelemetryRecorderBar(
    recording: TelemetryRecordingState,
    currentDeviceName: String,
    currentDeviceDid: String,
    onSetInterval: (Int) -> Unit,
    onSetStageTag: (String) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onOpenFolder: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    var optionsExpanded by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(recording.isRecording) {
        if (recording.isRecording) {
            optionsExpanded = true
        }
    }

    LaunchedEffect(recording.isRecording, recording.startedAtMs) {
        if (recording.isRecording) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val elapsedText = remember(recording.isRecording, recording.startedAtMs, nowMs) {
        val start = recording.startedAtMs
        if (!recording.isRecording || start == null) {
            null
        } else {
            val totalSec = ((nowMs - start).coerceAtLeast(0L) / 1000L).toInt()
            val mins = totalSec / 60
            val secs = totalSec % 60
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    val isRecordingOtherDevice = recording.isRecording &&
        recording.targetDid != null &&
        recording.targetDid != currentDeviceDid

    FluentCard(
        borderColor = if (recording.isRecording) colors.brandPrimary else colors.strokeDefault,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "工况采样录制 (CSV)",
                    style = Fluent2Theme.typography.bodyStrong,
                    color = colors.textPrimary,
                )
                when {
                    recording.isRecording -> {
                        FluentBadge(
                            text = "录制中 · ${recording.sampleCount} 条 · ${elapsedText ?: "00:00"}",
                            tone = BadgeTone.DANGER,
                            dotColor = colors.dangerText,
                        )
                        FluentBadge(
                            text = "阶段: ${recording.stageTag.ifBlank { "未标注" }}",
                            tone = BadgeTone.BRAND,
                        )
                        if (isRecordingOtherDevice) {
                            FluentBadge(
                                text = "锁定设备: ${recording.targetDeviceName}",
                                tone = BadgeTone.WARNING,
                            )
                        }
                    }
                    recording.lastSavedFilePath != null -> {
                        FluentBadge(
                            text = "已保存 ${recording.sampleCount} 条",
                            tone = BadgeTone.SUCCESS,
                        )
                    }
                    else -> {
                        FluentBadge(
                            text = "待机 · ${recording.intervalSec}s · ${currentDeviceName}",
                            tone = BadgeTone.NEUTRAL,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(Fluent2Theme.shapes.control)
                        .background(if (optionsExpanded) colors.brandTint else colors.subtleSurface)
                        .border(
                            1.dp,
                            if (optionsExpanded) colors.brandPrimary else colors.strokeDefault,
                            Fluent2Theme.shapes.control,
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { optionsExpanded = !optionsExpanded }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (optionsExpanded) "▴ 收起" else "▾ 参数/标签",
                        style = Fluent2Theme.typography.caption,
                        color = if (optionsExpanded) colors.brandPrimary else colors.textPrimary,
                    )
                }

                if (optionsExpanded || recording.currentFilePath != null || recording.lastSavedFilePath != null) {
                    FluentSecondaryButton(
                        text = "打开目录",
                        onClick = onOpenFolder,
                        modifier = Modifier.height(34.dp),
                    )
                }

                if (recording.isRecording) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(Fluent2Theme.shapes.control)
                            .background(colors.dangerBackground)
                            .border(1.dp, colors.dangerText, Fluent2Theme.shapes.control)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onStopRecording)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "停止录制",
                            style = Fluent2Theme.typography.bodyStrong,
                            color = colors.dangerText,
                        )
                    }
                } else {
                    FluentPrimaryButton(
                        text = "开始录制",
                        onClick = onStartRecording,
                        modifier = Modifier.height(34.dp),
                    )
                }
            }
        }

        if (optionsExpanded || recording.isRecording) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Interval presets
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "采样间隔:",
                            style = Fluent2Theme.typography.caption,
                            color = colors.textSecondary,
                        )
                        listOf(15, 20, 30, 60).forEach { sec ->
                            val selected = recording.intervalSec == sec
                            Box(
                                modifier = Modifier
                                    .clip(Fluent2Theme.shapes.pill)
                                    .background(if (selected) colors.brandTint else colors.subtleSurface)
                                    .border(
                                        1.dp,
                                        if (selected) colors.brandPrimary else colors.strokeSubtle,
                                        Fluent2Theme.shapes.pill,
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onSetInterval(sec) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "${sec}s",
                                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                    color = if (selected) colors.brandPrimary else colors.textPrimary,
                                )
                            }
                        }
                    }

                    // Stage tag presets + custom input
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "阶段标签（可随时切换）:",
                            style = Fluent2Theme.typography.caption,
                            color = colors.textSecondary,
                        )
                        listOf("普通模式", "节能模式", "制冷稳态", "制热稳态").forEach { tag ->
                            val selected = recording.stageTag == tag
                            Box(
                                modifier = Modifier
                                    .clip(Fluent2Theme.shapes.pill)
                                    .background(if (selected) colors.brandTint else colors.subtleSurface)
                                    .border(
                                        1.dp,
                                        if (selected) colors.brandPrimary else colors.strokeSubtle,
                                        Fluent2Theme.shapes.pill,
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onSetStageTag(tag) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = tag,
                                    style = Fluent2Theme.typography.caption,
                                    color = if (selected) colors.brandPrimary else colors.textPrimary,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .widthIn(min = 120.dp, max = 180.dp)
                                .height(26.dp)
                                .clip(Fluent2Theme.shapes.control)
                                .background(colors.cardSurface)
                                .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (recording.stageTag.isEmpty()) {
                                Text(
                                    text = "自定义标签...",
                                    style = Fluent2Theme.typography.caption,
                                    color = colors.textTertiary,
                                )
                            }
                            BasicTextField(
                                value = recording.stageTag,
                                onValueChange = onSetStageTag,
                                singleLine = true,
                                textStyle = Fluent2Theme.typography.caption.copy(color = colors.textPrimary),
                                cursorBrush = SolidColor(colors.brandPrimary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                val activePath = recording.currentFilePath ?: recording.lastSavedFilePath
                val footerText = buildString {
                    if (!recording.statusNotice.isNullOrBlank()) {
                        append(recording.statusNotice)
                        if (activePath != null) append(" · ")
                    }
                    if (activePath != null) {
                        append("文件: ")
                        append(activePath)
                    } else {
                        append("建议间隔 20–30s（防云端限流）；实时追加写入 UTF-8 CSV（带 BOM），停止后可直接拖给 AI 分析能效、排气过热度与普通/节能模式差异")
                    }
                }
                Text(
                    text = footerText,
                    style = Fluent2Theme.typography.caption,
                    color = if (!recording.statusNotice.isNullOrBlank() && recording.isRecording) colors.warningText else colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
