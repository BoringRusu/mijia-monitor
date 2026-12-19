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

    @Test
    fun `appendSampleOnly appends single lines and prunes on interval`() {
        val store = LocalTelemetryHistoryStore(
            historyDir = tempFolder.root,
            pruneIntervalMs = 60_000L,
        )
        val device = MijiaDevice(did = "100000002", name = "客厅空调", model = "xiaomi.aircondition.m27", isOnline = true)

        fun snapAt(temp: Double, ts: Long): AirConditionerSnapshot {
            return AirConditionerSnapshot(
                device = device,
                specDescription = "Air Conditioner",
                isOn = true,
                targetTemperature = 22.0,
                indoorTemperature = temp,
                modeText = "Cool",
                fanLevelText = "Auto",
                verticalSwing = false,
                horizontalSwing = false,
                heaterOn = false,
                ecoOn = false,
                powerWatts = 320.0,
                energyKwh = 100.0,
                faultCode = 0,
                faultDescription = null,
                healthStatus = AcHealthStatus.NORMAL,
                allReadableProperties = emptyList(),
                updatedAtMs = ts,
            )
        }

        val base = 1_800_000_000_000L
        val expired = base - 8L * 86_400_000L
        val t1 = base
        val s1 = snapAt(23.5, t1)
        // First append sets lastPruneMsByDid = t1
        val sample1 = store.appendSampleOnly(device.did, s1, HvacDiagnosticsCalculator.analyze(s1), t1)
        assertEquals(23.5, sample1.indoorTemp ?: -1.0, 0.001)

        // Append an expired JSONL line directly within prune interval: next append must not rewrite it yet
        val file = tempFolder.root.resolve("${device.did}.jsonl")
        file.appendText("""{"tsMs":$expired,"indoorTemp":17.0}""" + "\n", Charsets.UTF_8)
        assertEquals(2, file.readLines(Charsets.UTF_8).count { it.isNotBlank() })

        // Within prune interval: raw line appended without pruning
        val t2 = base + 20_000L
        val s2 = snapAt(24.0, t2)
        val sample2 = store.appendSampleOnly(device.did, s2, HvacDiagnosticsCalculator.analyze(s2), t2)
        assertEquals(24.0, sample2.indoorTemp ?: -1.0, 0.001)
        assertEquals(3, file.readLines(Charsets.UTF_8).count { it.isNotBlank() })

        // Past prune interval: expired entry gets pruned automatically
        val t3 = base + 70_000L
        val s3 = snapAt(24.2, t3)
        store.appendSampleOnly(device.did, s3, HvacDiagnosticsCalculator.analyze(s3), t3)

        val rawLinesAfterPrune = file.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        assertEquals(3, rawLinesAfterPrune.size)

        val loaded = store.loadSamples(device.did, nowMs = t3)
        assertEquals(3, loaded.size)
        assertEquals(23.5, loaded[0].indoorTemp ?: -1.0, 0.001)
        assertEquals(24.0, loaded[1].indoorTemp ?: -1.0, 0.001)
        assertEquals(24.2, loaded[2].indoorTemp ?: -1.0, 0.001)
    }
}
