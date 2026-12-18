package com.mijia.acmonitor.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.HistoryPoint
import com.mijia.acmonitor.desktop.platform.LocalHistoryRange
import com.mijia.acmonitor.desktop.platform.LocalHistorySample
import com.mijia.acmonitor.desktop.platform.LocalMetricKey
import com.mijia.acmonitor.desktop.platform.LocalTelemetryHistoryStore
import com.mijia.acmonitor.desktop.ui.theme.BadgeTone
import com.mijia.acmonitor.desktop.ui.theme.Fluent2Theme
import com.mijia.acmonitor.desktop.ui.theme.FluentBadge
import com.mijia.acmonitor.desktop.ui.theme.FluentCard
import com.mijia.acmonitor.desktop.ui.theme.FluentInfoTile
import com.mijia.acmonitor.desktop.ui.theme.FluentPrimaryButton
import com.mijia.acmonitor.desktop.ui.theme.FluentSecondaryButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

fun thermalColorForTemp(tempCelsius: Double): Color {
    return when {
        tempCelsius <= 12.0 -> Color(0xFF2B7DE9)
        tempCelsius <= 19.0 -> Color(0xFF18A4B8)
        tempCelsius <= 26.5 -> Color(0xFF2FA84F)
        tempCelsius <= 38.0 -> Color(0xFFE5951A)
        else -> Color(0xFFD9383A)
    }
}

