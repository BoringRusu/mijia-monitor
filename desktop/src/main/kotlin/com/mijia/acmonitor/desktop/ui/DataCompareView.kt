package com.mijia.acmonitor.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mijia.acmonitor.desktop.CompareChartMode
import com.mijia.acmonitor.desktop.CompareDataSource
import com.mijia.acmonitor.desktop.DesktopUiState
import com.mijia.acmonitor.desktop.platform.LocalHistoryRange
import com.mijia.acmonitor.desktop.platform.LocalHistorySample
import com.mijia.acmonitor.desktop.platform.LocalMetricKey
import com.mijia.acmonitor.desktop.platform.LocalTelemetryHistoryStore
import com.mijia.acmonitor.desktop.ui.theme.BadgeTone
import com.mijia.acmonitor.desktop.ui.theme.Fluent2Theme
import com.mijia.acmonitor.desktop.ui.theme.FluentBadge
import com.mijia.acmonitor.desktop.ui.theme.FluentCard
import com.mijia.acmonitor.desktop.ui.theme.FluentDevicePillBar
import com.mijia.acmonitor.desktop.ui.theme.FluentPrimaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSecondaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSectionLabel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val COMPARE_SERIES_PALETTE = listOf(
    Color(0xFF0F6CBD),
    Color(0xFFD9383A),
    Color(0xFF107C10),
    Color(0xFFC57000),
    Color(0xFF7A3FE6),
    Color(0xFF008B8B),
    Color(0xFFD83B8A),
    Color(0xFF5C6BC0),
)

private val TEMP_ENV_METRICS = listOf(
    LocalMetricKey.INDOOR_TEMP,
    LocalMetricKey.TARGET_TEMP,
    LocalMetricKey.TEMP_DELTA,
    LocalMetricKey.INDOOR_PIPE_TEMP,
    LocalMetricKey.INDOOR_COIL_DELTA,
    LocalMetricKey.OUTDOOR_TEMP,
    LocalMetricKey.OUTDOOR_PIPE_TEMP,
    LocalMetricKey.OUTDOOR_EXHAUST_TEMP,
    LocalMetricKey.MODULE_TEMP,
    LocalMetricKey.DEW_POINT,
    LocalMetricKey.HUMIDITY,
)

private val MECH_HVAC_METRICS = listOf(
    LocalMetricKey.COMPRESSOR_FREQ,
    LocalMetricKey.EXPANSION_VALVE,
    LocalMetricKey.INDOOR_FAN_RPM,
    LocalMetricKey.EXHAUST_SUPERHEAT,
    LocalMetricKey.OUTDOOR_FROST_DELTA,
)

private val POWER_ELEC_METRICS = listOf(
    LocalMetricKey.ACTIVE_POWER,
    LocalMetricKey.OUTDOOR_CURRENT,
    LocalMetricKey.OUTDOOR_VOLTAGE,
    LocalMetricKey.ENERGY_KWH,
)

private data class CompareSeries(
    val metric: LocalMetricKey,
    val color: Color,
    val points: List<Pair<Long, Double>>,
)

