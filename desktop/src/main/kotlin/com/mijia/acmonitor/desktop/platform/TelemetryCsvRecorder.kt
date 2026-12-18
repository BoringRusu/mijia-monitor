package com.mijia.acmonitor.desktop.platform

import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsResult
import com.mijia.acmonitor.data.mijia.MijiaDevice
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CsvLoadedDataset(
    val file: File,
    val deviceName: String,
    val samples: List<LocalHistorySample>,
    val stageTagsByTs: Map<Long, String>,
)

/**
 * Streams real-time MIoT air conditioner snapshots into UTF-8 (BOM) CSV files
 * ready for Excel inspection or AI thermodynamic/efficiency comparison.
 */
object TelemetryCsvRecorder {

    val CSV_HEADERS: List<String> = listOf(
        "采样时间",
        "时间戳(ms)",
        "实验阶段标签",
        "数据来源",
        "设备名称",
        "房间",
        "设备型号",
        "开关",
        "运行模式",
        "节能模式(Eco)",
        "电辅热(设定)",
        "电辅热(实际输出)",
        "设定温度(°C)",
        "室内进风温度(°C)",
        "室内温差(°C)",
        "室内湿度(%)",
        "露点温度(°C)",
        "室外环境温度(°C)",
        "内机盘管温度(°C)",
        "内盘管进风温差(°C)",
        "外机盘管温度(°C)",
        "压缩机排气温度(°C)",
        "排气过热度估算(°C)",
        "外机结霜温差(°C)",
        "模块IPM温度(°C)",
        "模块温升(°C)",
        "压缩机频率(Hz)",
        "电子膨胀阀开度(步)",
        "电子膨胀阀开度(%)",
        "四通阀状态",
        "内风机风速(档)",
        "内风机转速(RPM)",
        "内风机百分比(%)",
        "外风机档位",
        "实测功率(W)",
        "估算有功功率(W)",
        "外机电压(V)",
        "外机电流(A)",
        "累计电量(kWh)",
        "累计运行时长(h)",
        "运行工况诊断",
        "保护标志",
        "故障码",
    )

    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    fun defaultRecordingsDir(): File {
        val docsDir = File(System.getProperty("user.home"), "Documents")
        val target = if (docsDir.exists() && docsDir.isDirectory) {
            File(docsDir, "MijiaACMonitor_Logs")
        } else {
            val base = System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home")
            File(base, "MijiaACMonitorDesktop/recordings")
        }
        if (!target.exists()) {
            target.mkdirs()
        }
        return target
    }

