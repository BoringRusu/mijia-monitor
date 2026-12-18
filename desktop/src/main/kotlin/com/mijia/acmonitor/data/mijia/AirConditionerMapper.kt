package com.mijia.acmonitor.data.mijia

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.abs

/**
 * Dynamically maps MIoT-Spec definitions + raw property readings into structured AC telemetry
 * and a complete flattened property list, without hardcoding model-specific `siid/piid` IDs.
 */
object AirConditionerMapper {

    fun mapSnapshot(
        device: MijiaDevice,
        spec: MiotSpecDocument,
        values: List<MiotPropValue>,
        updatedAtMs: Long = System.currentTimeMillis(),
    ): AirConditionerSnapshot {
        val valueMap = values.associateBy { it.siid to it.piid }
        val allItems = mutableListOf<MappedPropertyItem>()

        for (service in spec.services) {
            for (prop in service.properties) {
                if (!prop.isReadable) continue
                val reading = valueMap[service.iid to prop.iid]
                val code = reading?.code ?: -1
                val rawEl = reading?.value
                val rawString = formatRawElement(rawEl)
                val display = if (code == 0 && rawEl != null) {
                    formatDisplayValue(prop, rawEl)
                } else {
                    "不支持 / 无数据 (code=$code)"
                }
                val serviceLabel = service.description.ifBlank { extractTypeSlug(service.type) }
                val propLabel = prop.description.ifBlank { extractTypeSlug(prop.type) }
                allItems.add(
                    MappedPropertyItem(
                        siid = service.iid,
                        piid = prop.iid,
                        serviceName = serviceLabel,
                        serviceType = service.type,
                        propertyName = propLabel,
                        propertyType = prop.type,
                        rawValue = rawString,
                        displayValue = display,
                        unit = prop.unit?.takeIf { it.isNotBlank() && it != "none" },
                        code = code,
                        serviceZh = MiotZhGlossary.translateService(serviceLabel, service.type),
                        propertyZh = MiotZhGlossary.translateProperty(propLabel, prop.type),
                        valueZh = if (code == 0) MiotZhGlossary.translateValueHint(display) else null,
                    )
                )
            }
        }

        fun findReading(
            serviceSlugMatchers: List<String>,
            propSlugMatchers: List<String>,
            excludePropSlugs: List<String> = emptyList(),
            requireNumeric: Boolean = false,
        ): Pair<MiotPropertySpec, MiotPropValue>? {
            for (service in spec.services) {
                val sSlug = extractTypeSlug(service.type).lowercase()
                val sDesc = service.description.lowercase()
                val serviceMatch = serviceSlugMatchers.isEmpty() ||
                    serviceSlugMatchers.any { sSlug.contains(it) || sDesc.contains(it) }
                if (!serviceMatch) continue

                for (prop in service.properties) {
                    if (!prop.isReadable) continue
                    if (requireNumeric && prop.format.equals("bool", ignoreCase = true)) continue
                    val pSlug = extractTypeSlug(prop.type).lowercase()
                    val pDesc = prop.description.lowercase()
                    if (excludePropSlugs.any { pSlug.contains(it) }) continue
                    if (propSlugMatchers.any { pSlug == it || pSlug.contains(it) || pDesc.contains(it) }) {
                        val v = valueMap[service.iid to prop.iid]
                        if (v != null && v.code == 0 && v.value != null) {
                            if (requireNumeric && v.value.asDoubleOrNull() == null) continue
                            return prop to v
                        }
                    }
                }
            }
            return null
        }

        val onReading = findReading(
            serviceSlugMatchers = listOf("air-conditioner", "air-condition"),
            propSlugMatchers = listOf("on"),
        ) ?: findReading(
            serviceSlugMatchers = emptyList(),
            propSlugMatchers = listOf("on"),
        )

        val targetTempReading = findReading(
            serviceSlugMatchers = listOf("air-conditioner", "thermostat", "air-condition"),
            propSlugMatchers = listOf("target-temperature"),
        ) ?: findReading(
            serviceSlugMatchers = emptyList(),
            propSlugMatchers = listOf("target-temperature"),
        )

        val indoorTempReading = findReading(
            serviceSlugMatchers = listOf("environment", "temperature", "air-conditioner"),
            propSlugMatchers = listOf("indoor-temperature", "room-temperature", "temperature"),
            excludePropSlugs = listOf("target-temperature", "outdoor", "coil", "pipe", "discharge"),
        ) ?: findReading(
            serviceSlugMatchers = emptyList(),
            propSlugMatchers = listOf("temperature"),
            excludePropSlugs = listOf("target-temperature", "outdoor", "coil", "pipe", "discharge"),
        )

        val modeReading = findReading(
            serviceSlugMatchers = listOf("air-conditioner"),
            propSlugMatchers = listOf("mode"),
        )
        val fanReading = findReading(
            serviceSlugMatchers = listOf("fan-control", "air-conditioner"),
            propSlugMatchers = listOf("fan-level"),
        )
        val vSwingReading = findReading(
            serviceSlugMatchers = listOf("fan-control", "air-conditioner"),
            propSlugMatchers = listOf("vertical-swing"),
        )
        val hSwingReading = findReading(
            serviceSlugMatchers = listOf("fan-control", "air-conditioner"),
            propSlugMatchers = listOf("horizontal-swing"),
        )
        val heaterReading = findReading(
            serviceSlugMatchers = emptyList(),
            propSlugMatchers = listOf("heater", "ptc", "auxiliary-heat"),
        )
        val ecoReading = findReading(
            serviceSlugMatchers = emptyList(),
            propSlugMatchers = listOf("eco", "energy-saving"),
        )
        val powerReading = findReading(
            serviceSlugMatchers = listOf("power-consumption", "electric", "electricity", "air-conditioner"),
            propSlugMatchers = listOf("electric-power", "power"),
            excludePropSlugs = listOf("power-consumption"),
            requireNumeric = true,
        ) ?: findReading(
            serviceSlugMatchers = emptyList(),
            propSlugMatchers = listOf("electric-power"),
            requireNumeric = true,
        )
        val energyReading = findReading(
            serviceSlugMatchers = listOf("power-consumption", "electric", "electricity"),
            propSlugMatchers = listOf("power-consumption", "electric-energy"),
            excludePropSlugs = listOf("info", "switch", "enable", "show"),
            requireNumeric = true,
        ) ?: findReading(
            serviceSlugMatchers = listOf("power-consumption", "electric", "electricity"),
            propSlugMatchers = listOf("electricity"),
            excludePropSlugs = listOf("info", "switch", "enable", "show"),
            requireNumeric = true,
        )
        val faultReading = findReading(
            serviceSlugMatchers = listOf("air-conditioner", "maintenance"),
            propSlugMatchers = listOf("fault"),
        ) ?: findReading(
            serviceSlugMatchers = emptyList(),
            propSlugMatchers = listOf("fault"),
        )

        val humidityReading = findReading(
            serviceSlugMatchers = listOf("environment", "air-conditioner"),
            propSlugMatchers = listOf("relative-humidity"),
        )
        val realHeaterReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("real-heater-switch"),
        )
        val indoorPipeTempReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("indoor-pipe-temp"),
        )
        val outdoorTempReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("outdoor-temp"),
        )
        val outdoorPipeTempReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("outdoor-pipe-temp"),
        )
        val outdoorExhaustTempReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("outdoor-exhaust-temp"),
        )
        val compressorFreqReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("compressor-frequency"),
        )
        val outdoorVoltageReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("outdoor-mach-voltage"),
        )
        val outdoorCurrentReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("outdoor-mach-current"),
        )
        val expansionValveReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("expansion-valve"),
        )
        val moduleTempReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("module-temp"),
        )
        val runningDurationReading = findReading(
            serviceSlugMatchers = listOf("maintenance"),
            propSlugMatchers = listOf("running-duration"),
        )
        val indoorFanSpeedReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("indoor-fan-speed"),
        )
        val realIndoorFanReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("realindoor-fan-lever"),
        )
        val outdoorFanReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("outdoor-fan-lever"),
        )
        val fanPercentReading = findReading(
            serviceSlugMatchers = listOf("enhance", "fan-control"),
            propSlugMatchers = listOf("fan-percent"),
        )
        val fourWayValveReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("fourway-valve-switch"),
        )
        val protectionFlagReading = findReading(
            serviceSlugMatchers = listOf("flag-bit"),
            propSlugMatchers = listOf("fault-value"),
        )
        val dewPointReading = findReading(
            serviceSlugMatchers = listOf("machine-state"),
            propSlugMatchers = listOf("dew-point-temper"),
        )

        val faultInt = faultReading?.second?.value?.asIntOrNull()
        val faultDesc = faultReading?.let { (specProp, propVal) ->
            propVal.value?.let { formatDisplayValue(specProp, it) }
        }
        val healthStatus = when {
            !device.isOnline -> AcHealthStatus.WARNING
            faultInt == null -> AcHealthStatus.UNKNOWN
            faultInt == 0 -> AcHealthStatus.NORMAL
            else -> AcHealthStatus.FAULT
        }

        val hwValues = values.filter { it.siid >= 9 && it.code == 0 }
        val isLiveDirectRead = if (hwValues.isNotEmpty()) {
            hwValues.all { (it.exeTimeMs ?: 0) > 0 }
        } else {
            values.any { it.code == 0 && (it.exeTimeMs ?: 0) > 0 }
        }
        val hardwareUpdateTimeSec = listOfNotNull(
            compressorFreqReading,
            indoorPipeTempReading,
            outdoorExhaustTempReading,
            outdoorPipeTempReading,
            runningDurationReading,
        ).mapNotNull { it.second.updateTimeSec }.maxOrNull()
            ?: values.filter { it.code == 0 }.mapNotNull { it.updateTimeSec }.maxOrNull()

        return AirConditionerSnapshot(
            device = device,
            specDescription = spec.description.ifBlank { device.model },
            isOn = onReading?.second?.value?.asBooleanOrNull(),
            targetTemperature = targetTempReading?.second?.value?.asDoubleOrNull(),
            indoorTemperature = indoorTempReading?.second?.value?.asDoubleOrNull(),
            modeText = modeReading?.let { (p, v) -> v.value?.let { formatDisplayValue(p, it) } },
            fanLevelText = fanReading?.let { (p, v) -> v.value?.let { formatDisplayValue(p, it) } },
            verticalSwing = vSwingReading?.second?.value?.asBooleanOrNull(),
            horizontalSwing = hSwingReading?.second?.value?.asBooleanOrNull(),
            heaterOn = heaterReading?.second?.value?.asBooleanOrNull(),
            ecoOn = ecoReading?.second?.value?.asBooleanOrNull(),
            powerWatts = powerReading?.second?.value?.asDoubleOrNull(),
            energyKwh = energyReading?.second?.value?.asDoubleOrNull(),
            faultCode = faultInt,
            faultDescription = faultDesc,
            healthStatus = healthStatus,
            allReadableProperties = allItems,
            updatedAtMs = updatedAtMs,
            relativeHumidity = humidityReading?.second?.value?.asDoubleOrNull(),
            realHeaterOn = realHeaterReading?.second?.value?.asBooleanOrNull(),
            indoorPipeTemp = indoorPipeTempReading?.second?.value?.asDoubleOrNull(),
            outdoorTemp = outdoorTempReading?.second?.value?.asDoubleOrNull(),
            outdoorPipeTemp = outdoorPipeTempReading?.second?.value?.asDoubleOrNull(),
            outdoorExhaustTemp = outdoorExhaustTempReading?.second?.value?.asDoubleOrNull(),
            compressorFrequency = compressorFreqReading?.second?.value?.asDoubleOrNull(),
            outdoorVoltage = outdoorVoltageReading?.second?.value?.asDoubleOrNull(),
            outdoorCurrent = outdoorCurrentReading?.second?.value?.asDoubleOrNull(),
            expansionValve = expansionValveReading?.second?.value?.asIntOrNull(),
            moduleTemp = moduleTempReading?.second?.value?.asDoubleOrNull(),
            runningDurationHours = runningDurationReading?.second?.value?.asDoubleOrNull(),
            indoorFanSpeedRpm = indoorFanSpeedReading?.second?.value?.asIntOrNull(),
            realIndoorFanLevel = realIndoorFanReading?.let { (p, v) -> v.value?.let { formatDisplayValue(p, it) } },
            outdoorFanLevel = outdoorFanReading?.let { (p, v) -> v.value?.let { formatDisplayValue(p, it) } },
            fanPercent = fanPercentReading?.second?.value?.asIntOrNull(),
            fourWayValveOn = fourWayValveReading?.second?.value?.asBooleanOrNull(),
            protectionFlagText = protectionFlagReading?.let { (p, v) -> v.value?.let { formatDisplayValue(p, it) } },
            protectionFlagCode = protectionFlagReading?.second?.value?.asIntOrNull(),
            dewPointTemp = dewPointReading?.second?.value?.asDoubleOrNull(),
            isLiveDirectRead = isLiveDirectRead,
            hardwareUpdateTimeSec = hardwareUpdateTimeSec,
        )
    }

    fun extractTypeSlug(urn: String): String {
        val parts = urn.split(":")
        return if (parts.size >= 4) parts[3] else urn
    }

    private fun formatRawElement(element: JsonElement?): String {
        if (element == null) return "null"
        return if (element is JsonPrimitive) element.content else element.toString()
    }

    private fun formatDisplayValue(prop: MiotPropertySpec, element: JsonElement): String {
        val intVal = element.asIntOrNull()
        val matchedEnum = if (intVal != null) {
            prop.valueList?.firstOrNull { it.value == intVal }
        } else {
            null
        }
        if (matchedEnum != null && matchedEnum.description.isNotBlank()) {
            return "${matchedEnum.description} ($intVal)"
        }
        val boolVal = element.asBooleanOrNull()
        if (boolVal != null && prop.format.equals("bool", ignoreCase = true)) {
            return if (boolVal) "开启 (true)" else "关闭 (false)"
        }
        val rawStr = formatRawElement(element)
        val unitLabel = formatUnit(prop.unit)
        return if (unitLabel.isNotBlank()) "$rawStr $unitLabel" else rawStr
    }

    private fun formatUnit(unit: String?): String {
        return when (unit?.lowercase()) {
            null, "", "none" -> ""
            "celsius" -> "°C"
            "fahrenheit" -> "°F"
            "percentage" -> "%"
            "watt" -> "W"
            "kilowatt_hour", "kwh" -> "kWh"
            "seconds" -> "s"
            "minutes" -> "min"
            "hours" -> "h"
            else -> unit
        }
    }

    private fun JsonElement.asDoubleOrNull(): Double? {
        val prim = this as? JsonPrimitive ?: return null
        return prim.doubleOrNull
    }

    private fun JsonElement.asIntOrNull(): Int? {
        val prim = this as? JsonPrimitive ?: return null
        prim.intOrNull?.let { return it }
        val d = prim.doubleOrNull ?: return null
        return if (abs(d - d.toInt()) < 1e-6) d.toInt() else null
    }

    private fun JsonElement.asBooleanOrNull(): Boolean? {
        val prim = this as? JsonPrimitive ?: return null
        prim.booleanOrNull?.let { return it }
        return when (prim.intOrNull) {
            1 -> true
            0 -> false
            else -> null
        }
    }
}
