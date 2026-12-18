package com.mijia.acmonitor.data.mijia

import kotlin.math.roundToInt

/**
 * Rich realistic mock repository for previewing Fluent 2 layouts, multi-home switching,
 * selectable cloud history charts, Chinese inspector annotations, and whole-home telemetry.
 */
class MockMijiaRepository {

    private var refreshTick = 0

    private val mockHomes = listOf(
        MijiaHome(
            id = "home_main",
                name = "我的家",
                dids = listOf(
                    "mock_ac_master",
                    "mock_ac_dining",
                    "mock_plug_pc",
                    "mock_env_living_ht",
                    "mock_env_purifier",
                    "mock_dryer_1",
                    "mock_lock_door",
                ),
                rooms = listOf(
                    MijiaRoom(id = "r1", name = "卧室", dids = listOf("mock_ac_master", "mock_env_purifier")),
                    MijiaRoom(id = "r2", name = "餐厅", dids = listOf("mock_ac_dining", "mock_env_living_ht")),
                    MijiaRoom(id = "r3", name = "书房", dids = listOf("mock_plug_pc")),
                    MijiaRoom(id = "r4", name = "阳台", dids = listOf("mock_dryer_1")),
                    MijiaRoom(id = "r5", name = "玄关", dids = listOf("mock_lock_door")),
                ),
            ),
            MijiaHome(
                id = "home_office",
                name = "工作室",
                dids = listOf("mock_ac_living", "mock_ac_study", "mock_smoke_office"),
                rooms = listOf(
                    MijiaRoom(id = "r6", name = "客厅", dids = listOf("mock_ac_living")),
                    MijiaRoom(id = "r7", name = "书房", dids = listOf("mock_ac_study", "mock_smoke_office")),
                ),
            ),
        )

    private val mockDevices = listOf(
        MijiaDevice(
            did = "mock_ac_living",
            name = "客厅空调",
            model = "xiaomi.aircondition.m9",
            isOnline = true,
            specType = "urn:miot-spec-v2:device:air-conditioner:0000A004:xiaomi-m9:7",
            homeId = "home_office",
            homeName = "工作室",
            roomName = "客厅",
        ),
        MijiaDevice(
            did = "mock_ac_master",
            name = "卧室空调",
            model = "xiaomi.aircondition.m27",
            isOnline = true,
            specType = "urn:miot-spec-v2:device:air-conditioner:0000A004:xiaomi-m27:4",
            homeId = "home_main",
            homeName = "我的家",
            roomName = "卧室",
        ),
        MijiaDevice(
            did = "mock_ac_study",
            name = "老款空调伴侣",
            model = "lumi.acpartner.mcn02",
            isOnline = false,
            specType = "urn:miot-spec-v2:device:air-conditioner:0000A004:lumi-mcn02:1",
            homeId = "home_office",
            homeName = "工作室",
            roomName = "书房",
        ),
    )

    fun loadHomesAndDevices(): Pair<List<MijiaHome>, List<MijiaDevice>> = mockHomes to mockDevices

    fun loadSnapshot(device: MijiaDevice): AirConditionerSnapshot {
        refreshTick++
        val jitter = ((refreshTick % 3) - 1) * 0.1
        return when (device.did) {
            "mock_ac_living" -> buildLivingRoomSnapshot(device, jitter)
            "mock_ac_master" -> buildMasterSnapshot(device, jitter)
            else -> buildStudyFaultSnapshot(device)
        }
    }

