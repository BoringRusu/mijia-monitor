package com.mijia.acmonitor.desktop.platform

import com.mijia.acmonitor.data.mijia.AirConditionerSnapshot
import com.mijia.acmonitor.data.mijia.HistoryPoint
import com.mijia.acmonitor.data.mijia.HvacDiagnosticsResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@Serializable
data class LocalHistorySample(
    val tsMs: Long,
    val indoorTemp: Double? = null,
    val targetTemp: Double? = null,
    val tempDelta: Double? = null,
    val humidity: Double? = null,
    val dewPoint: Double? = null,
    val indoorPipeTemp: Double? = null,
    val indoorCoilDelta: Double? = null,
    val outdoorTemp: Double? = null,
    val outdoorPipeTemp: Double? = null,
    val outdoorExhaustTemp: Double? = null,
    val moduleTemp: Double? = null,
    val compressorFreq: Double? = null,
    val expansionValve: Int? = null,
    val indoorFanRpm: Int? = null,
    val outdoorVoltage: Double? = null,
    val outdoorCurrent: Double? = null,
    val activePowerW: Double? = null,
    val energyKwh: Double? = null,
    val exhaustSuperheat: Double? = null,
    val outdoorFrostDelta: Double? = null,
)

enum class LocalMetricKey(
    val label: String,
    val unit: String,
    val decimals: Int = 1,
) {
    INDOOR_TEMP("室内实测温度", "°C", 1),
    TARGET_TEMP("设定温度", "°C", 1),
    TEMP_DELTA("室内温差 (实测 − 设定)", "°C", 1),
    HUMIDITY("室内相对湿度", "%", 0),
    DEW_POINT("露点温度", "°C", 1),
    INDOOR_PIPE_TEMP("室内盘管温度", "°C", 1),
    INDOOR_COIL_DELTA("室内盘管温差", "°C", 1),
    OUTDOOR_TEMP("室外环境温度", "°C", 1),
    OUTDOOR_PIPE_TEMP("外机盘管温度", "°C", 1),
    OUTDOOR_EXHAUST_TEMP("外机排气温度", "°C", 1),
    MODULE_TEMP("电控 IPM 模块温度", "°C", 1),
    COMPRESSOR_FREQ("压缩机运行频率", "Hz", 1),
    EXPANSION_VALVE("电子膨胀阀开度", "P", 0),
    INDOOR_FAN_RPM("内机风机转速", "RPM", 0),
    OUTDOOR_VOLTAGE("外机供电电压", "V", 0),
    OUTDOOR_CURRENT("外机工作电流", "A", 2),
    ACTIVE_POWER("实时 / 估算有功功率", "W", 1),
    ENERGY_KWH("累计电量", "kWh", 2),
    EXHAUST_SUPERHEAT("排气过热度估算", "°C", 1),
    OUTDOOR_FROST_DELTA("外机结霜温差 (环温 − 外盘)", "°C", 1),
}

enum class LocalHistoryRange(val label: String, val durationMs: Long) {
    LAST_30M("近30分钟", 30L * 60_000L),
    LAST_2H("近2小时", 2L * 3_600_000L),
    LAST_6H("近6小时", 6L * 3_600_000L),
    LAST_24H("近24小时", 24L * 3_600_000L),
    LAST_7D("近7天", 7L * 86_400_000L),
}

/**
 * Stores per-device time-series samples locally as JSONL files (`<historyDir>/<safeDid>.jsonl`)
 * and automatically prunes records older than 7 days.
 */