    fun sanitizeFilenamePart(raw: String): String {
        val cleaned = raw
            .replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "_")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(32)
            .trimEnd('_', '-', ' ')
        return cleaned.ifEmpty { "AC" }
    }

    fun createSessionFile(
        device: MijiaDevice,
        baseDir: File = defaultRecordingsDir(),
        nowMs: Long = System.currentTimeMillis(),
    ): File {
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMs))
        val safeName = sanitizeFilenamePart(device.name)
        val file = File(baseDir, "AC_${safeName}_$stamp.csv")
        val headerLine = CSV_HEADERS.joinToString(",") { escapeCsv(it) } + "\r\n"
        FileOutputStream(file, false).use { out ->
            out.write(UTF8_BOM)
            out.write(headerLine.toByteArray(Charsets.UTF_8))
            out.flush()
        }
        return file
    }

    fun appendSample(
        file: File,
        snapshot: AirConditionerSnapshot,
        diagnostics: HvacDiagnosticsResult,
        stageTag: String,
        sampleAtMs: Long = System.currentTimeMillis(),
    ) {
        val timeText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(sampleAtMs))
        val dev = snapshot.device
        val fanGear = snapshot.realIndoorFanLevel ?: snapshot.fanLevelText.orEmpty()
        val faultStr = snapshot.faultCode?.let { code ->
            val desc = snapshot.faultDescription?.takeIf { it.isNotBlank() }
            if (desc != null && code != 0) "$code ($desc)" else code.toString()
        }.orEmpty()
        val protectionStr = snapshot.protectionFlagText ?: snapshot.protectionFlagCode?.toString().orEmpty()

        val row = listOf(
            timeText,
            sampleAtMs.toString(),
            stageTag.trim(),
            if (snapshot.isLiveDirectRead) "实时直采" else "云端缓存/模拟",
            dev.name,
            dev.roomName,
            dev.model,
            formatBool(snapshot.isOn),
            snapshot.modeText.orEmpty(),
            formatBool(snapshot.ecoOn),
            formatBool(snapshot.heaterOn),
            formatBool(snapshot.realHeaterOn),
            formatDouble(snapshot.targetTemperature, 1),
            formatDouble(snapshot.indoorTemperature, 1),
            formatDouble(snapshot.temperatureDelta, 1),
            formatDouble(snapshot.relativeHumidity, 1),
            formatDouble(diagnostics.effectiveDewPointTemp, 1),
            formatDouble(snapshot.outdoorTemp, 1),
            formatDouble(snapshot.indoorPipeTemp, 1),
            formatDouble(snapshot.indoorCoilDeltaTemp, 1),
            formatDouble(snapshot.outdoorPipeTemp, 1),
            formatDouble(snapshot.outdoorExhaustTemp, 1),
            formatDouble(diagnostics.exhaustSuperheatDelta, 1),
            formatDouble(diagnostics.outdoorFrostDelta, 1),
            formatDouble(snapshot.moduleTemp, 1),
            formatDouble(diagnostics.ipmTempRise, 1),
            formatDouble(snapshot.compressorFrequency, 1),
            snapshot.expansionValve?.toString().orEmpty(),
            formatDouble(diagnostics.eevPercent, 1),
            formatBool(snapshot.fourWayValveOn),
            fanGear,
            snapshot.indoorFanSpeedRpm?.toString().orEmpty(),
            snapshot.fanPercent?.toString().orEmpty(),
            snapshot.outdoorFanLevel.orEmpty(),
            formatDouble(snapshot.powerWatts, 1),
            formatDouble(diagnostics.estimatedActiveWatts, 1),
            formatDouble(snapshot.outdoorVoltage, 1),
            formatDouble(snapshot.outdoorCurrent, 2),
            formatDouble(snapshot.energyKwh, 2),
            formatDouble(snapshot.runningDurationHours, 2),
            diagnostics.regime.title,
            protectionStr,
            faultStr,
        )

        val line = row.joinToString(",") { escapeCsv(it) } + "\r\n"
        FileOutputStream(file, true).use { out ->
            out.write(line.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    fun openInExplorer(
        targetPath: String?,
        fallbackDir: File = defaultRecordingsDir(),
    ): Result<Unit> = runCatching {
        val targetFile = targetPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (targetFile != null && targetFile.exists()) {
            ProcessBuilder("explorer.exe", "/select,${targetFile.absolutePath}").start()
            return@runCatching
        }
        val dir = targetFile?.parentFile?.takeIf { it.exists() } ?: fallbackDir.apply { mkdirs() }
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            Desktop.getDesktop().open(dir)
        } else {
            ProcessBuilder("explorer.exe", dir.absolutePath).start()
        }
    }

    fun listRecentCsvFiles(
        baseDir: File = defaultRecordingsDir(),
        limit: Int = 20,
    ): List<File> {
        if (!baseDir.exists() || !baseDir.isDirectory) return emptyList()
        return baseDir.listFiles { f -> f.isFile && f.extension.equals("csv", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.take(limit)
            .orEmpty()
    }

    fun loadSamplesFromCsv(file: File): CsvLoadedDataset {
        require(file.exists() && file.isFile) { "CSV 文件不存在: ${file.absolutePath}" }
        val bytes = file.readBytes()
        val text = if (bytes.size >= 3 && bytes[0] == UTF8_BOM[0] && bytes[1] == UTF8_BOM[1] && bytes[2] == UTF8_BOM[2]) {
            String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        } else {
            String(bytes, Charsets.UTF_8)
        }
        val lines = text.lines().filter { it.isNotBlank() }
        require(lines.isNotEmpty()) { "CSV 文件为空" }

        val headers = parseCsvLine(lines.first()).map { it.trim() }
        val colIndex = headers.withIndex().associate { (idx, name) -> name to idx }
        val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

        fun cell(cols: List<String>, name: String): String {
            val idx = colIndex[name] ?: return ""
            return cols.getOrNull(idx)?.trim().orEmpty()
        }

        val samples = mutableListOf<LocalHistorySample>()
        val stageTags = linkedMapOf<Long, String>()
        var detectedDeviceName = ""

        for (line in lines.drop(1)) {
            val cols = parseCsvLine(line)
            val tsMs = cell(cols, "时间戳(ms)").toLongOrNull()
                ?: cell(cols, "采样时间").takeIf { it.isNotBlank() }?.let { runCatching { timeFmt.parse(it)?.time }.getOrNull() }
                ?: continue
            if (detectedDeviceName.isBlank()) {
                detectedDeviceName = cell(cols, "设备名称")
            }
            val stageTag = cell(cols, "实验阶段标签")
            if (stageTag.isNotBlank()) {
                stageTags[tsMs] = stageTag
            }
            val measuredPower = cell(cols, "实测功率(W)").toDoubleOrNull()
            val estimatedPower = cell(cols, "估算有功功率(W)").toDoubleOrNull()
            samples.add(
                LocalHistorySample(
                    tsMs = tsMs,
                    indoorTemp = cell(cols, "室内进风温度(°C)").toDoubleOrNull(),
                    targetTemp = cell(cols, "设定温度(°C)").toDoubleOrNull(),
                    tempDelta = cell(cols, "室内温差(°C)").toDoubleOrNull(),
                    humidity = cell(cols, "室内湿度(%)").toDoubleOrNull(),
                    dewPoint = cell(cols, "露点温度(°C)").toDoubleOrNull(),
                    indoorPipeTemp = cell(cols, "内机盘管温度(°C)").toDoubleOrNull(),
                    indoorCoilDelta = cell(cols, "内盘管进风温差(°C)").toDoubleOrNull(),
                    outdoorTemp = cell(cols, "室外环境温度(°C)").toDoubleOrNull(),
                    outdoorPipeTemp = cell(cols, "外机盘管温度(°C)").toDoubleOrNull(),
                    outdoorExhaustTemp = cell(cols, "压缩机排气温度(°C)").toDoubleOrNull(),
                    moduleTemp = cell(cols, "模块IPM温度(°C)").toDoubleOrNull(),
                    compressorFreq = cell(cols, "压缩机频率(Hz)").toDoubleOrNull(),
                    expansionValve = cell(cols, "电子膨胀阀开度(步)").toDoubleOrNull()?.toInt(),
                    indoorFanRpm = cell(cols, "内风机转速(RPM)").toDoubleOrNull()?.toInt(),
                    outdoorVoltage = cell(cols, "外机电压(V)").toDoubleOrNull(),
                    outdoorCurrent = cell(cols, "外机电流(A)").toDoubleOrNull(),
                    activePowerW = measuredPower ?: estimatedPower,
                    energyKwh = cell(cols, "累计电量(kWh)").toDoubleOrNull(),
                    exhaustSuperheat = cell(cols, "排气过热度估算(°C)").toDoubleOrNull(),
                    outdoorFrostDelta = cell(cols, "外机结霜温差(°C)").toDoubleOrNull(),
                )
            )
        }
        return CsvLoadedDataset(
            file = file,
            deviceName = detectedDeviceName.ifBlank { file.nameWithoutExtension },
            samples = samples.sortedBy { it.tsMs },
            stageTagsByTs = stageTags,
        )
    }

    internal fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cur.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        out.add(cur.toString())
                        cur.clear()
                    }
                    else -> cur.append(ch)
                }
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    internal fun escapeCsv(value: String): String {
        val sanitized = value.replace("\r", " ").replace("\n", " ")
        return if (sanitized.contains(',') || sanitized.contains('"')) {
            "\"" + sanitized.replace("\"", "\"\"") + "\""
        } else {
            sanitized
        }
    }

    private fun formatBool(value: Boolean?): String = when (value) {
        true -> "开"
        false -> "关"
        null -> ""
    }

    private fun formatDouble(value: Double?, decimals: Int): String {
        if (value == null || value.isNaN() || value.isInfinite()) return ""
        return String.format(Locale.US, "%.${decimals}f", value)
    }
}