@Composable
fun DataCompareView(
    state: DesktopUiState,
    onSelectDevice: (String) -> Unit,
    onSetCompareSource: (CompareDataSource) -> Unit,
    onSetCompareChartMode: (CompareChartMode) -> Unit,
    onSetCompareRange: (LocalHistoryRange) -> Unit,
    onToggleMetric: (LocalMetricKey) -> Unit,
    onApplyPreset: (List<LocalMetricKey>) -> Unit,
    onRefreshCsvList: () -> Unit,
    onSelectCsv: (String) -> Unit,
    onEnableLocalHistory: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val storeHelper = remember { LocalTelemetryHistoryStore(File(".")) }
    val scrollState = rememberScrollState()

    val (activeSamples, stageTagsByTs) = remember(
        state.compareSource,
        state.localHistorySamples,
        state.compareRange,
        state.csvCompareDataset,
    ) {
        if (state.compareSource == CompareDataSource.LOCAL_HISTORY) {
            val cutoff = System.currentTimeMillis() - state.compareRange.durationMs
            val filtered = state.localHistorySamples.filter { it.tsMs >= cutoff }.sortedBy { it.tsMs }
            filtered to emptyMap<Long, String>()
        } else {
            val ds = state.csvCompareDataset
            (ds?.samples.orEmpty().sortedBy { it.tsMs }) to (ds?.stageTagsByTs.orEmpty())
        }
    }

    val activeSeries = remember(activeSamples, state.compareSelectedMetrics) {
        state.compareSelectedMetrics.mapIndexedNotNull { idx, metric ->
            val pts = activeSamples.mapNotNull { s ->
                val v = storeHelper.metricValue(s, metric) ?: return@mapNotNull null
                s.tsMs to v
            }
            if (pts.isEmpty()) {
                null
            } else {
                CompareSeries(
                    metric = metric,
                    color = COMPARE_SERIES_PALETTE[idx % COMPARE_SERIES_PALETTE.size],
                    points = pts,
                )
            }
        }
    }

    val (minTs, maxTs) = remember(activeSeries) {
        if (activeSeries.isEmpty()) {
            0L to 0L
        } else {
            val lo = activeSeries.minOf { it.points.first().first }
            val hi = activeSeries.maxOf { it.points.last().first }
            lo to hi
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Page Header + Source/Mode Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("多参数时间轴对比", style = Fluent2Theme.typography.titleLarge, color = colors.textPrimary)
                Text(
                    text = "按统一时间轴对齐对比多路传感器、压机频率与功耗趋势（最多同时对比 8 项）",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textSecondary,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SegmentedPillRow(
                    options = CompareDataSource.entries.map { it to it.label },
                    selected = state.compareSource,
                    onSelect = onSetCompareSource,
                )
                SegmentedPillRow(
                    options = CompareChartMode.entries.map { it to it.label },
                    selected = state.compareChartMode,
                    onSelect = onSetCompareChartMode,
                )
            }
        }

        // Source-specific toolbar
        if (state.compareSource == CompareDataSource.LOCAL_HISTORY) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (state.visibleDevices.isNotEmpty()) {
                        FluentDevicePillBar(
                            devices = state.visibleDevices,
                            selectedDid = state.selectedDeviceDid,
                            onSelectDevice = onSelectDevice,
                            deviceStatuses = state.pillStatuses,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LocalHistoryRange.entries.forEach { r ->
                        val selected = r == state.compareRange
                        FilterChip(
                            text = r.label,
                            selected = selected,
                            onClick = { onSetCompareRange(r) },
                        )
                    }
                    if (!state.prefs.localHistoryEnabled) {
                        FluentPrimaryButton(
                            text = "开启本地记录",
                            onClick = onEnableLocalHistory,
                            modifier = Modifier.height(34.dp),
                        )
                    } else {
                        FluentBadge(text = "记录中 · ${state.prefs.localHistoryIntervalSec}s", tone = BadgeTone.SUCCESS)
                    }
                }
            }
        } else {
            CsvSourceSelectorBar(
                files = state.availableCsvFiles,
                selectedPath = state.selectedCsvPath,
                datasetDeviceName = state.csvCompareDataset?.deviceName,
                sampleCount = state.csvCompareDataset?.samples?.size ?: 0,
                error = state.csvCompareError,
                onSelectCsv = onSelectCsv,
                onRefresh = onRefreshCsvList,
            )
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Metric Selector Card
            MetricSelectorCard(
                selectedMetrics = state.compareSelectedMetrics,
                onToggleMetric = onToggleMetric,
                onApplyPreset = onApplyPreset,
            )

            // Multi-Series Chart Card
            FluentCard(modifier = Modifier.fillMaxWidth()) {
                val timeSpanSec = if (maxTs > minTs) (maxTs - minTs) / 1000L else 0L
                val sameUnit = activeSeries.map { it.metric.unit }.distinct()
                val isSharedUnit = sameUnit.size == 1 && sameUnit.first().isNotBlank()
                val subtitle = when {
                    activeSeries.isEmpty() -> "请选择至少 1 项且存在有效样本的指标"
                    state.compareChartMode == CompareChartMode.OVERLAY && isSharedUnit ->
                        "统一时间轴 · 共享真实刻度 (${sameUnit.first()}) · 跨度 ${formatDurationShort(timeSpanSec)}"
                    state.compareChartMode == CompareChartMode.OVERLAY ->
                        "统一时间轴 · 跨单位归一化叠加 (0%–100%，悬停看真实原值) · 跨度 ${formatDurationShort(timeSpanSec)}"
                    else ->
                        "统一时间轴 · 多轨独立真实刻度联动 · 跨度 ${formatDurationShort(timeSpanSec)}"
                }

                FluentSectionLabel(
                    title = "时间对齐趋势图",
                    trailing = subtitle,
                )
                Spacer(Modifier.height(10.dp))

                if (state.compareSelectedMetrics.isEmpty()) {
                    EmptyComparePlaceholder("请在上方勾选要对比的数据指标。")
                } else if (activeSamples.isEmpty() || activeSeries.isEmpty()) {
                    val hint = if (state.compareSource == CompareDataSource.LOCAL_HISTORY) {
                        if (state.prefs.localHistoryEnabled) {
                            "当前时间范围内暂无足够本地记录点，请稍等自动采样或切换到更大时间范围 / 已录制 CSV 日志。"
                        } else {
                            "「本地趋势记录」当前为关闭状态，且本机尚无该时段样本。可点右上角「开启本地记录」，或切换为「已录制 CSV 日志」查看历史录制。"
                        }
                    } else {
                        "所选 CSV 日志中不包含当前勾选指标的有效数值，请切换其他 CSV 文件或指标。"
                    }
                    EmptyComparePlaceholder(hint)
                } else if (state.compareChartMode == CompareChartMode.OVERLAY) {
                    MultiSeriesOverlayChart(
                        seriesList = activeSeries,
                        minTs = minTs,
                        maxTs = maxTs,
                        sharedUnit = if (isSharedUnit) sameUnit.first() else null,
                        stageTagsByTs = stageTagsByTs,
                    )
                } else {
                    MultiSeriesStackedSyncChart(
                        seriesList = activeSeries,
                        minTs = minTs,
                        maxTs = maxTs,
                        stageTagsByTs = stageTagsByTs,
                    )
                }
            }

            // Summary Comparison Table
            if (activeSeries.isNotEmpty()) {
                CompareSummaryTableCard(seriesList = activeSeries)
            }
        }
    }
}