class LocalTelemetryHistoryStore(
    val historyDir: File,
    private val retentionMs: Long = DEFAULT_RETENTION_MS,
    private val pruneIntervalMs: Long = DEFAULT_PRUNE_INTERVAL_MS,
) {
    private val lock = Any()
    private val lastPruneMsByDid = mutableMapOf<String, Long>()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    init {
        if (!historyDir.exists()) {
            historyDir.mkdirs()
        }
    }

    fun sampleFromSnapshot(
        snapshot: AirConditionerSnapshot,
        diagnostics: HvacDiagnosticsResult,
        tsMs: Long = snapshot.updatedAtMs,
    ): LocalHistorySample {
        return LocalHistorySample(
            tsMs = tsMs,
            indoorTemp = snapshot.indoorTemperature,
            targetTemp = snapshot.targetTemperature,
            tempDelta = snapshot.temperatureDelta,
            humidity = snapshot.relativeHumidity,
            dewPoint = diagnostics.effectiveDewPointTemp,
            indoorPipeTemp = snapshot.indoorPipeTemp,
            indoorCoilDelta = snapshot.indoorCoilDeltaTemp,
            outdoorTemp = snapshot.outdoorTemp,
            outdoorPipeTemp = snapshot.outdoorPipeTemp,
            outdoorExhaustTemp = snapshot.outdoorExhaustTemp,
            moduleTemp = snapshot.moduleTemp,
            compressorFreq = snapshot.compressorFrequency,
            expansionValve = snapshot.expansionValve,
            indoorFanRpm = snapshot.indoorFanSpeedRpm,
            outdoorVoltage = snapshot.outdoorVoltage,
            outdoorCurrent = snapshot.outdoorCurrent,
            activePowerW = snapshot.powerWatts ?: diagnostics.estimatedActiveWatts,
            energyKwh = snapshot.energyKwh,
            exhaustSuperheat = diagnostics.exhaustSuperheatDelta,
            outdoorFrostDelta = diagnostics.outdoorFrostDelta,
        )
    }

    fun appendSampleOnly(
        did: String,
        snapshot: AirConditionerSnapshot,
        diagnostics: HvacDiagnosticsResult,
        sampleAtMs: Long = System.currentTimeMillis(),
    ): LocalHistorySample {
        val sample = sampleFromSnapshot(snapshot, diagnostics, sampleAtMs)
        val line = json.encodeToString(LocalHistorySample.serializer(), sample) + "\n"
        synchronized(lock) {
            if (!historyDir.exists()) {
                historyDir.mkdirs()
            }
            val file = fileForDevice(did)
            FileOutputStream(file, true).use { out ->
                out.write(line.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val lastPrune = lastPruneMsByDid[did]
            if (lastPrune == null || sampleAtMs - lastPrune >= pruneIntervalMs) {
                lastPruneMsByDid[did] = sampleAtMs
                pruneFileIfNeededLocked(file, sampleAtMs)
            }
        }
        return sample
    }

    fun appendSample(
        did: String,
        snapshot: AirConditionerSnapshot,
        diagnostics: HvacDiagnosticsResult,
        sampleAtMs: Long = System.currentTimeMillis(),
    ): List<LocalHistorySample> {
        appendSampleOnly(did, snapshot, diagnostics, sampleAtMs)
        return synchronized(lock) {
            val file = fileForDevice(did)
            lastPruneMsByDid[did] = sampleAtMs
            val (valid, rawCount) = readValidSamplesWithCountLocked(file, sampleAtMs)
            if (valid.size < rawCount) {
                writeAllSamplesLocked(file, valid)
            }
            valid
        }
    }

    fun loadSamples(
        did: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<LocalHistorySample> {
        return synchronized(lock) {
            val file = fileForDevice(did)
            if (!file.exists()) return@synchronized emptyList()
            val (valid, rawCount) = readValidSamplesWithCountLocked(file, nowMs)
            if (valid.size < rawCount) {
                writeAllSamplesLocked(file, valid)
            }
            lastPruneMsByDid[did] = nowMs
            valid
        }
    }

    fun clearDeviceHistory(did: String) {
        synchronized(lock) {
            lastPruneMsByDid.remove(did)
            val file = fileForDevice(did)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun extractSeries(
        samples: List<LocalHistorySample>,
        metric: LocalMetricKey,
        range: LocalHistoryRange,
        nowMs: Long = System.currentTimeMillis(),
    ): List<HistoryPoint> {
        val cutoff = nowMs - range.durationMs
        return samples.asSequence()
            .filter { it.tsMs >= cutoff }
            .mapNotNull { s ->
                val v = metricValue(s, metric) ?: return@mapNotNull null
                HistoryPoint(
                    timestampSec = s.tsMs / 1000L,
                    value = v,
                    rawText = String.format(Locale.US, "%.${metric.decimals}f", v),
                )
            }
            .sortedBy { it.timestampSec }
            .toList()
    }

    fun metricValue(sample: LocalHistorySample, metric: LocalMetricKey): Double? = when (metric) {
        LocalMetricKey.INDOOR_TEMP -> sample.indoorTemp
        LocalMetricKey.TARGET_TEMP -> sample.targetTemp
        LocalMetricKey.TEMP_DELTA -> sample.tempDelta
        LocalMetricKey.HUMIDITY -> sample.humidity
        LocalMetricKey.DEW_POINT -> sample.dewPoint
        LocalMetricKey.INDOOR_PIPE_TEMP -> sample.indoorPipeTemp
        LocalMetricKey.INDOOR_COIL_DELTA -> sample.indoorCoilDelta
        LocalMetricKey.OUTDOOR_TEMP -> sample.outdoorTemp
        LocalMetricKey.OUTDOOR_PIPE_TEMP -> sample.outdoorPipeTemp
        LocalMetricKey.OUTDOOR_EXHAUST_TEMP -> sample.outdoorExhaustTemp
        LocalMetricKey.MODULE_TEMP -> sample.moduleTemp
        LocalMetricKey.COMPRESSOR_FREQ -> sample.compressorFreq
        LocalMetricKey.EXPANSION_VALVE -> sample.expansionValve?.toDouble()
        LocalMetricKey.INDOOR_FAN_RPM -> sample.indoorFanRpm?.toDouble()
        LocalMetricKey.OUTDOOR_VOLTAGE -> sample.outdoorVoltage
        LocalMetricKey.OUTDOOR_CURRENT -> sample.outdoorCurrent
        LocalMetricKey.ACTIVE_POWER -> sample.activePowerW
        LocalMetricKey.ENERGY_KWH -> sample.energyKwh
        LocalMetricKey.EXHAUST_SUPERHEAT -> sample.exhaustSuperheat
        LocalMetricKey.OUTDOOR_FROST_DELTA -> sample.outdoorFrostDelta
    }

    private fun pruneFileIfNeededLocked(file: File, nowMs: Long) {
        if (!file.exists()) return
        val (valid, rawCount) = readValidSamplesWithCountLocked(file, nowMs)
        if (valid.size < rawCount) {
            writeAllSamplesLocked(file, valid)
        }
    }

    private fun readValidSamplesWithCountLocked(file: File, nowMs: Long): Pair<List<LocalHistorySample>, Int> {
        if (!file.exists()) return emptyList<LocalHistorySample>() to 0
        val cutoff = nowMs - retentionMs
        var rawCount = 0
        val samples = mutableListOf<LocalHistorySample>()
        runCatching {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (line.isNotBlank()) {
                        rawCount++
                        val sample = runCatching {
                            json.decodeFromString(LocalHistorySample.serializer(), line)
                        }.getOrNull()
                        if (sample != null && sample.tsMs >= cutoff) {
                            samples.add(sample)
                        }
                    }
                }
            }
        }
        samples.sortBy { it.tsMs }
        return samples to rawCount
    }

    private fun writeAllSamplesLocked(file: File, samples: List<LocalHistorySample>) {
        if (!historyDir.exists()) historyDir.mkdirs()
        file.bufferedWriter(Charsets.UTF_8).use { writer ->
            for (sample in samples) {
                writer.write(json.encodeToString(LocalHistorySample.serializer(), sample))
                writer.newLine()
            }
        }
    }

    private fun fileForDevice(did: String): File {
        val safe = did.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "default" }
        return File(historyDir, "$safe.jsonl")
    }

    companion object {
        const val DEFAULT_RETENTION_MS = 7L * 86_400_000L
        const val DEFAULT_PRUNE_INTERVAL_MS = 6L * 3_600_000L
    }
}
