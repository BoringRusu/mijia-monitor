package com.mijia.acmonitor.desktop.platform

import com.mijia.acmonitor.data.mijia.AcHealthStatus
import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsCalculator
import com.mijia.acmonitor.data.mijia.MijiaDevice
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TelemetryCsvRecorderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `createSessionFile writes UTF8 BOM, 43 headers, and sanitizes filename`() {
        val device = MijiaDevice(
            did = "12345",
            name = "客厅:空调/主机*#1",
            model = "xiaomi.aircondition.m9",
            isOnline = true,
            roomName = "客厅",
        )
        val file = TelemetryCsvRecorder.createSessionFile(
            device = device,
            baseDir = tempFolder.root,
            nowMs = 1_765_900_000_000L,
        )

        assertTrue(file.exists())
        assertTrue(file.name.startsWith("AC_"))
        assertTrue(file.name.endsWith(".csv"))
        assertFalse(file.name.contains(':'))
        assertFalse(file.name.contains('/'))
        assertFalse(file.name.contains('*'))

        val bytes = file.readBytes()
        assertTrue(bytes.size > 3)
        assertArrayEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()),
            bytes.copyOfRange(0, 3),
        )

        val headerLine = String(bytes.copyOfRange(3, bytes.size), Charsets.UTF_8).trimEnd('\r', '\n')
        val cols = headerLine.split(',')
        assertEquals(43, cols.size)
        assertEquals("采样时间", cols[0])
        assertEquals("实验阶段标签", cols[2])
        assertEquals("数据来源", cols[3])
        assertEquals("排气过热度估算(°C)", cols[22])
        assertEquals("故障码", cols[42])
    }

    @Test
    fun `appendSample writes rows with stage tag switching and CSV escaping`() {
        val device = MijiaDevice(
            did = "ac-1",
            name = "主卧\"空调,1号\"",
            model = "xiaomi.aircondition.m27",
            isOnline = true,
            roomName = "主卧",
        )
        val baseSnap = AirConditionerSnapshot(
            device = device,
            specDescription = "Air Conditioner",
            isOn = true,
            targetTemperature = 26.0,
            indoorTemperature = 27.4,
            modeText = "Cool",
            fanLevelText = "Auto",
            verticalSwing = true,
            horizontalSwing = false,
            heaterOn = false,
            ecoOn = false,
            powerWatts = 482.5,
            energyKwh = 12.34,
            faultCode = 0,
            faultDescription = null,
            healthStatus = AcHealthStatus.NORMAL,
            allReadableProperties = emptyList(),
            relativeHumidity = 55.0,
            indoorPipeTemp = 12.5,
            outdoorTemp = 34.0,
            outdoorPipeTemp = 42.0,
            outdoorExhaustTemp = 68.5,
            compressorFrequency = 46.0,
            outdoorVoltage = 228.5,
            outdoorCurrent = 2.21,
            expansionValve = 220,
            moduleTemp = 49.0,
            indoorFanSpeedRpm = 920,
            realIndoorFanLevel = "3档",
            outdoorFanLevel = "中风",
            fanPercent = 60,
            fourWayValveOn = false,
            isLiveDirectRead = true,
            hardwareUpdateTimeSec = 1_765_900_005L,
        )
        val ecoSnap = baseSnap.copy(
            ecoOn = true,
            powerWatts = 310.2,
            compressorFrequency = 28.0,
            expansionValve = 165,
        )

        val file = TelemetryCsvRecorder.createSessionFile(device, baseDir = tempFolder.root, nowMs = 1_765_900_000_000L)
        TelemetryCsvRecorder.appendSample(
            file = file,
            snapshot = baseSnap,
            diagnostics = HvacDiagnosticsCalculator.analyze(baseSnap),
            stageTag = "普通模式",
            sampleAtMs = 1_765_900_005_000L,
        )
        TelemetryCsvRecorder.appendSample(
            file = file,
            snapshot = ecoSnap,
            diagnostics = HvacDiagnosticsCalculator.analyze(ecoSnap),
            stageTag = "节能模式,26℃",
            sampleAtMs = 1_765_900_025_000L,
        )

        val content = String(file.readBytes().drop(3).toByteArray(), Charsets.UTF_8)
        val lines = content.trimEnd('\r', '\n').split("\r\n")
        assertEquals(3, lines.size)

        // Quoted CSV escaping for device name & stage tag with comma
        assertTrue(lines[1].contains("\"主卧\"\"空调,1号\"\"\""))
        assertTrue(lines[1].contains(",普通模式,实时直采,"))
        assertTrue(lines[1].contains(",482.5,"))
        assertTrue(lines[1].contains(",26.5,")) // Exhaust superheat: 68.5 - 42.0 = 26.5

        assertTrue(lines[2].contains(",\"节能模式,26℃\","))
        assertTrue(lines[2].contains(",310.2,"))
        assertTrue(lines[2].contains(",开,")) // ecoOn = true

        // Round-trip load 43-column CSV into LocalHistorySample list
        val loaded = TelemetryCsvRecorder.loadSamplesFromCsv(file)
        assertEquals("主卧\"空调,1号\"", loaded.deviceName)
        assertEquals(2, loaded.samples.size)
        assertEquals(1_765_900_005_000L, loaded.samples[0].tsMs)
        assertEquals(482.5, loaded.samples[0].activePowerW ?: -1.0, 0.01)
        assertEquals(46.0, loaded.samples[0].compressorFreq ?: -1.0, 0.01)
        assertEquals(220, loaded.samples[0].expansionValve)
        assertEquals("普通模式", loaded.stageTagsByTs[1_765_900_005_000L])
        assertEquals("节能模式,26℃", loaded.stageTagsByTs[1_765_900_025_000L])
        assertEquals(310.2, loaded.samples[1].activePowerW ?: -1.0, 0.01)
    }

    @Test
    fun `loadSamplesFromCsv supports legacy 42-column CSV without data source column`() {
        val legacyCsv = """
            采样时间,时间戳(ms),实验阶段标签,设备名称,房间,设备型号,开关,运行模式,节能模式(Eco),电辅热(设定),电辅热(实际输出),设定温度(°C),室内进风温度(°C),室内温差(°C),室内湿度(%),露点温度(°C),室外环境温度(°C),内机盘管温度(°C),内盘管进风温差(°C),外机盘管温度(°C),压缩机排气温度(°C),排气过热度估算(°C),外机结霜温差(°C),模块IPM温度(°C),模块温升(°C),压缩机频率(Hz),电子膨胀阀开度(步),电子膨胀阀开度(%),四通阀状态,内风机风速(档),内风机转速(RPM),内风机百分比(%),外风机档位,实测功率(W),估算有功功率(W),外机电压(V),外机电流(A),累计电量(kWh),累计运行时长(h),运行工况诊断,保护标志,故障码
            2026-12-17 19:59:44,1797508784429,普通模式,卧室空调,卧室,xiaomi.aircondition.m27,开,Heat (5),关,关,关,19.0,18.4,-0.6,45.0,6.3,3.9,31.1,12.7,2.5,42.8,11.7,1.4,20.0,16.1,24.0,70,14.6,开,Lever6 (6),1060,101,Lever3 (3),,337.9,220.0,1.60,,6901.80,低频省电巡航,P2.5 CLEAR (-11),0
        """.trimIndent()
        val f = tempFolder.newFile("legacy_42.csv")
        f.writeText(legacyCsv, Charsets.UTF_8)

        val ds = TelemetryCsvRecorder.loadSamplesFromCsv(f)
        assertEquals("卧室空调", ds.deviceName)
        assertEquals(1, ds.samples.size)
        val s = ds.samples[0]
        assertEquals(18.4, s.indoorTemp ?: -1.0, 0.01)
        assertEquals(31.1, s.indoorPipeTemp ?: -1.0, 0.01)
        assertEquals(42.8, s.outdoorExhaustTemp ?: -1.0, 0.01)
        assertEquals(24.0, s.compressorFreq ?: -1.0, 0.01)
        assertEquals(70, s.expansionValve)
        assertEquals(337.9, s.activePowerW ?: -1.0, 0.01)
        assertEquals("普通模式", ds.stageTagsByTs[1797508784429L])
    }
}