@Composable
private fun CsvSourceSelectorBar(
    files: List<File>,
    selectedPath: String?,
    datasetDeviceName: String?,
    sampleCount: Int,
    error: String?,
    onSelectCsv: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    var expanded by remember { mutableStateOf(false) }
    val selectedFile = files.firstOrNull { it.absolutePath == selectedPath } ?: selectedPath?.let { File(it) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Fluent2Theme.shapes.control)
                        .background(colors.cardSurface)
                        .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { expanded = true }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedFile?.name ?: if (files.isEmpty()) "未在 文档\\MijiaACMonitor_Logs 找到 CSV 文件" else "请选择 CSV 文件...",
                        style = Fluent2Theme.typography.bodyStrong,
                        color = if (selectedFile != null) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text("▾", style = Fluent2Theme.typography.bodyStrong, color = colors.textSecondary)
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    containerColor = colors.elevatedSurface,
                ) {
                    if (files.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("暂无 CSV 日志", style = Fluent2Theme.typography.caption, color = colors.textTertiary) },
                            onClick = { expanded = false },
                        )
                    } else {
                        files.forEach { file ->
                            val isSel = file.absolutePath == selectedPath
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${file.name} (${max(1L, file.length() / 1024)} KB)",
                                        style = Fluent2Theme.typography.body,
                                        color = if (isSel) colors.brandPrimary else colors.textPrimary,
                                    )
                                },
                                onClick = {
                                    expanded = false
                                    onSelectCsv(file.absolutePath)
                                },
                            )
                        }
                    }
                }
            }

            if (datasetDeviceName != null) {
                FluentBadge(text = "$datasetDeviceName · $sampleCount 条", tone = BadgeTone.BRAND)
            }
            FluentSecondaryButton(
                text = "刷新 CSV 列表",
                onClick = onRefresh,
                modifier = Modifier.height(36.dp),
            )
        }
        if (!error.isNullOrBlank()) {
            Text(error, style = Fluent2Theme.typography.caption, color = colors.dangerText)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetricSelectorCard(
    selectedMetrics: List<LocalMetricKey>,
    onToggleMetric: (LocalMetricKey) -> Unit,
    onApplyPreset: (List<LocalMetricKey>) -> Unit,
) {
    val colors = Fluent2Theme.colors
    FluentCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "选择对比指标 (${selectedMetrics.size}/8)",
                style = Fluent2Theme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PresetChip("热力温度链") {
                    onApplyPreset(
                        listOf(
                            LocalMetricKey.INDOOR_TEMP,
                            LocalMetricKey.INDOOR_PIPE_TEMP,
                            LocalMetricKey.OUTDOOR_PIPE_TEMP,
                            LocalMetricKey.OUTDOOR_EXHAUST_TEMP,
                            LocalMetricKey.OUTDOOR_TEMP,
                        )
                    )
                }
                PresetChip("变频与节流") {
                    onApplyPreset(
                        listOf(
                            LocalMetricKey.COMPRESSOR_FREQ,
                            LocalMetricKey.EXPANSION_VALVE,
                            LocalMetricKey.OUTDOOR_EXHAUST_TEMP,
                            LocalMetricKey.EXHAUST_SUPERHEAT,
                        )
                    )
                }
                PresetChip("能效与功耗") {
                    onApplyPreset(
                        listOf(
                            LocalMetricKey.ACTIVE_POWER,
                            LocalMetricKey.COMPRESSOR_FREQ,
                            LocalMetricKey.INDOOR_TEMP,
                            LocalMetricKey.OUTDOOR_TEMP,
                        )
                    )
                }
                PresetChip("清空") { onApplyPreset(emptyList()) }
            }
        }

        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricGroupRow("温度与环境", TEMP_ENV_METRICS, selectedMetrics, onToggleMetric)
            MetricGroupRow("机械与暖通", MECH_HVAC_METRICS, selectedMetrics, onToggleMetric)
            MetricGroupRow("电参与功耗", POWER_ELEC_METRICS, selectedMetrics, onToggleMetric)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetricGroupRow(
    groupName: String,
    metrics: List<LocalMetricKey>,
    selectedMetrics: List<LocalMetricKey>,
    onToggleMetric: (LocalMetricKey) -> Unit,
) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = groupName,
            style = Fluent2Theme.typography.caption,
            color = colors.textSecondary,
            modifier = Modifier.width(68.dp).padding(top = 6.dp),
        )
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            metrics.forEach { metric ->
                val selIdx = selectedMetrics.indexOf(metric)
                val selected = selIdx >= 0
                val seriesColor = if (selected) {
                    COMPARE_SERIES_PALETTE[selIdx % COMPARE_SERIES_PALETTE.size]
                } else {
                    colors.textTertiary
                }
                Row(
                    modifier = Modifier
                        .clip(Fluent2Theme.shapes.pill)
                        .background(if (selected) seriesColor.copy(alpha = 0.13f) else colors.subtleSurface)
                        .border(
                            1.dp,
                            if (selected) seriesColor else colors.strokeDefault,
                            Fluent2Theme.shapes.pill,
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onToggleMetric(metric) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (selected) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(seriesColor))
                    }
                    Text(
                        text = if (metric.unit.isNotBlank()) "${metric.label} (${metric.unit})" else metric.label,
                        style = Fluent2Theme.typography.caption,
                        color = if (selected) seriesColor else colors.textPrimary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MultiSeriesOverlayChart(
    seriesList: List<CompareSeries>,
    minTs: Long,
    maxTs: Long,
    sharedUnit: String?,
    stageTagsByTs: Map<Long, String>,
) {
    val colors = Fluent2Theme.colors
    val density = LocalDensity.current
    var hoveredFrac by remember(seriesList, minTs, maxTs) { mutableStateOf<Float?>(null) }
    var plotSize by remember { mutableStateOf(IntSize.Zero) }
    val spanTs = (maxTs - minTs).coerceAtLeast(1L)
    val timeFmt = remember(spanTs) {
        SimpleDateFormat(if (spanTs > 36 * 3_600_000L) "MM-dd HH:mm" else "HH:mm:ss", Locale.getDefault())
    }

    val (sharedMin, sharedMax) = remember(seriesList, sharedUnit) {
        if (sharedUnit == null) {
            0.0 to 100.0
        } else {
            val allVals = seriesList.flatMap { s -> s.points.map { it.second } }
            val lo = allVals.minOrNull() ?: 0.0
            val hi = allVals.maxOrNull() ?: 1.0
            val pad = ((hi - lo) * 0.1).coerceAtLeast(0.5)
            (lo - pad) to (hi + pad)
        }
    }

    val perSeriesBounds = remember(seriesList, sharedUnit, sharedMin, sharedMax) {
        seriesList.associate { s ->
            if (sharedUnit != null) {
                s.metric to (sharedMin to sharedMax)
            } else {
                val lo = s.points.minOf { it.second }
                val hi = s.points.maxOf { it.second }
                val pad = ((hi - lo) * 0.08).coerceAtLeast(if (s.metric.decimals >= 2) 0.05 else 0.5)
                s.metric to ((lo - pad) to (hi + pad))
            }
        }
    }

    val hoveredTsMs = hoveredFrac?.let { f -> (minTs + f * spanTs).roundToLong() }
    val hoveredStageTag = hoveredTsMs?.let { ts -> findNearestStageTag(stageTagsByTs, ts) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(260.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Left Y-axis ticks
            Column(
                modifier = Modifier.width(50.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                val yLabels = if (sharedUnit != null) {
                    val mid = (sharedMin + sharedMax) / 2.0
                    listOf(
                        "${String.format(Locale.US, "%.1f", sharedMax)}$sharedUnit",
                        "${String.format(Locale.US, "%.1f", mid)}$sharedUnit",
                        "${String.format(Locale.US, "%.1f", sharedMin)}$sharedUnit",
                    )
                } else {
                    listOf("100%", "50%", "0%")
                }
                yLabels.forEach { lbl ->
                    Text(
                        text = lbl,
                        style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                        color = colors.textTertiary,
                        maxLines = 1,
                    )
                }
            }

            // Plot Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { plotSize = it }
                    .onPointerEvent(PointerEventType.Move) { event ->
                        val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                        val w = plotSize.width.toFloat()
                        if (w > 0f) hoveredFrac = (pos.x / w).coerceIn(0f, 1f)
                    }
                    .onPointerEvent(PointerEventType.Press) { event ->
                        val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                        val w = plotSize.width.toFloat()
                        if (w > 0f) hoveredFrac = (pos.x / w).coerceIn(0f, 1f)
                    }
                    .onPointerEvent(PointerEventType.Exit) {
                        hoveredFrac = null
                    },
            ) {
                val gridColor = colors.strokeDefault.copy(alpha = 0.85f)
                val haloColor = colors.cardSurface
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    listOf(0f, size.height * 0.5f, size.height - 1f).forEach { y ->
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f,
                            pathEffect = dash,
                        )
                    }

                    for (series in seriesList) {
                        val (lo, hi) = perSeriesBounds[series.metric] ?: (0.0 to 1.0)
                        val vSpan = (hi - lo).coerceAtLeast(0.001)
                        val offsets = series.points.map { (ts, v) ->
                            val x = if (maxTs <= minTs) size.width / 2f else ((ts - minTs).toDouble() / spanTs).toFloat().coerceIn(0f, 1f) * size.width
                            val y = size.height - ((v - lo) / vSpan).toFloat().coerceIn(0f, 1f) * size.height
                            Offset(x, y)
                        }
                        if (offsets.size >= 2) {
                            val path = Path()
                            offsets.forEachIndexed { i, pt ->
                                if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                            }
                            drawPath(
                                path = path,
                                color = series.color,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        } else if (offsets.size == 1) {
                            drawCircle(color = series.color, radius = 4.5.dp.toPx(), center = offsets[0])
                        }
                    }

                    val targetTs = hoveredTsMs
                    if (targetTs != null) {
                        val guideX = if (maxTs <= minTs) size.width / 2f else ((targetTs - minTs).toDouble() / spanTs).toFloat().coerceIn(0f, 1f) * size.width
                        drawLine(
                            color = colors.textSecondary.copy(alpha = 0.55f),
                            start = Offset(guideX, 0f),
                            end = Offset(guideX, size.height),
                            strokeWidth = 1.2.dp.toPx(),
                        )
                        for (series in seriesList) {
                            val nearest = findNearestPoint(series.points, targetTs) ?: continue
                            val (lo, hi) = perSeriesBounds[series.metric] ?: (0.0 to 1.0)
                            val vSpan = (hi - lo).coerceAtLeast(0.001)
                            val nx = if (maxTs <= minTs) size.width / 2f else ((nearest.first - minTs).toDouble() / spanTs).toFloat().coerceIn(0f, 1f) * size.width
                            val ny = size.height - ((nearest.second - lo) / vSpan).toFloat().coerceIn(0f, 1f) * size.height
                            drawCircle(color = haloColor, radius = 5.5.dp.toPx(), center = Offset(nx, ny))
                            drawCircle(color = series.color, radius = 3.8.dp.toPx(), center = Offset(nx, ny))
                        }
                    }
                }

                // Floating unified tooltip
                val targetTs = hoveredTsMs
                val hFrac = hoveredFrac
                if (targetTs != null && hFrac != null && plotSize.width > 0) {
                    val tipWidthPx = with(density) { 210.dp.toPx() }
                    val desiredX = if (hFrac > 0.62f) {
                        (plotSize.width * hFrac - tipWidthPx - 14f).coerceAtLeast(0f)
                    } else {
                        (plotSize.width * hFrac + 14f).coerceAtMost(max(0f, plotSize.width - tipWidthPx))
                    }
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(desiredX.roundToInt(), 6) }
                            .widthIn(min = 190.dp, max = 240.dp),
                        shape = Fluent2Theme.shapes.control,
                        color = colors.elevatedSurface,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, colors.strokeDefault),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = timeFmt.format(Date(targetTs)),
                                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                    color = colors.textPrimary,
                                )
                                if (!hoveredStageTag.isNullOrBlank()) {
                                    FluentBadge(text = hoveredStageTag, tone = BadgeTone.BRAND)
                                }
                            }
                            HorizontalDivider(color = colors.strokeSubtle)
                            seriesList.forEach { s ->
                                val nearest = findNearestPoint(s.points, targetTs)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(s.color))
                                        Text(
                                            text = s.metric.label,
                                            style = Fluent2Theme.typography.caption,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    val valStr = nearest?.let {
                                        "${String.format(Locale.US, "%.${s.metric.decimals}f", it.second)} ${s.metric.unit}".trim()
                                    } ?: "--"
                                    Text(
                                        text = valStr,
                                        style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                        color = s.color,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom X-axis aligned timestamps
        AlignedTimeAxisRow(minTs = minTs, maxTs = maxTs, leftOffsetDp = 58, timeFmt = timeFmt)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MultiSeriesStackedSyncChart(
    seriesList: List<CompareSeries>,
    minTs: Long,
    maxTs: Long,
    stageTagsByTs: Map<Long, String>,
) {
    val colors = Fluent2Theme.colors
    var hoveredFrac by remember(seriesList, minTs, maxTs) { mutableStateOf<Float?>(null) }
    val spanTs = (maxTs - minTs).coerceAtLeast(1L)
    val timeFmt = remember(spanTs) {
        SimpleDateFormat(if (spanTs > 36 * 3_600_000L) "MM-dd HH:mm" else "HH:mm:ss", Locale.getDefault())
    }
    val hoveredTsMs = hoveredFrac?.let { f -> (minTs + f * spanTs).roundToLong() }
    val hoveredStageTag = hoveredTsMs?.let { ts -> findNearestStageTag(stageTagsByTs, ts) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hoveredTsMs != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "同步指针时刻：${timeFmt.format(Date(hoveredTsMs))}",
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.brandPrimary,
                )
                if (!hoveredStageTag.isNullOrBlank()) {
                    FluentBadge(text = "阶段: $hoveredStageTag", tone = BadgeTone.BRAND)
                }
            }
        }

        seriesList.forEach { series ->
            val loRaw = series.points.minOf { it.second }
            val hiRaw = series.points.maxOf { it.second }
            val pad = ((hiRaw - loRaw) * 0.1).coerceAtLeast(if (series.metric.decimals >= 2) 0.05 else 0.5)
            val lo = loRaw - pad
            val hi = hiRaw + pad
            val vSpan = (hi - lo).coerceAtLeast(0.001)
            val readoutPt = hoveredTsMs?.let { findNearestPoint(series.points, it) } ?: series.points.last()
            val readoutStr = "${String.format(Locale.US, "%.${series.metric.decimals}f", readoutPt.second)} ${series.metric.unit}".trim()

            var trackSize by remember { mutableStateOf(IntSize.Zero) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .background(colors.subtleSurface)
                    .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(series.color))
                        Text(series.metric.label, style = Fluent2Theme.typography.caption, color = colors.textPrimary)
                    }
                    Text(
                        text = if (hoveredTsMs != null) "指针值: $readoutStr" else "最新: $readoutStr",
                        style = Fluent2Theme.typography.metricMedium,
                        color = series.color,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(84.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        modifier = Modifier.width(48.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.${series.metric.decimals}f", hi),
                            style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                            color = colors.textTertiary,
                        )
                        Text(
                            text = String.format(Locale.US, "%.${series.metric.decimals}f", lo),
                            style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                            color = colors.textTertiary,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onSizeChanged { trackSize = it }
                            .onPointerEvent(PointerEventType.Move) { event ->
                                val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                                val w = trackSize.width.toFloat()
                                if (w > 0f) hoveredFrac = (pos.x / w).coerceIn(0f, 1f)
                            }
                            .onPointerEvent(PointerEventType.Press) { event ->
                                val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                                val w = trackSize.width.toFloat()
                                if (w > 0f) hoveredFrac = (pos.x / w).coerceIn(0f, 1f)
                            }
                            .onPointerEvent(PointerEventType.Exit) {
                                hoveredFrac = null
                            },
                    ) {
                        val gridColor = colors.strokeDefault.copy(alpha = 0.7f)
                        val haloColor = colors.cardSurface
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            listOf(0f, size.height * 0.5f, size.height - 1f).forEach { y ->
                                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f, pathEffect = dash)
                            }
                            val pts = series.points.map { (ts, v) ->
                                val x = if (maxTs <= minTs) size.width / 2f else ((ts - minTs).toDouble() / spanTs).toFloat().coerceIn(0f, 1f) * size.width
                                val y = size.height - ((v - lo) / vSpan).toFloat().coerceIn(0f, 1f) * size.height
                                Offset(x, y)
                            }
                            if (pts.size >= 2) {
                                val path = Path()
                                pts.forEachIndexed { idx, pt ->
                                    if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                                }
                                drawPath(path, series.color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            } else if (pts.size == 1) {
                                drawCircle(series.color, 4.dp.toPx(), pts[0])
                            }

                            val targetTs = hoveredTsMs
                            if (targetTs != null) {
                                val gx = if (maxTs <= minTs) size.width / 2f else ((targetTs - minTs).toDouble() / spanTs).toFloat().coerceIn(0f, 1f) * size.width
                                drawLine(colors.textSecondary.copy(alpha = 0.45f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1.1.dp.toPx())
                                val nearest = findNearestPoint(series.points, targetTs)
                                if (nearest != null) {
                                    val nx = if (maxTs <= minTs) size.width / 2f else ((nearest.first - minTs).toDouble() / spanTs).toFloat().coerceIn(0f, 1f) * size.width
                                    val ny = size.height - ((nearest.second - lo) / vSpan).toFloat().coerceIn(0f, 1f) * size.height
                                    drawCircle(haloColor, 5.dp.toPx(), Offset(nx, ny))
                                    drawCircle(series.color, 3.4.dp.toPx(), Offset(nx, ny))
                                }
                            }
                        }
                    }
                }
            }
        }

        AlignedTimeAxisRow(minTs = minTs, maxTs = maxTs, leftOffsetDp = 64, timeFmt = timeFmt)
    }
}

