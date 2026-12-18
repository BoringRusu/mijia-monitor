package com.mijia.acmonitor.desktop.platform

import com.mijia.acmonitor.data.mijia.AcHealthStatus
import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsCalculator
import com.mijia.acmonitor.data.mijia.MijiaDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalTelemetryHistoryStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `appendSample persists samples, prunes entries older than 7 days, and extracts series`() {
        val store = LocalTelemetryHistoryStore(historyDir = tempFolder.root)
        val device = MijiaDevice(did = "100000001", name = "卧室空调", model = "xiaomi.aircondition.m27", isOnline = true)

        fun snapAt(temp: Double, pipe: Double, freq: Double, watts: Double, ts: Long): AirConditionerSnapshot {
            return AirConditionerSnapshot(
                device = device,
                specDescription = "Air Conditioner",
                isOn = true,
                targetTemperature = 20.0,
                indoorTemperature = temp,
                modeText = "Heat",
                fanLevelText = "Auto",
                verticalSwing = false,
                horizontalSwing = false,
                heaterOn = false,
                ecoOn = false,
                powerWatts = watts,
                energyKwh = 1629.0,
                faultCode = 0,
                faultDescription = null,
                healthStatus = AcHealthStatus.NORMAL,
                allReadableProperties = emptyList(),
                updatedAtMs = ts,
                indoorPipeTemp = pipe,
                compressorFrequency = freq,
            )
        }

        val now = 1_800_000_000_000L
        val eightDaysAgo = now - 8L * 86_400_000L
        val threeHoursAgo = now - 3L * 3_600_000L
        val twentyMinutesAgo = now - 20L * 60_000L

        val oldSnap = snapAt(16.0, 29.0, 22.0, 300.0, eightDaysAgo)
        store.appendSample(device.did, oldSnap, HvacDiagnosticsCalculator.analyze(oldSnap), eightDaysAgo)

        val s1 = snapAt(18.5, 31.2, 26.0, 340.0, threeHoursAgo)
        store.appendSample(device.did, s1, HvacDiagnosticsCalculator.analyze(s1), threeHoursAgo)

        val s2 = snapAt(19.2, 32.8, 30.0, 390.0, twentyMinutesAgo)
        store.appendSample(device.did, s2, HvacDiagnosticsCalculator.analyze(s2), twentyMinutesAgo)

        val reloaded = store.loadSamples(device.did, nowMs = now)
        assertEquals(2, reloaded.size)
        assertEquals(18.5, reloaded[0].indoorTemp ?: -1.0, 0.001)
        assertEquals(19.2, reloaded[1].indoorTemp ?: -1.0, 0.001)

        val last30m = store.extractSeries(reloaded, LocalMetricKey.INDOOR_PIPE_TEMP, LocalHistoryRange.LAST_30M, nowMs = now)
        assertEquals(1, last30m.size)
        assertEquals(32.8, last30m[0].value ?: -1.0, 0.001)

        val last6h = store.extractSeries(reloaded, LocalMetricKey.COMPRESSOR_FREQ, LocalHistoryRange.LAST_6H, nowMs = now)
        assertEquals(2, last6h.size)
        assertEquals(26.0, last6h[0].value ?: -1.0, 0.001)
        assertEquals(30.0, last6h[1].value ?: -1.0, 0.001)

        store.clearDeviceHistory(device.did)
        assertTrue(store.loadSamples(device.did, nowMs = now).isEmpty())
    }
}
