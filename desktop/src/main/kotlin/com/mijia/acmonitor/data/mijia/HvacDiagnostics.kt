package com.mijia.acmonitor.data.mijia

import kotlin.math.ln

enum class DiagnosticLevel {
    GOOD,
    INFO,
    WARNING,
    DANGER,
}

data class HvacOperatingRegime(
    val title: String,
    val detail: String,
    val level: DiagnosticLevel,
)

data class HvacDiagnosticsResult(
    val regime: HvacOperatingRegime,
    val effectiveDewPointTemp: Double?,
    val dewPointIsCalculated: Boolean,
    val estimatedActiveWatts: Double?,
    val estimatedHourlyCostYuan: Double?,
    val historicalAvgKw: Double?,
    val outdoorFrostDelta: Double?,
    val frostRiskLabel: String?,
    val frostLevel: DiagnosticLevel,
    val exhaustSuperheatDelta: Double?,
    val exhaustSuperheatLabel: String?,
    val exhaustLevel: DiagnosticLevel,
    val ipmTempRise: Double?,
    val ipmStatusLabel: String?,
    val ipmLevel: DiagnosticLevel,
    val eevPercent: Double?,
    val eevStageLabel: String?,
    val coolingFreezeWarning: Boolean,
)

/**
 * Pure-JVM thermodynamic and engineering diagnostics derived from MIoT AC telemetry.
 */
object HvacDiagnosticsCalculator {

    private const val DEFAULT_RESIDENTIAL_TARIFF_YUAN_PER_KWH = 0.55
    private const val REFERENCE_EEV_MAX_PULSES = 480.0

    fun calculateDewPointMagnus(tempCelsius: Double, relativeHumidityPercent: Double): Double? {
        if (relativeHumidityPercent <= 0.0 || relativeHumidityPercent > 100.0) return null
        val a = 17.625
        val b = 243.04
        val gamma = ln(relativeHumidityPercent / 100.0) + (a * tempCelsius) / (b + tempCelsius)
        val denom = a - gamma
        if (denom == 0.0) return null
        return (b * gamma) / denom
    }

    fun analyze(snapshot: AirConditionerSnapshot): HvacDiagnosticsResult {
        val isHeatMode = snapshot.modeText?.contains("heat", ignoreCase = true) == true
        val isCoolMode = snapshot.modeText?.contains("cool", ignoreCase = true) == true

        val regime = classifyRegime(snapshot, isHeatMode)

        val nativeDew = snapshot.dewPointTemp
        val calcDew = if (nativeDew == null && snapshot.indoorTemperature != null && snapshot.relativeHumidity != null) {
            calculateDewPointMagnus(snapshot.indoorTemperature, snapshot.relativeHumidity)
        } else {
            null
        }
        val effectiveDew = nativeDew ?: calcDew
        val dewCalculated = nativeDew == null && calcDew != null

        val activeWatts = snapshot.powerWatts ?: snapshot.estimatedOutdoorPowerVa?.let { it * 0.96 }
        val hourlyCost = activeWatts?.let { (it / 1000.0) * DEFAULT_RESIDENTIAL_TARIFF_YUAN_PER_KWH }

        val histAvgKw = if (
            snapshot.energyKwh != null &&
            snapshot.runningDurationHours != null &&
            snapshot.runningDurationHours > 0.1
        ) {
            snapshot.energyKwh / snapshot.runningDurationHours
        } else {
            null
        }

        val frostDelta = if (snapshot.outdoorTemp != null && snapshot.outdoorPipeTemp != null) {
            snapshot.outdoorTemp - snapshot.outdoorPipeTemp
        } else {
            null
        }
        val (frostLabel, frostLevel) = classifyFrostRisk(
            outdoorPipe = snapshot.outdoorPipeTemp,
            frostDelta = frostDelta,
        )

        val condenserTemp = when {
            isHeatMode -> snapshot.indoorPipeTemp ?: snapshot.outdoorPipeTemp
            isCoolMode -> snapshot.outdoorPipeTemp ?: snapshot.indoorPipeTemp
            else -> snapshot.indoorPipeTemp ?: snapshot.outdoorPipeTemp
        }
        val superheat = if (snapshot.outdoorExhaustTemp != null && condenserTemp != null) {
            snapshot.outdoorExhaustTemp - condenserTemp
        } else {
            null
        }
        val (exhaustLabel, exhaustLevel) = classifySuperheat(
            exhaustTemp = snapshot.outdoorExhaustTemp,
            delta = superheat,
            compActive = (snapshot.compressorFrequency ?: 0.0) > 0.0,
        )

        val ipmRise = if (snapshot.moduleTemp != null && snapshot.outdoorTemp != null) {
            snapshot.moduleTemp - snapshot.outdoorTemp
        } else {
            null
        }
        val (ipmLabel, ipmLevel) = classifyIpm(snapshot.moduleTemp, ipmRise)

        val eevPct = snapshot.expansionValve?.let {
            (it / REFERENCE_EEV_MAX_PULSES * 100.0).coerceIn(0.0, 100.0)
        }
        val eevStage = snapshot.expansionValve?.let { pulses ->
            when {
                pulses >= 400 -> "停机泄压 / 平衡全开"
                pulses >= 260 -> "高负荷大开度"
                pulses >= 60 -> "稳态节流"
                else -> "精细小开度"
            }
        }

        val freezeWarn = snapshot.isOn == true &&
            isCoolMode &&
            snapshot.indoorPipeTemp != null &&
            snapshot.indoorPipeTemp < 2.0

        return HvacDiagnosticsResult(
            regime = regime,
            effectiveDewPointTemp = effectiveDew,
            dewPointIsCalculated = dewCalculated,
            estimatedActiveWatts = activeWatts,
            estimatedHourlyCostYuan = hourlyCost,
            historicalAvgKw = histAvgKw,
            outdoorFrostDelta = frostDelta,
            frostRiskLabel = frostLabel,
            frostLevel = frostLevel,
            exhaustSuperheatDelta = superheat,
            exhaustSuperheatLabel = exhaustLabel,
            exhaustLevel = exhaustLevel,
            ipmTempRise = ipmRise,
            ipmStatusLabel = ipmLabel,
            ipmLevel = ipmLevel,
            eevPercent = eevPct,
            eevStageLabel = eevStage,
            coolingFreezeWarning = freezeWarn,
        )
    }