@Composable
private fun AlignedTimeAxisRow(
    minTs: Long,
    maxTs: Long,
    leftOffsetDp: Int,
    timeFmt: SimpleDateFormat,
) {
    val colors = Fluent2Theme.colors
    val ticks = remember(minTs, maxTs) {
        if (maxTs <= minTs) {
            listOf(minTs)
        } else {
            val step = (maxTs - minTs) / 4.0
            (0..4).map { i -> (minTs + i * step).roundToLong() }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = leftOffsetDp.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ticks.forEach { ts ->
            Text(
                text = timeFmt.format(Date(ts)),
                style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun CompareSummaryTableCard(seriesList: List<CompareSeries>) {
    val colors = Fluent2Theme.colors
    FluentCard(modifier = Modifier.fillMaxWidth()) {
        FluentSectionLabel(title = "各对比指标区间统计")
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(Fluent2Theme.shapes.control)
                .background(colors.subtleSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text("指标", style = Fluent2Theme.typography.caption, color = colors.textSecondary, modifier = Modifier.weight(2f))
            Text("样本", style = Fluent2Theme.typography.caption, color = colors.textSecondary, modifier = Modifier.weight(0.7f))
            Text("最小值", style = Fluent2Theme.typography.caption, color = colors.textSecondary, modifier = Modifier.weight(1f))
            Text("均值", style = Fluent2Theme.typography.caption, color = colors.textSecondary, modifier = Modifier.weight(1f))
            Text("最大值", style = Fluent2Theme.typography.caption, color = colors.textSecondary, modifier = Modifier.weight(1f))
            Text("首 → 末变化", style = Fluent2Theme.typography.caption, color = colors.textSecondary, modifier = Modifier.weight(1.4f))
        }

        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            seriesList.forEach { s ->
                val vals = s.points.map { it.second }
                val first = vals.first()
                val last = vals.last()
                val delta = last - first
                val fmt = { v: Double -> "${String.format(Locale.US, "%.${s.metric.decimals}f", v)} ${s.metric.unit}".trim() }
                val sign = if (delta >= 0) "+" else "-"
                val deltaStr = "${fmt(first)} → ${fmt(last)} ($sign${String.format(Locale.US, "%.${s.metric.decimals}f", abs(delta))})"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Fluent2Theme.shapes.control)
                        .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(2f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(s.color))
                        Text(s.metric.label, style = Fluent2Theme.typography.bodyStrong, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${vals.size}", style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"), color = colors.textSecondary, modifier = Modifier.weight(0.7f))
                    Text(fmt(vals.min()), style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"), color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Text(fmt(vals.average()), style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"), color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Text(fmt(vals.max()), style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"), color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Text(deltaStr, style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"), color = s.color, modifier = Modifier.weight(1.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun EmptyComparePlaceholder(message: String) {
    val colors = Fluent2Theme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = message, style = Fluent2Theme.typography.body, color = colors.textSecondary)
    }
}

@Composable
private fun <T> SegmentedPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val colors = Fluent2Theme.colors
    Row(
        modifier = Modifier
            .clip(Fluent2Theme.shapes.control)
            .background(colors.cardSurface)
            .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val isSel = value == selected
            Box(
                modifier = Modifier
                    .clip(Fluent2Theme.shapes.control)
                    .background(if (isSel) colors.brandTint else Color.Transparent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = label,
                    style = Fluent2Theme.typography.caption,
                    color = if (isSel) colors.brandPrimary else colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun FilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    Box(
        modifier = Modifier
            .clip(Fluent2Theme.shapes.pill)
            .background(if (selected) colors.brandTint else colors.cardSurface)
            .border(1.dp, if (selected) colors.brandPrimary else colors.strokeDefault, Fluent2Theme.shapes.pill)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text = text, style = Fluent2Theme.typography.caption, color = if (selected) colors.brandPrimary else colors.textPrimary)
    }
}

@Composable
private fun PresetChip(text: String, onClick: () -> Unit) {
    val colors = Fluent2Theme.colors
    Box(
        modifier = Modifier
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(text = text, style = Fluent2Theme.typography.caption, color = colors.textPrimary)
    }
}

private fun findNearestPoint(points: List<Pair<Long, Double>>, targetTs: Long): Pair<Long, Double>? {
    if (points.isEmpty()) return null
    var lo = 0
    var hi = points.lastIndex
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (points[mid].first < targetTs) {
            lo = mid + 1
        } else {
            hi = mid
        }
    }
    if (lo == 0) return points[0]
    val prev = points[lo - 1]
    val curr = points[lo]
    return if (abs(prev.first - targetTs) <= abs(curr.first - targetTs)) prev else curr
}

private fun findNearestStageTag(stageTagsByTs: Map<Long, String>, targetTs: Long): String? {
    if (stageTagsByTs.isEmpty()) return null
    return stageTagsByTs.minByOrNull { abs(it.key - targetTs) }?.value
}

private fun formatDurationShort(totalSec: Long): String {
    if (totalSec <= 0L) return "单点"
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hours > 0L -> "${hours}小时${mins}分"
        mins > 0L -> "${mins}分${secs}秒"
        else -> "${secs}秒"
    }
}
