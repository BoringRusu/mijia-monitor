package com.mijia.acmonitor.data.mijia

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Communicates with `api.io.mi.com` using Mijia RC4-drop1024 signed payloads and caches
 * MIoT-Spec definitions from `miot-spec.org` locally.
 */
class MijiaDeviceRepository(
    private val specCacheDir: File,
    baseClient: OkHttpClient = OkHttpClient(),
    private val json: Json = MijiaAuthRepository.DefaultMijiaJson,
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    init {
        if (!specCacheDir.exists()) {
            specCacheDir.mkdirs()
        }
    }

    suspend fun fetchDevices(session: MijiaSession): List<MijiaDevice> = withContext(Dispatchers.IO) {
        val collected = mutableListOf<MijiaDevice>()
        var startDid: String? = null
        var pageCount = 0

        while (pageCount < 10) {
            pageCount++
            val payload = buildJsonObject {
                put("limit", 200)
                put("get_split_device", true)
                put("support_smart_home", true)
                put("get_cariot_device", true)
                put("get_third_device", false)
                if (!startDid.isNullOrBlank()) {
                    put("start_did", startDid)
                }
            }.toString()

            val resp = try {
                executeEncryptedPost(session, "/v2/home/device_list_page", payload)
            } catch (e: MijiaAuthExpiredException) {
                throw e
            } catch (_: Exception) {
                if (pageCount == 1) {
                    return@withContext fetchDevicesLegacy(session)
                }
                break
            }

            val result = resp["result"]?.jsonObject ?: break
            val list = result["list"]?.jsonArray ?: JsonArray(emptyList())
            for (item in list) {
                parseDevice(item.jsonObject)?.let(collected::add)
            }

            val hasMore = result["has_more"]?.jsonPrimitive?.booleanOrNull ?: false
            val nextStartDid = result["next_start_did"]?.jsonPrimitive?.contentOrNull
            if (!hasMore || nextStartDid.isNullOrBlank() || nextStartDid == startDid) {
                break
            }
            startDid = nextStartDid
        }

        if (collected.isEmpty()) {
            return@withContext fetchDevicesLegacy(session)
        }
        collected.distinctBy { it.did }
    }

    suspend fun fetchHomes(session: MijiaSession): List<MijiaHome> = withContext(Dispatchers.IO) {
        val payload = """{"fg":true,"fetch_share":true,"fetch_share_dev":true,"limit":300,"app_ver":7}"""
        val resp = executeEncryptedPost(session, "/v2/homeroom/gethome", payload)
        val homeList = resp["result"]?.jsonObject?.get("homelist")?.jsonArray ?: return@withContext emptyList()
        homeList.mapNotNull { element ->
            val obj = element.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "家庭 $id" }
            val homeDids = obj["dids"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            val rooms = obj["roomlist"]?.jsonArray?.mapNotNull { roomEl ->
                val rObj = roomEl.jsonObject
                val rId = rObj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val rName = rObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rDids = rObj["dids"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
                MijiaRoom(id = rId, name = rName, dids = rDids)
            }.orEmpty()
            MijiaHome(id = id, name = name, dids = homeDids, rooms = rooms)
        }
    }

    suspend fun fetchDevicesWithHomes(session: MijiaSession): Pair<List<MijiaHome>, List<MijiaDevice>> =
        withContext(Dispatchers.IO) {
            val homes = try {
                fetchHomes(session)
            } catch (e: MijiaAuthExpiredException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val devices = fetchDevices(session)
            val enriched = enrichDevicesWithHomes(devices, homes)
            homes to enriched
        }

    fun enrichDevicesWithHomes(
        devices: List<MijiaDevice>,
        homes: List<MijiaHome>,
    ): List<MijiaDevice> {
        val didLocationMap = mutableMapOf<String, Triple<String, String, String>>()
        for (home in homes) {
            for (did in home.dids) {
                didLocationMap.putIfAbsent(did, Triple(home.id, home.name, ""))
            }
            for (room in home.rooms) {
                for (did in room.dids) {
                    didLocationMap[did] = Triple(home.id, home.name, room.name)
                }
            }
        }
        return devices.map { dev ->
            val loc = didLocationMap[dev.did]
            if (loc != null) {
                dev.copy(homeId = loc.first, homeName = loc.second, roomName = loc.third)
            } else {
                dev
            }
        }.sortedWith(compareByDescending<MijiaDevice> { it.isOnline }.thenBy { it.name })
    }

    private suspend fun fetchDevicesLegacy(session: MijiaSession): List<MijiaDevice> {
        val payload = """{"getVirtualModel":false,"getHuamiDevices":0}"""
        val resp = executeEncryptedPost(session, "/home/device_list", payload)
        val list = resp["result"]?.jsonObject?.get("list")?.jsonArray ?: return emptyList()
        return list.mapNotNull { parseDevice(it.jsonObject) }.distinctBy { it.did }
    }

    private fun parseDevice(obj: JsonObject): MijiaDevice? {
        val did = obj["did"]?.jsonPrimitive?.contentOrNull ?: return null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { did }
        val model = obj["model"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val isOnline = obj["isOnline"]?.jsonPrimitive?.booleanOrNull ?: false
        val specType = obj["spec_type"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val localIp = obj["localip"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val ssid = obj["ssid"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return MijiaDevice(
            did = did,
            name = name,
            model = model,
            isOnline = isOnline,
            specType = specType,
            localIp = localIp,
            ssid = ssid,
        )
    }

    fun filterAirConditioners(devices: List<MijiaDevice>): List<MijiaDevice> {
        return devices.filter { device ->
            val specLower = device.specType.lowercase()
            val modelLower = device.model.lowercase()
            specLower.contains("air-conditioner") ||
                specLower.contains("aircondition") ||
                modelLower.contains("aircondition") ||
                modelLower.contains("air-conditioner") ||
                modelLower.contains(".airc.") ||
                modelLower.contains(".ac.")
        }
    }

    fun filterEnvironmentDevices(devices: List<MijiaDevice>): List<MijiaDevice> {
        return devices.filter { device ->
            val hay = "${device.specType} ${device.model}".lowercase()
            hay.contains("air-purifier") ||
                hay.contains("airpurifier") ||
                hay.contains("dehumidifier") ||
                hay.contains("derh") ||
                hay.contains("temperature-humidity-sensor") ||
                hay.contains("sensor_ht") ||
                hay.contains("humidifier")
        }
    }

    fun filterPowerPlugDevices(devices: List<MijiaDevice>): List<MijiaDevice> {
        return devices.filter { device ->
            val hay = "${device.specType} ${device.model}".lowercase()
            hay.contains(":outlet:") ||
                hay.contains(".plug.") ||
                hay.contains("acpartner")
        }
    }

    fun filterDryerDevices(devices: List<MijiaDevice>): List<MijiaDevice> {
        return devices.filter { device ->
            val hay = "${device.specType} ${device.model}".lowercase()
            hay.contains(":dryer:") || hay.contains(".dry.")
        }
    }

    fun filterBatteryDevices(devices: List<MijiaDevice>): List<MijiaDevice> {
        return devices.filter { device ->
            val hay = "${device.specType} ${device.model}".lowercase()
            hay.contains(":lock:") ||
                hay.contains(".lock.") ||
                hay.contains("smoke-sensor") ||
                hay.contains("sensor_smoke") ||
                hay.contains("temperature-humidity-sensor") ||
                hay.contains("sensor_ht") ||
                hay.contains(":scale:") ||
                hay.contains(".scales.") ||
                hay.contains(":toothbrush:") ||
                hay.contains(".toothbrush.")
        }
    }

    suspend fun fetchStatistics(
        session: MijiaSession,
        did: String,
        dataType: String,
        key: String,
        startSec: Long,
        endSec: Long,
        limit: Int = 31,
    ): List<HistoryPoint> {
        val payload = buildJsonObject {
            put("did", did)
            put("key", key)
            put("data_type", dataType)
            put("time_start", startSec)
            put("time_end", endSec)
            put("limit", limit)
        }.toString()
        val resp = executeEncryptedPost(session, "/v2/user/statistics", payload)
        return parseHistoryPoints(resp["result"])
    }

    suspend fun fetchPropHistory(
        session: MijiaSession,
        did: String,
        key: String,
        startSec: Long,
        endSec: Long,
        limit: Int = 50,
    ): List<HistoryPoint> {
        val payload = buildJsonObject {
            put("uid", session.userId)
            put("did", did)
            put("type", "prop")
            put("key", key)
            put("time_start", startSec)
            put("time_end", endSec)
            put("limit", limit)
        }.toString()
        val resp = executeEncryptedPost(session, "/user/get_user_device_data", payload)
        return parseHistoryPoints(resp["result"])
    }

    suspend fun fetchAcHistory(
        session: MijiaSession,
        did: String,
        range: HistoryTimeRange,
        metric: PropHistoryMetric,
    ): AcHistoryBundle = withContext(Dispatchers.IO) {
        val endSec = System.currentTimeMillis() / 1000L
        val startSec = endSec - range.days.toLong() * 86_400L

        val dailyEnergy = try {
            fetchStatistics(
                session = session,
                did = did,
                dataType = "stat_day_v3",
                key = "20.1",
                startSec = startSec,
                endSec = endSec,
                limit = range.days.coerceIn(7, 90),
            )
        } catch (e: MijiaAuthExpiredException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        delay(180)

        val hourlyTemp = try {
            fetchStatistics(
                session = session,
                did = did,
                dataType = "stat_hour_v3",
                key = "4.7",
                startSec = startSec,
                endSec = endSec,
                limit = (range.days * 24).coerceIn(24, 168),
            )
        } catch (e: MijiaAuthExpiredException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        delay(180)

        val propHistory = try {
            fetchPropHistory(
                session = session,
                did = did,
                key = metric.key,
                startSec = startSec,
                endSec = endSec,
                limit = 60,
            )
        } catch (e: MijiaAuthExpiredException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        AcHistoryBundle(
            did = did,
            range = range,
            metric = metric,
            dailyEnergyKwh = dailyEnergy,
            hourlyIndoorTemp = hourlyTemp,
            propHistory = propHistory,
        )
    }

    fun parseHistoryPoints(resultElement: JsonElement?): List<HistoryPoint> {
        val arr: JsonArray = when (resultElement) {
            is JsonArray -> resultElement
            is JsonObject -> (resultElement["list"] as? JsonArray)
                ?: (resultElement["data"] as? JsonArray)
                ?: return emptyList()
            else -> return emptyList()
        }

        return arr.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val rawTs = obj["time"]?.jsonPrimitive?.longOrNull
                ?: obj["ts"]?.jsonPrimitive?.longOrNull
                ?: return@mapNotNull null
            val timestampSec = if (rawTs > 10_000_000_000L) rawTs / 1000L else rawTs
            val valEl = obj["value"] ?: obj["data"]
            val unwrapped = unwrapHistoryValue(valEl)
            val numeric = unwrapped.toDoubleOrNull() ?: when (unwrapped.lowercase()) {
                "true" -> 1.0
                "false" -> 0.0
                else -> null
            }
            HistoryPoint(
                timestampSec = timestampSec,
                value = numeric,
                rawText = unwrapped,
            )
        }.sortedBy { it.timestampSec }
    }

    private fun unwrapHistoryValue(element: JsonElement?): String {
        if (element == null) return ""
        val raw = if (element is JsonPrimitive) element.content else element.toString()
        val trimmed = raw.trim()
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            return inner.trim('"')
        }
        return trimmed.trim('"')
    }

    suspend fun fetchEnvironmentCards(
        session: MijiaSession,
        devices: List<MijiaDevice>,
    ): List<EnvironmentDeviceCardData> = withContext(Dispatchers.IO) {
        val targets = filterEnvironmentDevices(devices).take(12)
        targets.map { device ->
            val hay = "${device.specType} ${device.model}".lowercase()
            val category = when {
                hay.contains("purifier") -> "空气净化器"
                hay.contains("dehumidifier") || hay.contains("derh") -> "除湿机"
                hay.contains("humidifier") -> "加湿器"
                else -> "温湿度计"
            }
            if (!device.isOnline) {
                return@map EnvironmentDeviceCardData(device = device, categoryLabel = category)
            }
            val spec = runCatching { fetchMiotSpec(device.model, device.specType) }.getOrNull()
                ?: return@map EnvironmentDeviceCardData(device = device, categoryLabel = category)

            val propTargets = spec.services.flatMap { s ->
                s.properties.filter { it.isReadable }.map { s.iid to it.iid }
            }
            val values = readPropertiesBatchedSafe(session, device.did, propTargets)
            val map = values.associateBy { it.siid to it.piid }

            fun readProp(vararg slugs: String): MiotPropValue? {
                for (s in spec.services) {
                    for (p in s.properties) {
                        if (!p.isReadable) continue
                        val slug = AirConditionerMapper.extractTypeSlug(p.type).lowercase()
                        if (slugs.any { slug == it || slug.contains(it) }) {
                            val v = map[s.iid to p.iid]
                            if (v != null && v.code == 0 && v.value != null) return v
                        }
                    }
                }
                return null
            }

            val isOn = readProp("on")?.value?.let { (it as? JsonPrimitive)?.booleanOrNull }
            val temp = readProp("temperature")?.value?.let { (it as? JsonPrimitive)?.doubleOrNull }
            val hum = readProp("relative-humidity", "humidity")?.value?.let { (it as? JsonPrimitive)?.doubleOrNull }
            val pm25 = readProp("pm2.5-density", "pm2.5")?.value?.let { (it as? JsonPrimitive)?.intOrNull }
            val fanSpeed = readProp("motor-speed", "fan-speed")?.value?.let { (it as? JsonPrimitive)?.intOrNull }
            val filterLife = readProp("filter-life-level")?.value?.let { (it as? JsonPrimitive)?.intOrNull }
            val waterFull = readProp("water-level", "tank-full")?.value?.let { (it as? JsonPrimitive)?.booleanOrNull }
            val battery = readProp("battery-level")?.value?.let { (it as? JsonPrimitive)?.intOrNull }

            EnvironmentDeviceCardData(
                device = device,
                categoryLabel = category,
                isOn = isOn,
                temperature = temp,
                humidity = hum,
                pm25 = pm25,
                fanSpeedRpm = fanSpeed,
                filterLifePercent = filterLife,
                waterTankFull = waterFull,
                batteryPercent = battery,
            )
        }
    }

    suspend fun fetchPowerPlugCards(
        session: MijiaSession,
        devices: List<MijiaDevice>,
    ): List<PowerPlugCardData> = withContext(Dispatchers.IO) {
        val targets = filterPowerPlugDevices(devices).take(10)
        val endSec = System.currentTimeMillis() / 1000L
        val startSec = endSec - 7L * 86_400L

        targets.map { device ->
            val spec = runCatching { fetchMiotSpec(device.model, device.specType) }.getOrNull()
            var isOn: Boolean? = null
            var powerW: Double? = null
            var internalTemp: Double? = null
            var energyStatKey = "20.1"

            if (device.isOnline && spec != null) {
                val propTargets = spec.services.flatMap { s ->
                    s.properties.filter { it.isReadable }.map { s.iid to it.iid }
                }
                val values = readPropertiesBatchedSafe(session, device.did, propTargets)
                val map = values.associateBy { it.siid to it.piid }

                for (s in spec.services) {
                    for (p in s.properties) {
                        if (!p.isReadable) continue
                        val slug = AirConditionerMapper.extractTypeSlug(p.type).lowercase()
                        if (slug.contains("power-consumption") || slug.contains("electric-energy")) {
                            energyStatKey = "${s.iid}.${p.iid}"
                        }
                        val v = map[s.iid to p.iid] ?: continue
                        if (v.code != 0 || v.value == null) continue
                        val prim = v.value as? JsonPrimitive ?: continue
                        when {
                            isOn == null && slug == "on" -> isOn = prim.booleanOrNull
                            powerW == null && (slug == "electric-power" || slug == "power") ->
                                powerW = prim.doubleOrNull
                            internalTemp == null && slug.contains("temperature") ->
                                internalTemp = prim.doubleOrNull
                        }
                    }
                }
            }

            val dailyHistory = try {
                delay(150)
                val keysToTry = listOf(energyStatKey, "8.1", "20.1", "power_cost").distinct()
                var points = emptyList<HistoryPoint>()
                for (k in keysToTry) {
                    points = runCatching {
                        fetchStatistics(session, device.did, "stat_day_v3", k, startSec, endSec, 7)
                    }.getOrElse { emptyList() }
                    if (points.isNotEmpty()) break
                }
                points
            } catch (e: MijiaAuthExpiredException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }

            val numericDays = dailyHistory.mapNotNull { it.value }
            PowerPlugCardData(
                device = device,
                isOn = isOn,
                powerWatts = powerW,
                internalTemp = internalTemp,
                todayKwh = numericDays.lastOrNull(),
                sevenDayTotalKwh = if (numericDays.isNotEmpty()) numericDays.sum() else null,
                dailyHistory = dailyHistory,
            )
        }
    }

    suspend fun fetchDryerCards(
        session: MijiaSession,
        devices: List<MijiaDevice>,
    ): List<DryerCardData> = withContext(Dispatchers.IO) {
        val targets = filterDryerDevices(devices).take(6)
        targets.map { device ->
            if (!device.isOnline) {
                return@map DryerCardData(device = device, statusText = "离线")
            }
            val spec = runCatching { fetchMiotSpec(device.model, device.specType) }.getOrNull()
                ?: return@map DryerCardData(device = device)
            val propTargets = spec.services.flatMap { s ->
                s.properties.filter { it.isReadable }.map { s.iid to it.iid }
            }
            val values = readPropertiesBatchedSafe(session, device.did, propTargets)
            val snap = AirConditionerMapper.mapSnapshot(device, spec, values)
            val bySlug = snap.allReadableProperties
                .filter { it.isSupported }
                .associateBy { AirConditionerMapper.extractTypeSlug(it.propertyType).lowercase() }

            val statusItem = bySlug["status"]
            val leftItem = bySlug["left-time"]
            val dryingItem = bySlug["drying-level"]
            val tempItem = bySlug["temperature"]
            val extras = snap.allReadableProperties
                .filter { it.isSupported && it.siid > 1 }
                .take(8)
                .map { item ->
                    val label = item.propertyZh ?: item.propertyName
                    val valStr = item.valueZh?.let { "${item.displayValue} · $it" } ?: item.displayValue
                    label to valStr
                }

            DryerCardData(
                device = device,
                isOn = snap.isOn,
                statusText = statusItem?.let { it.valueZh ?: it.displayValue },
                modeText = snap.modeText,
                leftMinutes = leftItem?.rawValue?.toIntOrNull(),
                dryingLevelText = dryingItem?.let { it.valueZh ?: it.displayValue },
                temperature = tempItem?.rawValue?.toDoubleOrNull(),
                faultCode = snap.faultCode,
                extraItems = extras,
            )
        }
    }

    suspend fun fetchBatteryItems(
        session: MijiaSession,
        devices: List<MijiaDevice>,
    ): List<BatteryDeviceItem> = withContext(Dispatchers.IO) {
        val targets = filterBatteryDevices(devices).take(20)
        targets.map { device ->
            val hay = "${device.specType} ${device.model}".lowercase()
            val category = when {
                hay.contains("lock") -> "智能门锁"
                hay.contains("smoke") -> "烟感卫士"
                hay.contains("sensor_ht") || hay.contains("temperature-humidity") -> "温湿度计"
                hay.contains("scale") -> "体脂秤"
                hay.contains("toothbrush") -> "电动牙刷"
                else -> "电池设备"
            }
            if (!device.isOnline) {
                return@map BatteryDeviceItem(
                    device = device,
                    categoryLabel = category,
                    batteryPercent = null,
                    statusNote = "离线 / 低功耗休眠",
                )
            }
            val spec = runCatching { fetchMiotSpec(device.model, device.specType) }.getOrNull()
            val batteryTarget = spec?.services?.flatMap { s ->
                s.properties.filter { p ->
                    p.isReadable && AirConditionerMapper.extractTypeSlug(p.type).equals("battery-level", ignoreCase = true)
                }.map { p -> s.iid to p.iid }
            }?.firstOrNull()

            val percent = if (batteryTarget != null) {
                val values = readPropertiesBatchedSafe(session, device.did, listOf(batteryTarget))
                val v = values.firstOrNull { it.code == 0 }?.value as? JsonPrimitive
                v?.intOrNull
            } else {
                null
            }

            BatteryDeviceItem(
                device = device,
                categoryLabel = category,
                batteryPercent = percent,
                statusNote = if (percent == null) "蓝牙休眠未上报" else null,
            )
        }.sortedWith(compareBy<BatteryDeviceItem> { it.batteryPercent ?: Int.MAX_VALUE }.thenBy { it.device.name })
    }

    private suspend fun readPropertiesBatchedSafe(
        session: MijiaSession,
        did: String,
        targets: List<Pair<Int, Int>>,
        datasource: Int = 1,
    ): List<MiotPropValue> {
        return try {
            readPropertiesBatched(session, did, targets, datasource = datasource)
        } catch (e: MijiaAuthExpiredException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Selects core HVAC thermodynamic/electrical properties so high-frequency CSV recording
     * queries ~25-30 live properties (~2 batches) instead of ~88 properties (~6 batches).
     */
    fun selectCoreAcTelemetryTargets(spec: MiotSpecDocument): List<Pair<Int, Int>> {
        val includedServiceSlugs = listOf(
            "air-conditioner",
            "air-condition",
            "thermostat",
            "fan-control",
            "environment",
            "maintenance",
            "enhance",
            "machine-state",
            "flag-bit",
            "power-consumption",
            "electric",
            "electricity",
        )
        val excludedPropSlugs = listOf(
            "version",
            "serial",
            "longitude-latitude",
            "timer",
            "room-size",
            "clean",
            "examine",
            "favorite",
            "sleep-diy",
            "humidity-range",
            "auto-cooling",
            "automatic-heating",
            "auto-dry",
            "run-dark-sleep",
            "maxfan-select",
            "room-select",
            "electricity-info",
            "time-count",
            "lightactivated",
        )
        val allReadable = spec.services.flatMap { s ->
            s.properties.filter { it.isReadable }.map { s.iid to it.iid }
        }
        val filtered = spec.services.flatMap { service ->
            val sSlug = AirConditionerMapper.extractTypeSlug(service.type).lowercase()
            val sDesc = service.description.lowercase()
            val serviceExcluded = sSlug.contains("dev-mode") || sDesc.contains("dev mode")
            val serviceMatches = !serviceExcluded &&
                includedServiceSlugs.any { sSlug.contains(it) || sDesc.contains(it) }
            if (!serviceMatches) {
                emptyList()
            } else {
                service.properties.filter { prop ->
                    if (!prop.isReadable) return@filter false
                    val pSlug = AirConditionerMapper.extractTypeSlug(prop.type).lowercase()
                    val pDesc = prop.description.lowercase()
                    excludedPropSlugs.none { ex -> pSlug.contains(ex) || pDesc.contains(ex) }
                }.map { service.iid to it.iid }
            }
        }
        return if (filtered.size >= 5) filtered else allReadable
    }

    /**
     * Lightweight batch query (cloud cache `datasource=1`) for device pill status dots:
     * RUNNING (green), OFF (gray), FAULT (red), OFFLINE (amber).
     * Resolves exact `on` and `fault` `(siid, piid)` per model from MIoT-Spec (disk-cached)
     * so models like `lumi.acpartner.*` (where 2.3 is target-temp, not fault) are handled accurately.
     */
    suspend fun fetchDevicePillStatuses(
        session: MijiaSession,
        devices: List<MijiaDevice>,
    ): Map<String, DevicePillStatus> = withContext(Dispatchers.IO) {
        val result = linkedMapOf<String, DevicePillStatus>()
        val onlineDevices = mutableListOf<MijiaDevice>()
        for (d in devices) {
            if (!d.isOnline) {
                result[d.did] = DevicePillStatus.OFFLINE
            } else {
                onlineDevices.add(d)
            }
        }
        if (onlineDevices.isEmpty()) return@withContext result

        // Resolve exact (onTarget, faultTarget) per device from spec (cached on disk)
        val deviceSpecs = onlineDevices.associate { d ->
            val spec = runCatching { fetchMiotSpec(d.model, d.specType) }.getOrNull()
            var onPair: Pair<Int, Int>? = null
            var faultPair: Pair<Int, Int>? = null
            if (spec != null) {
                for (svc in spec.services) {
                    val sSlug = AirConditionerMapper.extractTypeSlug(svc.type).lowercase()
                    if (!sSlug.contains("air-conditioner") && !sSlug.contains("air-condition") && !sSlug.contains("maintenance")) {
                        continue
                    }
                    for (prop in svc.properties) {
                        if (!prop.isReadable) continue
                        val pSlug = AirConditionerMapper.extractTypeSlug(prop.type).lowercase()
                        if (onPair == null && pSlug == "on") {
                            onPair = svc.iid to prop.iid
                        }
                        if (faultPair == null && pSlug == "fault") {
                            faultPair = svc.iid to prop.iid
                        }
                    }
                }
            } else {
                onPair = 2 to 1
                if (!d.model.contains("acpartner", ignoreCase = true)) {
                    faultPair = 2 to 3
                }
            }
            d.did to (onPair to faultPair)
        }

        val queryTargets = buildList {
            for (d in onlineDevices) {
                val (onPair, faultPair) = deviceSpecs[d.did] ?: continue
                onPair?.let { add(Triple(d.did, it.first, it.second)) }
                faultPair?.let { add(Triple(d.did, it.first, it.second)) }
            }
        }
        val byDid = mutableMapOf<String, MutableMap<Pair<Int, Int>, MiotPropValue>>()
        for (chunk in queryTargets.chunked(15)) {
            val payload = buildJsonObject {
                put("datasource", 1)
                put(
                    "params",
                    buildJsonArray {
                        for ((did, siid, piid) in chunk) {
                            add(
                                buildJsonObject {
                                    put("did", did)
                                    put("siid", siid)
                                    put("piid", piid)
                                }
                            )
                        }
                    },
                )
            }.toString()
            val resp = runCatching { executeEncryptedPost(session, "/miotspec/prop/get", payload) }
                .getOrNull() ?: continue
            val arr = resp["result"] as? JsonArray ?: continue
            for (el in arr) {
                val obj = el.jsonObject
                val rDid = obj["did"]?.jsonPrimitive?.contentOrNull ?: continue
                val siid = obj["siid"]?.jsonPrimitive?.intOrNull ?: continue
                val piid = obj["piid"]?.jsonPrimitive?.intOrNull ?: continue
                val propVal = MiotPropValue(
                    did = rDid,
                    siid = siid,
                    piid = piid,
                    code = obj["code"]?.jsonPrimitive?.intOrNull ?: -1,
                    value = obj["value"],
                )
                byDid.getOrPut(rDid) { mutableMapOf() }[siid to piid] = propVal
            }
        }

        for (d in onlineDevices) {
            val map = byDid[d.did].orEmpty()
            val (onPair, faultPair) = deviceSpecs[d.did] ?: (null to null)

            val faultRaw = faultPair?.let { map[it] }?.takeIf { it.code == 0 }?.value as? JsonPrimitive
            val hasSpecFault = faultRaw != null && (
                (faultRaw.intOrNull != null && faultRaw.intOrNull != 0) ||
                    (faultRaw.intOrNull == null && faultRaw.content.isNotBlank() && faultRaw.content != "0" && !faultRaw.content.equals("false", ignoreCase = true))
                )

            val onPrim = onPair?.let { map[it] }?.takeIf { it.code == 0 }?.value as? JsonPrimitive
            val isOn = onPrim?.booleanOrNull ?: when (onPrim?.intOrNull) {
                1 -> true
                0 -> false
                else -> null
            }

            result[d.did] = when {
                hasSpecFault -> DevicePillStatus.FAULT
                isOn == true -> DevicePillStatus.RUNNING
                isOn == false -> DevicePillStatus.OFF
                else -> DevicePillStatus.UNKNOWN
            }
        }
        result
    }

    fun derivePillStatus(snapshot: AirConditionerSnapshot): DevicePillStatus {
        return when {
            !snapshot.device.isOnline -> DevicePillStatus.OFFLINE
            snapshot.healthStatus == AcHealthStatus.FAULT -> DevicePillStatus.FAULT
            snapshot.isOn == true -> DevicePillStatus.RUNNING
            snapshot.isOn == false -> DevicePillStatus.OFF
            else -> DevicePillStatus.UNKNOWN
        }
    }

    /**
     * Returns the MIoT-Spec document for [model], using disk cache when available.
     */
    suspend fun fetchMiotSpec(
        model: String,
        preferredSpecType: String = "",
    ): MiotSpecDocument = withContext(Dispatchers.IO) {
        val cacheFile = File(specCacheDir, "${sanitizeFileName(model)}.json")
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            runCatching {
                return@withContext json.decodeFromString(MiotSpecDocument.serializer(), cacheFile.readText())
            }
        }

        val urnType = preferredSpecType.takeIf { it.startsWith("urn:miot-spec-v2:") }
            ?: resolveModelSpecUrn(model)
            ?: throw MijiaApiException("未在 MIoT-Spec 库中找到型号 $model 的规格定义")

        val encodedType = URLEncoder.encode(urnType, "UTF-8")
        val specUrl = "https://miot-spec.org/miot-spec-v2/instance?type=$encodedType"
        val specText = httpGetText(specUrl)
        val doc = json.decodeFromString(MiotSpecDocument.serializer(), specText)
        cacheFile.writeText(specText)
        doc
    }

    private fun resolveModelSpecUrn(model: String): String? {
        val indexFile = File(specCacheDir, "instances_index.json")
        val maxAgeMs = TimeUnit.HOURS.toMillis(24)
        val indexText = if (
            indexFile.exists() &&
            indexFile.length() > 0L &&
            (System.currentTimeMillis() - indexFile.lastModified()) < maxAgeMs
        ) {
            indexFile.readText()
        } else {
            val fresh = httpGetText("https://miot-spec.org/miot-spec-v2/instances?status=all")
            indexFile.writeText(fresh)
            fresh
        }

        val instances = json.decodeFromString(MiotSpecInstancesResponse.serializer(), indexText).instances
        val matches = instances.filter { it.model.equals(model, ignoreCase = true) }
        if (matches.isEmpty()) return null

        val released = matches.filter { it.status.equals("released", ignoreCase = true) }
        val pool = released.ifEmpty { matches }
        return pool.maxWithOrNull(compareBy<MiotSpecInstanceInfo> { it.version }.thenBy { it.ts })?.type
    }

    /**
     * Batch-reads `(siid, piid)` pairs for a device via `/miotspec/prop/get`.
     * Defaults to `datasource = 2` (live RPC to MCU/device) with automatic per-chunk
     * fallback to `datasource = 1` if a device rejects `datasource = 2`.
     */
    suspend fun readPropertiesBatched(
        session: MijiaSession,
        did: String,
        targets: List<Pair<Int, Int>>,
        batchSize: Int = 10,
        datasource: Int = 2,
    ): List<MiotPropValue> = withContext(Dispatchers.IO) {
        if (targets.isEmpty()) return@withContext emptyList()
        val allResults = mutableListOf<MiotPropValue>()
        val safeBatchSize = batchSize.coerceIn(1, 25)

        for (chunk in targets.chunked(safeBatchSize)) {
            allResults.addAll(fetchChunkWithFallback(session, did, chunk, datasource))
        }
        allResults
    }

    private suspend fun fetchChunkWithFallback(
        session: MijiaSession,
        did: String,
        chunk: List<Pair<Int, Int>>,
        datasource: Int,
    ): List<MiotPropValue> {
        val primary = try {
            fetchPropChunk(session, did, chunk, datasource)
        } catch (e: MijiaAuthExpiredException) {
            throw e
        } catch (e: Exception) {
            if (datasource == 2 && chunk.size > 5) {
                val mid = chunk.size / 2
                return fetchChunkWithFallback(session, did, chunk.subList(0, mid), 2) +
                    fetchChunkWithFallback(session, did, chunk.subList(mid, chunk.size), 2)
            }
            if (datasource == 2) {
                fetchPropChunk(session, did, chunk, datasource = 1)
            } else {
                throw e
            }
        }
        return if (
            datasource == 2 &&
            primary.isNotEmpty() &&
            primary.all { it.code != 0 }
        ) {
            runCatching { fetchPropChunk(session, did, chunk, datasource = 1) }
                .getOrDefault(primary)
        } else {
            primary
        }
    }

    private suspend fun fetchPropChunk(
        session: MijiaSession,
        did: String,
        chunk: List<Pair<Int, Int>>,
        datasource: Int,
    ): List<MiotPropValue> {
        val payload = buildJsonObject {
            put("datasource", datasource)
            put(
                "params",
                buildJsonArray {
                    for ((siid, piid) in chunk) {
                        add(
                            buildJsonObject {
                                put("did", did)
                                put("siid", siid)
                                put("piid", piid)
                            }
                        )
                    }
                },
            )
        }.toString()

        val resp = executeEncryptedPost(session, "/miotspec/prop/get", payload)
        val resultArray = resp["result"] as? JsonArray ?: return emptyList()
        return resultArray.map { element ->
            val obj = element.jsonObject
            MiotPropValue(
                did = obj["did"]?.jsonPrimitive?.contentOrNull ?: did,
                siid = obj["siid"]?.jsonPrimitive?.intOrNull ?: 0,
                piid = obj["piid"]?.jsonPrimitive?.intOrNull ?: 0,
                code = obj["code"]?.jsonPrimitive?.intOrNull ?: -1,
                value = obj["value"],
                updateTimeSec = obj["updateTime"]?.jsonPrimitive?.longOrNull,
                exeTimeMs = obj["exe_time"]?.jsonPrimitive?.intOrNull,
            )
        }
    }

    suspend fun executeEncryptedPost(
        session: MijiaSession,
        uri: String,
        jsonData: String,
    ): JsonObject = withContext(Dispatchers.IO) {
        val normalizedPath = if (uri.startsWith("/")) uri else "/$uri"
        val host = if (session.region.equals("cn", ignoreCase = true) || session.region.isBlank()) {
            "api.io.mi.com"
        } else {
            "${session.region}.api.io.mi.com"
        }
        val url = "https://$host/app$normalizedPath"

        val (signedNonce, formParams) = MijiaCrypto.buildEncryptedPostParams(
            uri = normalizedPath,
            ssecurity = session.ssecurity,
            jsonData = jsonData,
        )

        val formBuilder = FormBody.Builder()
        for ((k, v) in formParams) {
            formBuilder.add(k, v)
        }

        val ua = "Android-7.1.1-1.0.0-ONEPLUS A3010-136-${session.deviceId}-" +
            "391657834966-CN-1.0-0"
        val cookieHeader = buildString {
            append("userId=").append(session.userId).append("; ")
            append("serviceToken=").append(session.serviceToken).append("; ")
            append("YetAnotherServiceToken=").append(session.serviceToken).append("; ")
            append("locale=zh_CN; timezone=GMT+08:00; is_daylight=0; dst_offset=0; channel=MI_APP_STORE")
        }

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("x-xiaomi-protocal-flag-cli", "PROTOCAL-HTTP2")
            .header("MIOT-ENCRYPT-ALGORITHM", "ENCRYPT-RC4")
            .header("Accept-Encoding", "identity")
            .header("Cookie", cookieHeader)
            .post(formBuilder.build())
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 401) {
                throw MijiaAuthExpiredException()
            }
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw MijiaApiException("米家接口请求失败 (HTTP ${response.code})", response.code)
            }
            if (rawBody.isBlank()) {
                throw MijiaApiException("米家接口返回空响应")
            }

            val decryptedText = if (rawBody.trimStart().startsWith("{")) {
                rawBody
            } else {
                MijiaCrypto.decryptResponse(signedNonce, rawBody)
            }
            val obj = json.decodeFromString(JsonObject.serializer(), decryptedText)
            val code = (obj["code"] as? JsonPrimitive)?.intOrNull ?: 0
            if (code == 401 || code == 2 || code == 3) {
                // Note: code=2/3 in some Mijia endpoints indicates invalid/expired auth token.
                val message = obj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (code == 401 || message.contains("auth", ignoreCase = true) || message.contains("token", ignoreCase = true)) {
                    throw MijiaAuthExpiredException("米家凭证已失效 ($message)")
                }
            }
            if (code != 0) {
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "code=$code"
                throw MijiaApiException("米家接口返回异常: $msg", code)
            }
            obj
        }
    }

    private fun httpGetText(url: String): String {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw MijiaApiException("拉取规格失败 (HTTP ${response.code})", response.code)
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun sanitizeFileName(model: String): String {
        return model.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }
}