    fun loadAcHistory(
        did: String,
        range: HistoryTimeRange,
        metric: PropHistoryMetric,
    ): AcHistoryBundle {
        val nowSec = System.currentTimeMillis() / 1000L
        val dayCount = range.days.coerceAtMost(30)
        val dailyEnergy = (dayCount - 1 downTo 0).map { offset ->
            val ts = nowSec - offset * 86_400L
            val kwh = if (offset == 0) 1.42 else (4.2 + ((offset * 17) % 45) / 10.0)
            HistoryPoint(ts, kwh, String.format("%.2f", kwh))
        }
        val hourCount = (range.days * 24).coerceIn(12, 48)
        val hourlyTemp = (hourCount - 1 downTo 0).map { offset ->
            val ts = nowSec - offset * 3_600L
            val base = if (did == "mock_ac_master") 20.1 else 14.2
            val temp = ((base + ((offset % 7) - 3) * 0.4) * 10).roundToInt() / 10.0
            HistoryPoint(ts, temp, temp.toString())
        }
        val propHistory = if (did == "mock_ac_master") {
            emptyList() // Mirrors real m27 behavior where prop log is unavailable
        } else {
            (7 downTo 0).map { idx ->
                val ts = nowSec - idx * 1_800L
                val (v, txt) = when (metric) {
                    PropHistoryMetric.POWER_SWITCH -> if (idx % 2 == 0) 1.0 to "true" else 0.0 to "false"
                    PropHistoryMetric.TARGET_TEMP -> (23.0 + (idx % 3)) to "${23 + (idx % 3)}"
                    PropHistoryMetric.COMPRESSOR_FREQ -> (32.0 + idx * 4.5) to "${32 + idx * 4.5}"
                    PropHistoryMetric.OUTDOOR_CURRENT -> (1.8 + (idx % 4) * 0.6) to "${1.8 + (idx % 4) * 0.6}"
                    PropHistoryMetric.PROTECTION_FLAG -> -7.0 to "-7"
                    PropHistoryMetric.INDOOR_PIPE -> (28.0 + idx * 1.1) to "${28.0 + idx * 1.1}"
                }
                HistoryPoint(ts, v, txt)
            }
        }
        return AcHistoryBundle(
            did = did,
            range = range,
            metric = metric,
            dailyEnergyKwh = dailyEnergy,
            hourlyIndoorTemp = hourlyTemp,
            propHistory = propHistory,
        )
    }

    fun loadEnvironmentCards(homeId: String): List<EnvironmentDeviceCardData> {
        val all = listOf(
            EnvironmentDeviceCardData(
                device = MijiaDevice("mock_env_living_ht", "餐厅温湿度计", "miaomiaoce.sensor_ht.t2", true, homeId = "home_main", homeName = "我的家", roomName = "餐厅"),
                categoryLabel = "温湿度计",
                temperature = 20.8,
                humidity = 46.0,
                batteryPercent = 78,
            ),
            EnvironmentDeviceCardData(
                device = MijiaDevice("mock_env_purifier", "卧室空气净化器", "zhimi.airpurifier.v6", true, homeId = "home_main", homeName = "我的家", roomName = "卧室"),
                categoryLabel = "空气净化器",
                isOn = true,
                temperature = 21.1,
                humidity = 44.0,
                pm25 = 14,
                fanSpeedRpm = 680,
                filterLifePercent = 64,
            ),
            EnvironmentDeviceCardData(
                device = MijiaDevice("mock_env_dehum", "米家智能除湿机 30L", "xiaomi.derh.30l", true, homeId = "home_main", homeName = "我的家", roomName = "客厅"),
                categoryLabel = "除湿机",
                isOn = false,
                humidity = 48.0,
                waterTankFull = false,
            ),
        )
        return if (homeId.isBlank()) all else all.filter { it.device.homeId == homeId }
    }

    fun loadPowerPlugCards(homeId: String): List<PowerPlugCardData> {
        val nowSec = System.currentTimeMillis() / 1000L
        val all = listOf(
            PowerPlugCardData(
                device = MijiaDevice("mock_plug_pc", "电脑插座", "chuangmi.plug.212a01", true, homeId = "home_main", homeName = "我的家", roomName = "书房"),
                isOn = true,
                powerWatts = 186.4,
                internalTemp = 31.2,
                todayKwh = 1.65,
                sevenDayTotalKwh = 14.8,
                dailyHistory = (6 downTo 0).map { d -> HistoryPoint(nowSec - d * 86_400L, 1.8 + d * 0.15, "") },
            ),
            PowerPlugCardData(
                device = MijiaDevice("mock_ac_partner", "空调插座", "lumi.acpartner.mcn02", true, homeId = "home_office", homeName = "工作室", roomName = "大厅"),
                isOn = true,
                powerWatts = 642.0,
                internalTemp = null,
                todayKwh = 3.92,
                sevenDayTotalKwh = 28.4,
            ),
        )
        return if (homeId.isBlank()) all else all.filter { it.device.homeId == homeId }
    }

