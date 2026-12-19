package com.mijia.acmonitor.desktop.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage

class DesktopTrayIconTest {

    @Test
    fun renderBufferedImage_producesDistinctBadgePixelsPerState() {
        val idle = DesktopTrayIcon.renderBufferedImage(TrayVisualState.IDLE, sizePx = 64)
        val localHistory = DesktopTrayIcon.renderBufferedImage(TrayVisualState.LOCAL_HISTORY, sizePx = 64)
        val csvRecording = DesktopTrayIcon.renderBufferedImage(TrayVisualState.CSV_RECORDING, sizePx = 64)

        listOf(idle, localHistory, csvRecording).forEach { img ->
            assertEquals(64, img.width)
            assertEquals(64, img.height)
            assertEquals(BufferedImage.TYPE_INT_ARGB, img.type)
        }

        // Bottom-right badge region should differ between IDLE, green dot, and red dot
        val sampleX = 51
        val sampleY = 51
        val idleRgb = idle.getRGB(sampleX, sampleY)
        val historyRgb = localHistory.getRGB(sampleX, sampleY)
        val recordingRgb = csvRecording.getRGB(sampleX, sampleY)

        assertNotEquals(idleRgb, historyRgb)
        assertNotEquals(idleRgb, recordingRgb)
        assertNotEquals(historyRgb, recordingRgb)

        // Green dot should be green-dominant; red dot should be red-dominant
        val hG = (historyRgb shr 8) and 0xFF
        val hR = (historyRgb shr 16) and 0xFF
        assertTrue("Expected green-dominant local history dot", hG > hR)

        val rR = (recordingRgb shr 16) and 0xFF
        val rG = (recordingRgb shr 8) and 0xFF
        assertTrue("Expected red-dominant CSV recording dot", rR > rG)
    }

    @Test
    fun buildTooltip_formatsStatesAndTruncatesLongNames() {
        val csvTip = DesktopTrayIcon.buildTooltip(
            deviceName = "卧室空调",
            indoorTempC = 24.5,
            isRecordingCsv = true,
            csvSampleCount = 12,
            isLocalHistoryEnabled = true,
            localHistoryIntervalSec = 30,
        )
        assertTrue(csvTip.contains("CSV录制中"))
        assertTrue(csvTip.contains("12条"))
        assertTrue(csvTip.contains("卧室空调"))
        assertTrue(csvTip.contains("24.5°C"))

        val historyTip = DesktopTrayIcon.buildTooltip(
            deviceName = "客厅空调",
            indoorTempC = 23.0,
            isRecordingCsv = false,
            csvSampleCount = 0,
            isLocalHistoryEnabled = true,
            localHistoryIntervalSec = 60,
        )
        assertTrue(historyTip.contains("后台记录中"))
        assertTrue(historyTip.contains("60s"))

        val idleTip = DesktopTrayIcon.buildTooltip(
            deviceName = null,
            indoorTempC = null,
            isRecordingCsv = false,
            csvSampleCount = 0,
            isLocalHistoryEnabled = false,
            localHistoryIntervalSec = 30,
        )
        assertEquals("米家空调监测 · 就绪", idleTip)

        val longTip = DesktopTrayIcon.buildTooltip(
            deviceName = "超长测试设备名称".repeat(30),
            indoorTempC = 25.1,
            isRecordingCsv = true,
            csvSampleCount = 999,
            isLocalHistoryEnabled = false,
            localHistoryIntervalSec = 15,
            isEfficiencyModeActive = true,
        )
        assertTrue("Tooltip length must stay <= 120, was ${longTip.length}", longTip.length <= 120)
        assertTrue(longTip.endsWith("…"))

        val efficiencyTip = DesktopTrayIcon.buildTooltip(
            deviceName = "书房空调",
            indoorTempC = 22.5,
            isRecordingCsv = false,
            csvSampleCount = 0,
            isLocalHistoryEnabled = true,
            localHistoryIntervalSec = 30,
            isEfficiencyModeActive = true,
        )
        assertTrue("Expected efficiency mode label in tooltip: $efficiencyTip", efficiencyTip.contains("效率模式"))
        assertTrue(efficiencyTip.length <= 120)
    }
}