@Composable
fun TemperatureSpectrumBar(
    indoorTemp: Double?,
    targetTemp: Double?,
    modifier: Modifier = Modifier,
) {
    val colors = Fluent2Theme.colors
    val minT = 14.0
    val maxT = 32.0
    val span = maxT - minT

    val indoorFrac = indoorTemp?.let { ((it - minT) / span).toFloat().coerceIn(0.02f, 0.98f) }
    val targetFrac = targetTemp?.let { ((it - minT) / span).toFloat().coerceIn(0.02f, 0.98f) }
    val dotColor = indoorTemp?.let { thermalColorForTemp(it) } ?: colors.brandPrimary
    val trackStroke = colors.cardSurface

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "温度色谱标尺",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            val legend = buildString {
                targetTemp?.let { append("竖线=设定 ${String.format(Locale.US, "%.1f", it)}°C") }
                if (targetTemp != null && indoorTemp != null) append(" · ")
                indoorTemp?.let { append("圆点=实测 ${String.format(Locale.US, "%.1f", it)}°C") }
            }
            if (legend.isNotBlank()) {
                Text(
                    text = legend,
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
        ) {
            val barHeight = 9.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

            drawRoundRect(
                brush = Brush.horizontalGradient(
                    0.00f to Color(0xFF2B7DE9),
                    0.28f to Color(0xFF18A4B8),
                    0.52f to Color(0xFF2FA84F),
                    0.76f to Color(0xFFE5951A),
                    1.00f to Color(0xFFD9383A),
                ),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = corner,
            )

            if (targetFrac != null) {
                val tx = size.width * targetFrac
                drawLine(
                    color = trackStroke,
                    start = Offset(tx, barTop - 3.dp.toPx()),
                    end = Offset(tx, barTop + barHeight + 3.dp.toPx()),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = colors.textPrimary,
                    start = Offset(tx, barTop - 2.5.dp.toPx()),
                    end = Offset(tx, barTop + barHeight + 2.5.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            if (indoorFrac != null) {
                val ix = size.width * indoorFrac
                val iy = size.height / 2f
                drawCircle(
                    color = trackStroke,
                    radius = 7.dp.toPx(),
                    center = Offset(ix, iy),
                )
                drawCircle(
                    color = dotColor,
                    radius = 4.8.dp.toPx(),
                    center = Offset(ix, iy),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("14°C 偏冷", style = Fluent2Theme.typography.caption, color = Color(0xFF2B7DE9))
            Text("23°C 舒适", style = Fluent2Theme.typography.caption, color = Color(0xFF2FA84F))
            Text("32°C 偏热", style = Fluent2Theme.typography.caption, color = Color(0xFFD9383A))
        }
    }
}

private data class HardwareTempBarEntry(
    val label: String,
    val temp: Double,
    val metricKey: LocalMetricKey,
)

@Composable
fun HardwareTempComparisonChart(
    snapshot: AirConditionerSnapshot,
    showTrendHint: Boolean,
    onClickMetric: (LocalMetricKey) -> Unit,
) {
    val colors = Fluent2Theme.colors
    val entries = remember(snapshot) {
        buildList {
            snapshot.outdoorTemp?.let { add(HardwareTempBarEntry("室外环境", it, LocalMetricKey.OUTDOOR_TEMP)) }
            snapshot.outdoorPipeTemp?.let { add(HardwareTempBarEntry("外机盘管", it, LocalMetricKey.OUTDOOR_PIPE_TEMP)) }
            snapshot.indoorPipeTemp?.let { add(HardwareTempBarEntry("室内盘管", it, LocalMetricKey.INDOOR_PIPE_TEMP)) }
            snapshot.moduleTemp?.let { add(HardwareTempBarEntry("电控模块", it, LocalMetricKey.MODULE_TEMP)) }
            snapshot.outdoorExhaustTemp?.let { add(HardwareTempBarEntry("压缩机排气", it, LocalMetricKey.OUTDOOR_EXHAUST_TEMP)) }
        }
    }
    if (entries.isEmpty()) return

    val minScale = min(-10.0, entries.minOf { it.temp } - 5.0)
    val maxScale = max(65.0, entries.maxOf { it.temp } + 5.0)
    val span = (maxScale - minScale).coerceAtLeast(10.0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "核心温度分布对比",
                style = Fluent2Theme.typography.caption,
                color = colors.textSecondary,
            )
            Text(
                text = if (showTrendHint) "点击任意项看本地曲线 ↗" else "冷媒 / 环温横向标尺",
                style = Fluent2Theme.typography.caption,
                color = colors.textTertiary,
            )
        }

        entries.forEach { entry ->
            val frac = ((entry.temp - minScale) / span).toFloat().coerceIn(0.06f, 1f)
            val barColor = thermalColorForTemp(entry.temp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Fluent2Theme.shapes.control)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onClickMetric(entry.metricKey) }
                    .padding(vertical = 3.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = entry.label,
                    style = Fluent2Theme.typography.caption,
                    color = colors.textPrimary,
                    modifier = Modifier.width(68.dp),
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(Fluent2Theme.shapes.pill)
                        .background(colors.strokeSubtle),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .fillMaxHeight()
                            .clip(Fluent2Theme.shapes.pill)
                            .background(barColor),
                    )
                }
                Text(
                    text = "${String.format(Locale.US, "%.1f", entry.temp)} °C",
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = barColor,
                    modifier = Modifier.width(54.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FluentInteractiveBarChart(
    points: List<HistoryPoint>,
    unit: String,
    barColor: Color,
    trackColor: Color,
    datePattern: String = "MM-dd",
    decimals: Int = 2,
    height: Dp = 148.dp,
) {
    val colors = Fluent2Theme.colors
    val density = LocalDensity.current
    val maxVal = (points.maxOfOrNull { it.value ?: 0.0 } ?: 1.0).coerceAtLeast(0.1)
    val midVal = maxVal / 2.0
    var hoveredIdx by remember(points) { mutableStateOf<Int?>(null) }
    var plotSize by remember { mutableStateOf(IntSize.Zero) }
    val dateFmt = remember(datePattern) { SimpleDateFormat(datePattern, Locale.getDefault()) }

    fun formatVal(v: Double): String = String.format(Locale.US, "%.${decimals}f", v)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Fluent2Theme.shapes.control)
            .background(trackColor)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(height),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Left Y-axis ticks
            Column(
                modifier = Modifier.width(44.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = formatVal(maxVal),
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                Text(
                    text = formatVal(midVal),
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                Text(
                    text = "0",
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }

            // Interactive plot area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { plotSize = it }
                    .onPointerEvent(PointerEventType.Move) { event ->
                        val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                        val w = plotSize.width.toFloat()
                        if (w > 0f && points.isNotEmpty()) {
                            val idx = ((pos.x / w) * points.size).toInt().coerceIn(0, points.lastIndex)
                            hoveredIdx = idx
                        }
                    }
                    .onPointerEvent(PointerEventType.Press) { event ->
                        val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                        val w = plotSize.width.toFloat()
                        if (w > 0f && points.isNotEmpty()) {
                            val idx = ((pos.x / w) * points.size).toInt().coerceIn(0, points.lastIndex)
                            hoveredIdx = idx
                        }
                    }
                    .onPointerEvent(PointerEventType.Exit) {
                        hoveredIdx = null
                    },
            ) {
                val gridColor = colors.strokeDefault.copy(alpha = 0.7f)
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

                    val count = points.size.coerceAtLeast(1)
                    val gap = if (count > 18) 2.5.dp.toPx() else 6.dp.toPx()
                    val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
                    points.forEachIndexed { idx, pt ->
                        val v = (pt.value ?: 0.0).coerceAtLeast(0.0)
                        val h = size.height * (v / maxVal).toFloat().coerceIn(0.03f, 1f)
                        val left = idx * (barWidth + gap)
                        val isHovered = idx == hoveredIdx
                        if (isHovered) {
                            drawRect(
                                color = barColor.copy(alpha = 0.12f),
                                topLeft = Offset((left - gap / 2f).coerceAtLeast(0f), 0f),
                                size = Size(barWidth + gap, size.height),
                            )
                        }
                        drawRoundRect(
                            color = if (isHovered) barColor else barColor.copy(alpha = 0.82f),
                            topLeft = Offset(left, size.height - h),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }
                }

                val hIdx = hoveredIdx
                if (hIdx != null && hIdx in points.indices && plotSize.width > 0) {
                    val pt = points[hIdx]
                    val dateLabel = dateFmt.format(Date(pt.timestampSec * 1000L))
                    val valLabel = pt.value?.let { "${formatVal(it)} $unit".trim() } ?: pt.rawText
                    val tipWidthPx = with(density) { 128.dp.toPx() }
                    val centerFrac = (hIdx + 0.5f) / points.size.coerceAtLeast(1)
                    val desiredX = (plotSize.width * centerFrac - tipWidthPx / 2f)
                        .coerceIn(0f, max(0f, plotSize.width - tipWidthPx))

                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(desiredX.roundToInt(), 4) }
                            .widthIn(min = 110.dp),
                        shape = Fluent2Theme.shapes.control,
                        color = colors.elevatedSurface,
                        shadowElevation = 4.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.brandPrimary),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text(dateLabel, style = Fluent2Theme.typography.caption, color = colors.textSecondary)
                            Text(valLabel, style = Fluent2Theme.typography.metricMedium, color = colors.brandPrimary)
                        }
                    }
                }
            }
        }

        // Bottom X-axis date ticks
        if (points.isNotEmpty()) {
            val labelIndices = remember(points) { pickEvenlySpacedIndices(points.size, maxLabels = 5) }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 50.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                labelIndices.forEach { idx ->
                    Text(
                        text = dateFmt.format(Date(points[idx].timestampSec * 1000L)),
                        style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FluentInteractiveLineChart(
    points: List<HistoryPoint>,
    unit: String,
    lineColor: Color,
    gridColor: Color,
    timePattern: String = "MM-dd HH:mm",
    decimals: Int = 1,
    height: Dp = 156.dp,
) {
    val colors = Fluent2Theme.colors
    val density = LocalDensity.current
    val validPairs = remember(points) {
        points.mapIndexedNotNull { _, p -> p.value?.let { p to it } }
    }
    if (validPairs.isEmpty()) return

    val rawMin = validPairs.minOf { it.second }
    val rawMax = validPairs.maxOf { it.second }
    val pad = ((rawMax - rawMin) * 0.1).coerceAtLeast(if (decimals >= 2) 0.05 else 0.5)
    val minV = rawMin - pad
    val maxV = rawMax + pad
    val midV = (minV + maxV) / 2.0
    val span = (maxV - minV).coerceAtLeast(0.1)

    var hoveredIdx by remember(validPairs) { mutableStateOf<Int?>(null) }
    var plotSize by remember { mutableStateOf(IntSize.Zero) }
    val timeFmt = remember(timePattern) { SimpleDateFormat(timePattern, Locale.getDefault()) }

    fun formatVal(v: Double): String = String.format(Locale.US, "%.${decimals}f", v)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Fluent2Theme.shapes.control)
            .background(colors.subtleSurface)
            .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(height),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(
                modifier = Modifier.width(46.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = formatVal(maxV),
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                Text(
                    text = formatVal(midV),
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                Text(
                    text = formatVal(minV),
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { plotSize = it }
                    .onPointerEvent(PointerEventType.Move) { event ->
                        val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                        val w = plotSize.width.toFloat()
                        if (w > 0f && validPairs.isNotEmpty()) {
                            val idx = if (validPairs.size == 1) {
                                0
                            } else {
                                ((pos.x / w) * (validPairs.size - 1)).roundToInt().coerceIn(0, validPairs.lastIndex)
                            }
                            hoveredIdx = idx
                        }
                    }
                    .onPointerEvent(PointerEventType.Press) { event ->
                        val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                        val w = plotSize.width.toFloat()
                        if (w > 0f && validPairs.isNotEmpty()) {
                            val idx = if (validPairs.size == 1) {
                                0
                            } else {
                                ((pos.x / w) * (validPairs.size - 1)).roundToInt().coerceIn(0, validPairs.lastIndex)
                            }
                            hoveredIdx = idx
                        }
                    }
                    .onPointerEvent(PointerEventType.Exit) {
                        hoveredIdx = null
                    },
            ) {
                val dashColor = gridColor.copy(alpha = 0.85f)
                val dotHalo = colors.cardSurface
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    listOf(0f, size.height * 0.5f, size.height - 1f).forEach { y ->
                        drawLine(
                            color = dashColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f,
                            pathEffect = dash,
                        )
                    }

                    val count = validPairs.size
                    val pts = validPairs.mapIndexed { idx, (_, v) ->
                        val x = if (count <= 1) size.width / 2f else (idx.toFloat() / (count - 1)) * size.width
                        val y = size.height - ((v - minV) / span).toFloat().coerceIn(0f, 1f) * size.height
                        Offset(x, y)
                    }

                    if (pts.size >= 2) {
                        val linePath = Path()
                        val fillPath = Path()
                        pts.forEachIndexed { idx, pt ->
                            if (idx == 0) {
                                linePath.moveTo(pt.x, pt.y)
                                fillPath.moveTo(pt.x, size.height)
                                fillPath.lineTo(pt.x, pt.y)
                            } else {
                                linePath.lineTo(pt.x, pt.y)
                                fillPath.lineTo(pt.x, pt.y)
                            }
                        }
                        fillPath.lineTo(pts.last().x, size.height)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                0f to lineColor.copy(alpha = 0.22f),
                                1f to lineColor.copy(alpha = 0.0f),
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    } else if (pts.size == 1) {
                        drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = pts[0])
                    }

                    val hIdx = hoveredIdx
                    if (hIdx != null && hIdx in pts.indices) {
                        val p = pts[hIdx]
                        drawLine(
                            color = lineColor.copy(alpha = 0.45f),
                            start = Offset(p.x, 0f),
                            end = Offset(p.x, size.height),
                            strokeWidth = 1.2.dp.toPx(),
                        )
                        drawCircle(color = dotHalo, radius = 6.dp.toPx(), center = p)
                        drawCircle(color = lineColor, radius = 4.2.dp.toPx(), center = p)
                    }
                }

                val hIdx = hoveredIdx
                if (hIdx != null && hIdx in validPairs.indices && plotSize.width > 0) {
                    val (pt, valNum) = validPairs[hIdx]
                    val timeLabel = timeFmt.format(Date(pt.timestampSec * 1000L))
                    val valLabel = "${formatVal(valNum)} $unit".trim()
                    val tipWidthPx = with(density) { 136.dp.toPx() }
                    val frac = if (validPairs.size <= 1) 0.5f else hIdx.toFloat() / (validPairs.size - 1)
                    val desiredX = (plotSize.width * frac - tipWidthPx / 2f)
                        .coerceIn(0f, max(0f, plotSize.width - tipWidthPx))

                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(desiredX.roundToInt(), 4) }
                            .widthIn(min = 120.dp),
                        shape = Fluent2Theme.shapes.control,
                        color = colors.elevatedSurface,
                        shadowElevation = 4.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, lineColor),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text(timeLabel, style = Fluent2Theme.typography.caption, color = colors.textSecondary)
                            Text(valLabel, style = Fluent2Theme.typography.metricMedium, color = lineColor)
                        }
                    }
                }
            }
        }

        val labelIndices = remember(validPairs) { pickEvenlySpacedIndices(validPairs.size, maxLabels = 5) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 52.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            labelIndices.forEach { idx ->
                Text(
                    text = timeFmt.format(Date(validPairs[idx].first.timestampSec * 1000L)),
                    style = Fluent2Theme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
fun MetricHistoryDialog(
    metric: LocalMetricKey,
    deviceName: String,
    samples: List<LocalHistorySample>,
    range: LocalHistoryRange,
    isRecordingEnabled: Boolean,
    onSelectRange: (LocalHistoryRange) -> Unit,
    onEnableRecording: () -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Fluent2Theme.colors
    val store = remember { LocalTelemetryHistoryStore(java.io.File(".")) }
    val series = remember(samples, metric, range) {
        store.extractSeries(samples, metric, range)
    }
    val values = remember(series) { series.mapNotNull { it.value } }
    val timeFmt = remember(range) {
        when (range) {
            LocalHistoryRange.LAST_30M, LocalHistoryRange.LAST_2H -> "HH:mm:ss"
            LocalHistoryRange.LAST_6H, LocalHistoryRange.LAST_24H -> "MM-dd HH:mm"
            LocalHistoryRange.LAST_7D -> "MM-dd HH:mm"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FluentCard(
            modifier = Modifier.widthIn(min = 660.dp, max = 760.dp).padding(16.dp),
            borderColor = colors.brandPrimary,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${metric.label} · 本地趋势",
                            style = Fluent2Theme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        FluentBadge(
                            text = if (isRecordingEnabled) "记录已开启" else "仅实时模式",
                            tone = if (isRecordingEnabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL,
                        )
                    }
                    Text(
                        text = "$deviceName · 自动留存近 7 天本机数据",
                        style = Fluent2Theme.typography.caption,
                        color = colors.textSecondary,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(Fluent2Theme.shapes.control)
                        .background(colors.subtleSurface)
                        .border(1.dp, colors.strokeDefault, Fluent2Theme.shapes.control)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", style = Fluent2Theme.typography.bodyStrong, color = colors.textSecondary)
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LocalHistoryRange.entries.forEach { item ->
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
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onSelectRange(item) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = item.label,
                                style = Fluent2Theme.typography.caption,
                                color = if (selected) colors.brandPrimary else colors.textPrimary,
                            )
                        }
                    }
                }

                if (samples.isNotEmpty()) {
                    Text(
                        text = "清空记录",
                        style = Fluent2Theme.typography.caption,
                        color = colors.dangerText,
                        modifier = Modifier
                            .clip(Fluent2Theme.shapes.control)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onClearHistory)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (values.isNotEmpty()) {
                val fmt = { v: Double -> "${String.format(Locale.US, "%.${metric.decimals}f", v)} ${metric.unit}".trim() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FluentInfoTile("样本数", "${values.size} 条", modifier = Modifier.weight(1f))
                    FluentInfoTile("最小值", fmt(values.min()), modifier = Modifier.weight(1f))
                    FluentInfoTile("平均值", fmt(values.average()), modifier = Modifier.weight(1f))
                    FluentInfoTile("最大值", fmt(values.max()), modifier = Modifier.weight(1f))
                    FluentInfoTile("最新值", fmt(values.last()), valueColor = colors.brandPrimary, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                FluentInteractiveLineChart(
                    points = series,
                    unit = metric.unit,
                    lineColor = colors.brandPrimary,
                    gridColor = colors.strokeDefault,
                    timePattern = timeFmt,
                    decimals = metric.decimals,
                    height = 225.dp,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(Fluent2Theme.shapes.control)
                        .background(colors.subtleSurface)
                        .border(1.dp, colors.strokeSubtle, Fluent2Theme.shapes.control)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (isRecordingEnabled) {
                                "${range.label}内暂无「${metric.label}」历史点，请稍候等待下一次自动采集..."
                            } else {
                                "本地趋势记录当前为关闭状态，开启后将在停留软件期间持续记录并留存近 7 天变化曲线"
                            },
                            style = Fluent2Theme.typography.body,
                            color = colors.textSecondary,
                        )
                        if (!isRecordingEnabled) {
                            FluentPrimaryButton(
                                text = "立即开启本地趋势记录",
                                onClick = onEnableRecording,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "提示：移动鼠标到曲线上可查看精确时刻与数值；关闭「本地趋势记录」或关闭软件即停止采集。",
                    style = Fluent2Theme.typography.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                FluentSecondaryButton(text = "关闭", onClick = onDismiss)
            }
        }
    }
}

private fun pickEvenlySpacedIndices(size: Int, maxLabels: Int): List<Int> {
    if (size <= 0) return emptyList()
    if (size <= maxLabels) return (0 until size).toList()
    val step = (size - 1).toDouble() / (maxLabels - 1)
    return (0 until maxLabels).map { i -> (i * step).roundToInt().coerceIn(0, size - 1) }.distinct()
}