    fun loadDryerCards(homeId: String): List<DryerCardData> {
        val all = listOf(
            DryerCardData(
                device = MijiaDevice("mock_dryer_1", "米家互联网热泵干衣机 10kg", "mibx5.dry.v2", true, homeId = "home_main", homeName = "我的家", roomName = "阳台"),
                isOn = true,
                statusText = "烘干中",
                modeText = "混合烘干",
                leftMinutes = 38,
                dryingLevelText = "即穿标准",
                temperature = 52.5,
                faultCode = 0,
                extraItems = listOf("门锁状态" to "已落锁", "绒毛滤网提示" to "正常", "除皱防缠绕" to "开启"),
            )
        )
        return if (homeId.isBlank()) all else all.filter { it.device.homeId == homeId }
    }

    fun loadBatteryItems(homeId: String): List<BatteryDeviceItem> {
        val all = listOf(
            BatteryDeviceItem(
                device = MijiaDevice("mock_lock_door", "大门智能门锁", "xiaomi.lock.b03", true, homeId = "home_main", homeName = "我的家", roomName = "玄关"),
                categoryLabel = "智能门锁",
                batteryPercent = 14,
                statusNote = "建议尽快更换电池",
            ),
            BatteryDeviceItem(
                device = MijiaDevice("mock_smoke_office", "小米烟感卫士", "lumi.sensor_smoke.mcn02", true, homeId = "home_office", homeName = "工作室", roomName = "书房"),
                categoryLabel = "烟感卫士",
                batteryPercent = 62,
            ),
            BatteryDeviceItem(
                device = MijiaDevice("mock_env_living_ht", "餐厅温湿度计", "miaomiaoce.sensor_ht.t2", true, homeId = "home_main", homeName = "我的家", roomName = "餐厅"),
                categoryLabel = "温湿度计",
                batteryPercent = 78,
            ),
        )
        return if (homeId.isBlank()) all else all.filter { it.device.homeId == homeId }
    }

    private fun buildLivingRoomSnapshot(device: MijiaDevice, jitter: Double): AirConditionerSnapshot {
        val indoor = ((21.4 + jitter) * 10).roundToInt() / 10.0
        val props = listOf(
            prop(1, 1, "Device Information", "Device Manufacturer", "xiaomi", "xiaomi"),
            prop(1, 2, "Device Information", "Device Model", device.model, device.model),
            prop(1, 4, "Device Information", "Current Firmware Version", "1.1.3.0062", "1.1.3.0062"),
            prop(2, 1, "Air Conditioner", "Switch Status", "true", "开启 (true)"),
            prop(2, 2, "Air Conditioner", "Mode", "5", "Heat (5)"),
            prop(2, 3, "Air Conditioner", "Device Fault", "0", "0"),
            prop(2, 4, "Air Conditioner", "Target Temperature", "26", "26 °C", "celsius"),
            prop(2, 7, "Air Conditioner", "ECO", "false", "关闭 (false)"),
            prop(2, 9, "Air Conditioner", "Heater", "true", "开启 (true)"),
            prop(3, 2, "Fan Control", "Fan Level", "5", "Level5 (5)"),
            prop(3, 4, "Fan Control", "Vertical Swing", "true", "开启 (true)"),
            prop(4, 7, "Environment", "Temperature", indoor.toString(), "$indoor °C", "celsius"),
            prop(4, 9, "Environment", "Relative Humidity", "48", "48 %", "percentage"),
            prop(10, 1, "enhance", "fan-percent", "58", "58"),
            prop(20, 1, "Power Consumption", "Power Consumption", "3663.84", "3663.84 kWh", "kilowatt_hour"),
            prop(12, 1, "machine-state", "indoor-pipe-temp", "38.6", "38.6 °C", "celsius"),
            prop(12, 3, "machine-state", "indoor-fan-speed", "840", "840"),
            prop(12, 4, "machine-state", "real-heater-switch", "true", "开启 (true)"),
            prop(12, 5, "machine-state", "realindoor-fan-lever", "4", "Lever4 (4)"),
            prop(12, 7, "machine-state", "outdoor-temp", "2.1", "2.1 °C", "celsius"),
            prop(12, 8, "machine-state", "outdoor-pipe-temp", "-0.4", "-0.4 °C", "celsius"),
            prop(12, 9, "machine-state", "outdoor-exhaust-temp", "64.2", "64.2 °C", "celsius"),
            prop(12, 10, "machine-state", "outdoor-fan-lever", "3", "Lever3 (3)"),
            prop(12, 11, "machine-state", "compressor-frequency", "54", "54 Hz"),
            prop(12, 12, "machine-state", "fourway-valve-switch", "true", "开启 (true)"),
            prop(12, 13, "machine-state", "outdoor-mach-current", "3.8", "3.8 A"),
            prop(12, 14, "machine-state", "outdoor-mach-voltage", "229", "229 V"),
            prop(12, 15, "machine-state", "expansion-valve", "312", "312"),
            prop(12, 21, "machine-state", "dew-point-temper", "12.1", "12.1"),
            prop(12, 25, "machine-state", "module-temp", "41", "41 °C", "celsius"),
            prop(13, 1, "flag-bit", "fault-value", "-7", "P2.1 CLEAR (-7)"),
            prop(9, 5, "maintenance", "running-duration", "4860.4", "4860.4 h"),
        )
        return AirConditionerSnapshot(
            device = device,
            specDescription = "Air Conditioner (Mock)",
            isOn = true,
            targetTemperature = 26.0,
            indoorTemperature = indoor,
            modeText = "Heat (5)",
            fanLevelText = "Level5 (5)",
            verticalSwing = true,
            horizontalSwing = false,
            heaterOn = true,
            ecoOn = false,
            powerWatts = null,
            energyKwh = 3663.84,
            faultCode = 0,
            faultDescription = "0",
            healthStatus = AcHealthStatus.NORMAL,
            allReadableProperties = props,
            relativeHumidity = 48.0,
            realHeaterOn = true,
            indoorPipeTemp = 38.6,
            outdoorTemp = 2.1,
            outdoorPipeTemp = -0.4,
            outdoorExhaustTemp = 64.2,
            compressorFrequency = 54.0,
            outdoorVoltage = 229.0,
            outdoorCurrent = 3.8,
            expansionValve = 312,
            moduleTemp = 41.0,
            runningDurationHours = 4860.4,
            indoorFanSpeedRpm = 840,
            realIndoorFanLevel = "Lever4 (4)",
            outdoorFanLevel = "Lever3 (3)",
            fanPercent = 58,
            fourWayValveOn = true,
            protectionFlagText = "P2.1 CLEAR (-7)",
            protectionFlagCode = -7,
            dewPointTemp = 12.1,
        )
    }