    private fun classifyRegime(snapshot: AirConditionerSnapshot, isHeatMode: Boolean): HvacOperatingRegime {
        if (!snapshot.device.isOnline) {
            return HvacOperatingRegime("设备离线", "当前无法获取实时工况", DiagnosticLevel.WARNING)
        }
        if (snapshot.isOn == false) {
            return if ((snapshot.expansionValve ?: 0) >= 400) {
                HvacOperatingRegime("待机泄压平衡", "膨胀阀大开度平衡高低压", DiagnosticLevel.INFO)
            } else {
                HvacOperatingRegime("已关机待机", "压机与风机停转", DiagnosticLevel.INFO)
            }
        }
        val freq = snapshot.compressorFrequency
        if (isHeatMode && (freq ?: 0.0) > 0.0 && snapshot.fourWayValveOn == false) {
            return HvacOperatingRegime("疑似外机化霜中", "制热时四通阀切换反向除霜", DiagnosticLevel.WARNING)
        }
        if (
            isHeatMode &&
            (freq ?: 0.0) > 0.0 &&
            snapshot.indoorFanSpeedRpm == 0 &&
            (snapshot.indoorPipeTemp ?: 99.0) < 30.0
        ) {
            return HvacOperatingRegime("制热预热 / 防冷风", "等待内机盘管升温后送风", DiagnosticLevel.INFO)
        }
        return when {
            freq == null -> HvacOperatingRegime("运行中", "未上报压机频率", DiagnosticLevel.INFO)
            freq <= 0.0 -> HvacOperatingRegime("达温停机保温", "压缩机休眠，维持室温", DiagnosticLevel.GOOD)
            freq < 25.0 -> HvacOperatingRegime("低频省电巡航", "压机低转速高效维持", DiagnosticLevel.GOOD)
            freq <= 55.0 -> HvacOperatingRegime("中频稳态运行", "换热与功耗处于均衡区间", DiagnosticLevel.GOOD)
            else -> HvacOperatingRegime("高频强力输出", "大功率升/降温阶段", DiagnosticLevel.WARNING)
        }
    }

    private fun classifyFrostRisk(
        outdoorPipe: Double?,
        frostDelta: Double?,
    ): Pair<String?, DiagnosticLevel> {
        if (frostDelta == null) return null to DiagnosticLevel.INFO
        return when {
            outdoorPipe != null && outdoorPipe <= -5.0 && frostDelta >= 8.0 ->
                "结霜风险高 (温差偏大)" to DiagnosticLevel.DANGER
            outdoorPipe != null && outdoorPipe <= 0.0 && frostDelta >= 5.0 ->
                "轻度结霜区 (注意化霜)" to DiagnosticLevel.WARNING
            frostDelta >= 0.0 ->
                "外机换热正常" to DiagnosticLevel.GOOD
            else ->
                "外盘高于环温 (化霜/制热停机)" to DiagnosticLevel.INFO
        }
    }

    private fun classifySuperheat(
        exhaustTemp: Double?,
        delta: Double?,
        compActive: Boolean,
    ): Pair<String?, DiagnosticLevel> {
        if (delta == null) return null to DiagnosticLevel.INFO
        if (!compActive) return "压机未转 (待机参考)" to DiagnosticLevel.INFO
        return when {
            (exhaustTemp ?: 0.0) >= 95.0 || delta > 50.0 ->
                "排气偏高 (留意缺氟/过载)" to DiagnosticLevel.DANGER
            delta in 12.0..38.0 ->
                "冷媒循环健康区间" to DiagnosticLevel.GOOD
            delta < 8.0 ->
                "温差偏低 (刚启动或回液)" to DiagnosticLevel.WARNING
            else ->
                "轻度偏高" to DiagnosticLevel.WARNING
        }
    }

    private fun classifyIpm(
        moduleTemp: Double?,
        rise: Double?,
    ): Pair<String?, DiagnosticLevel> {
        if (rise == null && moduleTemp == null) return null to DiagnosticLevel.INFO
        val m = moduleTemp ?: 0.0
        val r = rise ?: 0.0
        return when {
            m >= 85.0 -> "模块高温告警" to DiagnosticLevel.DANGER
            m >= 70.0 || r >= 45.0 -> "散热偏高" to DiagnosticLevel.WARNING
            else -> "散热正常" to DiagnosticLevel.GOOD
        }
    }
}
