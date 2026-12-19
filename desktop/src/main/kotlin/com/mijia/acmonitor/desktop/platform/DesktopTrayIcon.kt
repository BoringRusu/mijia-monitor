package com.mijia.acmonitor.desktop.platform

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class TrayVisualState {
    IDLE,
    LOCAL_HISTORY,
    CSV_RECORDING,
}

/**
 * Generates crisp Fluent 2-styled window and Windows notification area icons
 * with live recording status badges, plus safe Windows tooltip strings.
 */
object DesktopTrayIcon {

    private const val MAX_TOOLTIP_LENGTH = 120

    private val FLUENT_BLUE = Color(0x0F, 0x6C, 0xBD)
    private val FLUENT_BLUE_BORDER = Color(0x47, 0x9E, 0xF5, 190)
    private val BADGE_GREEN = Color(0x16, 0xA3, 0x4A)
    private val BADGE_RED = Color(0xDC, 0x26, 0x26)

    fun renderBufferedImage(state: TrayVisualState, sizePx: Int = 64): BufferedImage {
        val image = BufferedImage(sizePx, sizePx, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

            val pad = sizePx * 0.06
            val bgSize = sizePx - pad * 2
            val arc = sizePx * 0.24

            // Fluent Communication Blue rounded-square base
            g.color = FLUENT_BLUE
            g.fill(RoundRectangle2D.Double(pad, pad, bgSize, bgSize, arc, arc))

            // Subtle highlight border for dark/light taskbar contrast
            g.color = FLUENT_BLUE_BORDER
            g.stroke = BasicStroke((sizePx * 0.03f).coerceAtLeast(1f))
            g.draw(RoundRectangle2D.Double(pad, pad, bgSize, bgSize, arc, arc))

            // Minimalist white snowflake / AC emblem
            val cx = sizePx / 2.0
            val cy = sizePx / 2.0
            val outerR = sizePx * 0.28
            val branchStart = sizePx * 0.17
            val branchLen = sizePx * 0.085
            val centerRingR = sizePx * 0.065

            g.color = Color.WHITE
            g.stroke = BasicStroke(
                (sizePx * 0.055f).coerceAtLeast(1.5f),
                BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND,
            )

            for (i in 0 until 6) {
                val angle = (i * 60.0 - 90.0) * PI / 180.0
                val dx = cos(angle)
                val dy = sin(angle)
                g.draw(
                    Line2D.Double(
                        cx + dx * centerRingR,
                        cy + dy * centerRingR,
                        cx + dx * outerR,
                        cy + dy * outerR,
                    ),
                )
                // Small chevron tips on each arm
                val bx = cx + dx * branchStart
                val by = cy + dy * branchStart
                val leftAngle = angle + PI / 4.0
                val rightAngle = angle - PI / 4.0
                g.draw(Line2D.Double(bx, by, bx + cos(leftAngle) * branchLen, by + sin(leftAngle) * branchLen))
                g.draw(Line2D.Double(bx, by, bx + cos(rightAngle) * branchLen, by + sin(rightAngle) * branchLen))
            }

            g.fill(Ellipse2D.Double(cx - centerRingR, cy - centerRingR, centerRingR * 2, centerRingR * 2))

            // Active status dot in bottom-right corner
            val dotColor = when (state) {
                TrayVisualState.IDLE -> null
                TrayVisualState.LOCAL_HISTORY -> BADGE_GREEN
                TrayVisualState.CSV_RECORDING -> BADGE_RED
            }
            if (dotColor != null) {
                val dotR = sizePx * 0.165
                val ringR = dotR + sizePx * 0.05
                val dotCx = sizePx - pad - dotR * 0.85
                val dotCy = sizePx - pad - dotR * 0.85

                g.color = Color.WHITE
                g.fill(Ellipse2D.Double(dotCx - ringR, dotCy - ringR, ringR * 2, ringR * 2))

                g.color = dotColor
                g.fill(Ellipse2D.Double(dotCx - dotR, dotCy - dotR, dotR * 2, dotR * 2))
            }
        } finally {
            g.dispose()
        }
        return image
    }

    fun createPainter(state: TrayVisualState, sizePx: Int = 64): Painter {
        return BitmapPainter(renderBufferedImage(state, sizePx).toComposeImageBitmap())
    }

    fun buildTooltip(
        deviceName: String?,
        indoorTempC: Double?,
        isRecordingCsv: Boolean,
        csvSampleCount: Int,
        isLocalHistoryEnabled: Boolean,
        localHistoryIntervalSec: Int,
        isEfficiencyModeActive: Boolean = false,
    ): String {
        val statusPart = when {
            isRecordingCsv -> "CSV录制中 (已采${csvSampleCount}条)"
            isLocalHistoryEnabled -> "后台记录中 (每${localHistoryIntervalSec}s)"
            else -> "就绪"
        }
        val cleanName = deviceName?.trim()?.takeIf { it.isNotEmpty() }
        val tempPart = indoorTempC?.let { String.format(Locale.US, "%.1f°C", it) }
        val deviceSuffix = when {
            cleanName != null && tempPart != null -> " · $cleanName $tempPart"
            cleanName != null -> " · $cleanName"
            tempPart != null -> " · $tempPart"
            else -> ""
        }
        val efficiencySuffix = if (isEfficiencyModeActive) " · 效率模式" else ""
        val full = "米家空调监测 · $statusPart$deviceSuffix$efficiencySuffix"
        return if (full.length <= MAX_TOOLTIP_LENGTH) full else full.take(MAX_TOOLTIP_LENGTH - 1) + "…"
    }
}