    private fun buildMasterSnapshot(device: MijiaDevice, jitter: Double): AirConditionerSnapshot {
        val indoor = ((20.3 + jitter) * 10).roundToInt() / 10.0
        val props = listOf(
            prop(1, 2, "Device Information", "Device Model", device.model, device.model),
            prop(2, 1, "Air Conditioner", "Switch Status", "true", "开启 (true)"),
            prop(2, 2, "Air Conditioner", "Mode", "5", "Heat (5)"),
            prop(2, 3, "Air Conditioner", "Device Fault", "0", "0"),
            prop(2, 4, "Air Conditioner", "Target Temperature", "20", "20 °C", "celsius"),
            prop(2, 7, "Air Conditioner", "ECO", "false", "关闭 (false)"),
            prop(2, 9, "Air Conditioner", "Heater", "false", "关闭 (false)"),
            prop(3, 2, "Fan Control", "Fan Level", "0", "Auto (0)"),
            prop(3, 5, "Fan Control", "Horizontal Swing", "true", "开启 (true)"),
            prop(4, 7, "Environment", "Temperature", indoor.toString(), "$indoor °C", "celsius"),
            prop(4, 9, "Environment", "Relative Humidity", "43", "43 %", "percentage"),
            prop(12, 1, "machine-state", "indoor-pipe-temp", "36.3", "36.3 °C", "celsius"),
            prop(12, 3, "machine-state", "indoor-fan-speed", "720", "720"),
            prop(12, 5, "machine-state", "realindoor-fan-lever", "3", "Lever3 (3)"),
            prop(12, 7, "machine-state", "outdoor-temp", "2.6", "2.6 °C", "celsius"),
            prop(12, 8, "machine-state", "outdoor-pipe-temp", "-0.1", "-0.1 °C", "celsius"),
            prop(12, 9, "machine-state", "outdoor-exhaust-temp", "59.3", "59.3 °C", "celsius"),
            prop(12, 10, "machine-state", "outdoor-fan-lever", "2", "Lever2 (2)"),
            prop(12, 11, "machine-state", "compressor-frequency", "35", "35 Hz"),
            prop(12, 12, "machine-state", "fourway-valve-switch", "true", "开启 (true)"),
            prop(12, 13, "machine-state", "outdoor-mach-current", "2.8", "2.8 A"),
            prop(12, 14, "machine-state", "outdoor-mach-voltage", "212", "212 V"),
            prop(12, 15, "machine-state", "expansion-valve", "75", "75"),
            prop(12, 21, "machine-state", "dew-point-temper", "7.4", "7.4"),
            prop(12, 25, "machine-state", "module-temp", "24.0", "24.0 °C", "celsius"),
            prop(13, 1, "flag-bit", "fault-value", "0", "CLEAR (0)"),
            prop(9, 5, "maintenance", "running-duration", "6867.2", "6867.2 h"),
        )
        return AirConditionerSnapshot(
            device = device,
            specDescription = "Air Conditioner (Mock)",
            isOn = true,
            targetTemperature = 20.0,
            indoorTemperature = indoor,
            modeText = "Heat (5)",
            fanLevelText = "Auto (0)",
            verticalSwing = false,
            horizontalSwing = true,
            heaterOn = false,
            ecoOn = false,
            powerWatts = null,
            energyKwh = null,
            faultCode = 0,
            faultDescription = "0",
            healthStatus = AcHealthStatus.NORMAL,
            allReadableProperties = props,
            relativeHumidity = 43.0,
            indoorPipeTemp = 36.3,
            outdoorTemp = 2.6,
            outdoorPipeTemp = -0.1,
            outdoorExhaustTemp = 59.3,
            compressorFrequency = 35.0,
            outdoorVoltage = 212.0,
            outdoorCurrent = 2.8,
            expansionValve = 75,
            moduleTemp = 24.0,
            runningDurationHours = 6867.2,
            indoorFanSpeedRpm = 720,
            realIndoorFanLevel = "Lever3 (3)",
            outdoorFanLevel = "Lever2 (2)",
            fourWayValveOn = true,
            protectionFlagText = "CLEAR (0)",
            protectionFlagCode = 0,
            dewPointTemp = 7.4,
        )
    }

