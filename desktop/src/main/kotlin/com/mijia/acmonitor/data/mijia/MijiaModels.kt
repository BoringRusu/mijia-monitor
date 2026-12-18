package com.mijia.acmonitor.data.mijia

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Persisted Xiaomi / Mijia cloud session credentials.
 */
@Serializable
data class MijiaSession(
    val userId: String,
    val cUserId: String = "",
    val ssecurity: String,
    val serviceToken: String,
    val passToken: String = "",
    val deviceId: String,
    val region: String = "cn",
    val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * QR login challenge returned by Xiaomi Passport long-polling endpoint.
 */
data class QrLoginChallenge(
    val loginUrl: String,
    val qrImageUrl: String,
    val longPollUrl: String,
    val timeoutSec: Int,
)

/**
 * Result of waiting on a QR login long-poll request.
 */
sealed interface QrLoginPollResult {
    data class Success(val session: MijiaSession) : QrLoginPollResult
    data object Expired : QrLoginPollResult
    data class Error(val message: String) : QrLoginPollResult
}

@Serializable
data class MijiaRoom(
    val id: String,
    val name: String,
    val dids: List<String> = emptyList(),
)

@Serializable
data class MijiaHome(
    val id: String,
    val name: String,
    val dids: List<String> = emptyList(),
    val rooms: List<MijiaRoom> = emptyList(),
)

/**
 * Basic device entry returned by Mijia home device list API.
 */
@Serializable
data class MijiaDevice(
    val did: String,
    val name: String,
    val model: String,
    val isOnline: Boolean = false,
    val specType: String = "",
    val localIp: String = "",
    val ssid: String = "",
    val homeId: String = "",
    val homeName: String = "",
    val roomName: String = "",
)

/**
 * Entry in miot-spec.org/miot-spec-v2/instances?status=all.
 */
@Serializable
data class MiotSpecInstanceInfo(
    val model: String = "",
    val type: String = "",
    val status: String = "",
    val version: Int = 0,
    val ts: Long = 0L,
)

@Serializable
data class MiotSpecInstancesResponse(
    val instances: List<MiotSpecInstanceInfo> = emptyList(),
)

/**
 * Full MIoT-Spec document for a device model.
 */
@Serializable
data class MiotSpecDocument(
    val type: String = "",
    val description: String = "",
    val services: List<MiotServiceSpec> = emptyList(),
)

@Serializable
data class MiotServiceSpec(
    val iid: Int,
    val type: String = "",
    val description: String = "",
    val properties: List<MiotPropertySpec> = emptyList(),
)

@Serializable
data class MiotPropertySpec(
    val iid: Int,
    val type: String = "",
    val description: String = "",
    val format: String = "",
    val access: List<String> = emptyList(),
    val unit: String? = null,
    @SerialName("value-range")
    val valueRange: List<Double>? = null,
    @SerialName("value-list")
    val valueList: List<MiotValueItem>? = null,
) {
    val isReadable: Boolean
        get() = access.any { it.equals("read", ignoreCase = true) }
}

@Serializable
data class MiotValueItem(
    val value: Int,
    val description: String = "",
)

@Serializable
data class MiotPropRequest(
    val did: String,
    val siid: Int,
    val piid: Int,
)

@Serializable
data class MiotPropValue(
    val did: String = "",
    val siid: Int = 0,
    val piid: Int = 0,
    val code: Int = 0,
    val value: JsonElement? = null,
    val updateTimeSec: Long? = null,
    val exeTimeMs: Int? = null,
)

enum class AcHealthStatus {
    NORMAL,
    WARNING,
    FAULT,
    UNKNOWN,
}

enum class DevicePillStatus {
    RUNNING,
    OFF,
    FAULT,
    OFFLINE,
    UNKNOWN,
}

/**
 * Flattened, human-readable MIoT property entry for the Raw MIoT Inspector.
 */
data class MappedPropertyItem(
    val siid: Int,
    val piid: Int,
    val serviceName: String,
    val serviceType: String,
    val propertyName: String,
    val propertyType: String,
    val rawValue: String,
    val displayValue: String,
    val unit: String?,
    val code: Int,
    val serviceZh: String? = null,
    val propertyZh: String? = null,
    val valueZh: String? = null,
) {
    val idLabel: String
        get() = "$siid.$piid"

    val isSupported: Boolean
        get() = code == 0
}

/**
 * Structured Air Conditioner telemetry snapshot derived from MIoT-Spec properties.
 */
data class AirConditionerSnapshot(
    val device: MijiaDevice,
    val specDescription: String,
    val isOn: Boolean?,
    val targetTemperature: Double?,
    val indoorTemperature: Double?,
    val modeText: String?,
    val fanLevelText: String?,
    val verticalSwing: Boolean?,
    val horizontalSwing: Boolean?,
    val heaterOn: Boolean?,
    val ecoOn: Boolean?,
    val powerWatts: Double?,
    val energyKwh: Double?,
    val faultCode: Int?,
    val faultDescription: String?,
    val healthStatus: AcHealthStatus,
    val allReadableProperties: List<MappedPropertyItem>,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val relativeHumidity: Double? = null,
    val realHeaterOn: Boolean? = null,
    val indoorPipeTemp: Double? = null,
    val outdoorTemp: Double? = null,
    val outdoorPipeTemp: Double? = null,
    val outdoorExhaustTemp: Double? = null,
    val compressorFrequency: Double? = null,
    val outdoorVoltage: Double? = null,
    val outdoorCurrent: Double? = null,
    val expansionValve: Int? = null,
    val moduleTemp: Double? = null,
    val runningDurationHours: Double? = null,
    val indoorFanSpeedRpm: Int? = null,
    val realIndoorFanLevel: String? = null,
    val outdoorFanLevel: String? = null,
    val fanPercent: Int? = null,
    val fourWayValveOn: Boolean? = null,
    val protectionFlagText: String? = null,
    val protectionFlagCode: Int? = null,
    val dewPointTemp: Double? = null,
    val isLiveDirectRead: Boolean = false,
    val hardwareUpdateTimeSec: Long? = null,
) {
    val temperatureDelta: Double?
        get() = if (indoorTemperature != null && targetTemperature != null) {
            indoorTemperature - targetTemperature
        } else {
            null
        }

    val estimatedOutdoorPowerVa: Double?
        get() = if (outdoorVoltage != null && outdoorCurrent != null) {
            outdoorVoltage * outdoorCurrent
        } else {
            null
        }

    val indoorCoilDeltaTemp: Double?
        get() = if (indoorPipeTemp != null && indoorTemperature != null) {
            indoorPipeTemp - indoorTemperature
        } else {
            null
        }

    val frostDefrostHint: String?
        get() {
            val isHeatMode = modeText?.contains("heat", ignoreCase = true) == true
            val compActive = (compressorFrequency ?: 0.0) > 0.0
            return when {
                isHeatMode && isOn == true && compActive && fourWayValveOn == false ->
                    "疑似正在化霜 (制热中四通阀关闭)"
                outdoorPipeTemp != null && outdoorPipeTemp <= 0.0 && fourWayValveOn == true ->
                    "外机盘管 ≤ 0°C，注意结霜"
                fourWayValveOn == true -> "四通阀开启 (制热/除霜切换)"
                fourWayValveOn == false -> "四通阀关闭"
                else -> null
            }
        }
}

enum class HistoryTimeRange(val label: String, val days: Int) {
    LAST_24H("近24小时", 1),
    LAST_7D("近7天", 7),
    LAST_30D("近30天", 30),
    LAST_90D("近90天", 90),
}

enum class PropHistoryMetric(val key: String, val label: String, val unit: String) {
    POWER_SWITCH("2.1", "开关机", ""),
    TARGET_TEMP("2.4", "设定温度", "°C"),
    COMPRESSOR_FREQ("12.11", "压机频率", "Hz"),
    OUTDOOR_CURRENT("12.13", "外机电流", "A"),
    PROTECTION_FLAG("13.1", "保护标志", ""),
    INDOOR_PIPE("12.1", "内机盘管", "°C"),
}

data class HistoryPoint(
    val timestampSec: Long,
    val value: Double?,
    val rawText: String,
)

data class AcHistoryBundle(
    val did: String,
    val range: HistoryTimeRange,
    val metric: PropHistoryMetric,
    val dailyEnergyKwh: List<HistoryPoint> = emptyList(),
    val hourlyIndoorTemp: List<HistoryPoint> = emptyList(),
    val propHistory: List<HistoryPoint> = emptyList(),
    val loadedAtMs: Long = System.currentTimeMillis(),
)

enum class HomeMonitorCategory(val label: String) {
    ENVIRONMENT("环境与空气"),
    POWER("插座与功耗"),
    DRYER("热泵干衣机"),
    BATTERY("全屋电池"),
}

data class EnvironmentDeviceCardData(
    val device: MijiaDevice,
    val categoryLabel: String,
    val isOn: Boolean? = null,
    val temperature: Double? = null,
    val humidity: Double? = null,
    val pm25: Int? = null,
    val fanSpeedRpm: Int? = null,
    val filterLifePercent: Int? = null,
    val waterTankFull: Boolean? = null,
    val batteryPercent: Int? = null,
    val modeText: String? = null,
)

data class PowerPlugCardData(
    val device: MijiaDevice,
    val isOn: Boolean? = null,
    val powerWatts: Double? = null,
    val internalTemp: Double? = null,
    val todayKwh: Double? = null,
    val sevenDayTotalKwh: Double? = null,
    val dailyHistory: List<HistoryPoint> = emptyList(),
)

data class DryerCardData(
    val device: MijiaDevice,
    val isOn: Boolean? = null,
    val statusText: String? = null,
    val modeText: String? = null,
    val leftMinutes: Int? = null,
    val dryingLevelText: String? = null,
    val temperature: Double? = null,
    val faultCode: Int? = null,
    val extraItems: List<Pair<String, String>> = emptyList(),
)

data class BatteryDeviceItem(
    val device: MijiaDevice,
    val categoryLabel: String,
    val batteryPercent: Int?,
    val statusNote: String? = null,
)

class MijiaAuthExpiredException(message: String = "米家登录凭证已过期，请重新扫码登录") : Exception(message)

class MijiaApiException(message: String, val code: Int? = null) : Exception(message)