    private fun buildStudyFaultSnapshot(device: MijiaDevice): AirConditionerSnapshot {
        val props = listOf(
            prop(1, 2, "Device Information", "Device Model", device.model, device.model),
            prop(2, 1, "Air Conditioner", "Switch Status", "false", "关闭 (false)"),
            prop(2, 2, "Air Conditioner", "Mode", "0", "Auto (0)"),
            prop(2, 3, "Air Conditioner", "Device Fault", "4", "E4 通信异常 (4)"),
            prop(2, 4, "Air Conditioner", "Target Temperature", "26", "26 °C", "celsius"),
        )
        return AirConditionerSnapshot(
            device = device,
            specDescription = "AC Partner (Mock)",
            isOn = false,
            targetTemperature = 26.0,
            indoorTemperature = null,
            modeText = "Auto (0)",
            fanLevelText = null,
            verticalSwing = null,
            horizontalSwing = null,
            heaterOn = null,
            ecoOn = null,
            powerWatts = null,
            energyKwh = null,
            faultCode = 4,
            faultDescription = "E4 通信异常 (4)",
            healthStatus = AcHealthStatus.FAULT,
            allReadableProperties = props,
        )
    }

    private fun prop(
        siid: Int,
        piid: Int,
        serviceName: String,
        propName: String,
        raw: String,
        display: String,
        unit: String? = null,
    ) = MappedPropertyItem(
        siid = siid,
        piid = piid,
        serviceName = serviceName,
        serviceType = "urn:miot-spec-v2:service:${serviceName.lowercase()}",
        propertyName = propName,
        propertyType = "urn:miot-spec-v2:property:${propName.lowercase()}",
        rawValue = raw,
        displayValue = display,
        unit = unit,
        code = 0,
        serviceZh = MiotZhGlossary.translateService(serviceName),
        propertyZh = MiotZhGlossary.translateProperty(propName),
        valueZh = MiotZhGlossary.translateValueHint(display),
    )
}
