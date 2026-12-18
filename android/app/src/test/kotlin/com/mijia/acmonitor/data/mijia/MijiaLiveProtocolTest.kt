package com.mijia.acmonitor.data.mijia

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.imageio.ImageIO

/**
 * Manual live protocol verification harness.
 *
 * Skipped automatically in normal unit test runs. Run explicitly with:
 * `.\gradlew.bat testDebugUnitTest --tests "*.MijiaLiveProtocolTest" -Dmijia.live=true`
 */
class MijiaLiveProtocolTest {

    @Test
    fun liveQrLoginAndInspectAirConditioner() = runBlocking {
        assumeTrue(
            "Skipping live Mijia protocol test unless -Dmijia.live=true is passed",
            System.getProperty("mijia.live") == "true",
        )

        val authRepo = MijiaAuthRepository()
        val challenge = authRepo.createQrLoginChallenge()
        val tmpDir = File(System.getProperty("java.io.tmpdir") ?: ".")
        val qrFile = File(tmpDir, "mijia_login_qr.png")
        writeQrPng(challenge.loginUrl, qrFile)

        println("=== MIJIA QR LOGIN CHALLENGE ===")
        println("QR PNG saved to: ${qrFile.absolutePath}")
        println("loginUrl: ${challenge.loginUrl}")
        println("qrImageUrl: ${challenge.qrImageUrl}")
        println("Waiting for Mi Home app scan confirmation (timeout ~${challenge.timeoutSec}s)...")

        val pollResult = authRepo.awaitQrLogin(challenge)
        val session = when (pollResult) {
            is QrLoginPollResult.Success -> pollResult.session
            QrLoginPollResult.Expired -> error("QR code expired before scan confirmation")
            is QrLoginPollResult.Error -> error("QR login failed: ${pollResult.message}")
        }

        println("Login succeeded! userId=${session.userId}, deviceId=${session.deviceId}")

        val specCacheDir = File(tmpDir, "mijia_miot_spec_cache")
        val deviceRepo = MijiaDeviceRepository(specCacheDir = specCacheDir)

        val allDevices = deviceRepo.fetchDevices(session)
        println("Total devices found: ${allDevices.size}")
        allDevices.forEach { d ->
            println(" - [${if (d.isOnline) "ONLINE" else "OFFLINE"}] ${d.name} | model=${d.model} | did=${d.did} | spec=${d.specType}")
        }

        val acDevices = deviceRepo.filterAirConditioners(allDevices)
        val targetDevice = acDevices.firstOrNull() ?: allDevices.firstOrNull()
            ?: error("No devices found on this Xiaomi account")

        println("Inspecting device: ${targetDevice.name} (${targetDevice.model}, did=${targetDevice.did})")
        val spec = deviceRepo.fetchMiotSpec(targetDevice.model, targetDevice.specType)
        val readableTargets = spec.services.flatMap { service ->
            service.properties.filter { it.isReadable }.map { prop -> service.iid to prop.iid }
        }
        println("Found ${readableTargets.size} readable MIoT properties in spec '${spec.description}'")

        val values = deviceRepo.readPropertiesBatched(session, targetDevice.did, readableTargets)
        val snapshot = AirConditionerMapper.mapSnapshot(targetDevice, spec, values)

        println("=== AC SNAPSHOT ===")
        println("on=${snapshot.isOn}, mode=${snapshot.modeText}, target=${snapshot.targetTemperature}, indoor=${snapshot.indoorTemperature}, delta=${snapshot.temperatureDelta}")
        println("fan=${snapshot.fanLevelText}, vSwing=${snapshot.verticalSwing}, hSwing=${snapshot.horizontalSwing}, heater=${snapshot.heaterOn}, eco=${snapshot.ecoOn}")
        println("powerW=${snapshot.powerWatts}, energyKwh=${snapshot.energyKwh}, fault=${snapshot.faultCode} (${snapshot.faultDescription}), health=${snapshot.healthStatus}")
        println("=== ALL READABLE PROPERTIES (${snapshot.allReadableProperties.size}) ===")
        snapshot.allReadableProperties.forEach { prop ->
            println(" [${prop.idLabel}] ${prop.serviceName} / ${prop.propertyName}: ${prop.displayValue} (raw=${prop.rawValue}, code=${prop.code})")
        }
    }

    @Test
    fun liveProbeHistoryData() = runBlocking {
        assumeTrue(
            "Skipping live Mijia history probe unless -Dmijia.live=true is passed",
            System.getProperty("mijia.live") == "true",
        )

        val authRepo = MijiaAuthRepository()
        val challenge = authRepo.createQrLoginChallenge()
        val tmpDir = File(System.getProperty("java.io.tmpdir") ?: ".")
        val qrFile = File(tmpDir, "mijia_login_qr.png")
        writeQrPng(challenge.loginUrl, qrFile)

        println("=== MIJIA HISTORY PROBE QR LOGIN ===")
        println("QR PNG saved to: ${qrFile.absolutePath}")
        println("Waiting for Mi Home app scan confirmation (timeout ~${challenge.timeoutSec}s)...")

        val pollResult = authRepo.awaitQrLogin(challenge)
        val session = when (pollResult) {
            is QrLoginPollResult.Success -> pollResult.session
            QrLoginPollResult.Expired -> error("QR code expired before scan confirmation")
            is QrLoginPollResult.Error -> error("QR login failed: ${pollResult.message}")
        }
        println("Login succeeded! userId=${session.userId}")

        val deviceRepo = MijiaDeviceRepository(specCacheDir = File(tmpDir, "mijia_miot_spec_cache"))
        val (_, enrichedDevices) = deviceRepo.fetchDevicesWithHomes(session)
        val onlineAcs = deviceRepo.filterAirConditioners(enrichedDevices).filter { it.isOnline }

        val m27 = onlineAcs.firstOrNull { it.model.contains("m27", ignoreCase = true) }
        val m9 = onlineAcs.firstOrNull { it.model.contains("m9", ignoreCase = true) }
        val targets = listOfNotNull(m27, m9).ifEmpty { onlineAcs.take(2) }
        check(targets.isNotEmpty()) { "No online AC devices found to probe" }

        // Check if m27 has any power/electricity properties under another name in its Spec
        if (m27 != null) {
            println("=== M27 POWER/ENERGY SPEC PROPERTIES (${m27.name}, ${m27.model}) ===")
            val m27Spec = deviceRepo.fetchMiotSpec(m27.model, m27.specType)
            val keywords = listOf("power", "elec", "energy", "cost", "watt", "kwh")
            val matches = m27Spec.services.flatMap { s ->
                s.properties.filter { p ->
                    val hay = "${s.type} ${s.description} ${p.type} ${p.description}".lowercase()
                    keywords.any { hay.contains(it) }
                }.map { p -> "${s.iid}.${p.iid} [${s.description}] ${p.description} (type=${p.type}, unit=${p.unit}, access=${p.access})" }
            }
            if (matches.isEmpty()) {
                println(" (No matching power/energy properties in m27 MIoT-Spec)")
            } else {
                matches.forEach { println(" - $it") }
            }
        }

        val nowSec = System.currentTimeMillis() / 1000L
        val startSec = nowSec - 7L * 86400L
        val timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())

        fun summarizeResult(res: JsonElement?): Pair<Int, String> {
            val arr: JsonArray = when (res) {
                is JsonArray -> res
                else -> res?.jsonObject?.get("list") as? JsonArray
                    ?: res?.jsonObject?.get("data") as? JsonArray
                    ?: return 0 to (res?.toString()?.take(180) ?: "null")
            }
            val samples = arr.take(2).joinToString(" | ") { item ->
                val obj = item.jsonObject
                val ts = obj["time"]?.jsonPrimitive?.longOrNull
                    ?: obj["ts"]?.jsonPrimitive?.longOrNull
                val timeStr = if (ts != null) {
                    val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
                    timeFmt.format(Instant.ofEpochSecond(sec))
                } else {
                    "?"
                }
                val v = obj["value"]?.toString() ?: obj["data"]?.toString() ?: obj.toString()
                "$timeStr -> $v"
            }
            return arr.size to samples
        }

        for (dev in targets) {
            println("=== PROBING HISTORY FOR ${dev.homeName}/${dev.roomName} ${dev.name} (${dev.model}, did=${dev.did}) ===")

            // 1. /v2/user/statistics
            val statsProbes = listOf(
                "stat_day_v3" to listOf("powerCost", "power_cost", "20.1", "8.1", "4.7", "4.9"),
                "stat_hour_v3" to listOf("powerCost", "power_cost", "20.1", "4.7"),
            )
            for ((dataType, keys) in statsProbes) {
                for (key in keys) {
                    delay(300)
                    val payload = buildJsonObject {
                        put("did", dev.did)
                        put("key", key)
                        put("data_type", dataType)
                        put("time_start", startSec)
                        put("time_end", nowSec)
                        put("limit", 10)
                    }.toString()
                    val outcome = runCatching {
                        deviceRepo.executeEncryptedPost(session, "/v2/user/statistics", payload)
                    }
                    outcome.fold(
                        onSuccess = { resp ->
                            val (count, sample) = summarizeResult(resp["result"])
                            println(" [/v2/user/statistics][$dataType][$key] count=$count | sample=[$sample]")
                        },
                        onFailure = { err ->
                            println(" [/v2/user/statistics][$dataType][$key] ERROR: ${err.message}")
                        },
                    )
                }
            }

            // 2. /user/get_user_device_data
            val deviceDataProbes = listOf(
                "prop" to listOf("2.1", "2.4", "4.7", "4.9", "20.1", "12.1", "12.7", "12.11", "12.13", "12.14", "13.1"),
                "stat_day" to listOf("power_cost", "powerCost", "20.1"),
                "stat_hour" to listOf("power_cost", "powerCost", "20.1"),
            )
            for ((type, keys) in deviceDataProbes) {
                for (key in keys) {
                    delay(300)
                    val payload = buildJsonObject {
                        put("uid", session.userId)
                        put("did", dev.did)
                        put("type", type)
                        put("key", key)
                        put("time_start", startSec)
                        put("time_end", nowSec)
                        put("limit", 10)
                    }.toString()
                    val outcome = runCatching {
                        deviceRepo.executeEncryptedPost(session, "/user/get_user_device_data", payload)
                    }
                    outcome.fold(
                        onSuccess = { resp ->
                            val (count, sample) = summarizeResult(resp["result"])
                            println(" [/user/get_user_device_data][$type][$key] count=$count | sample=[$sample]")
                        },
                        onFailure = { err ->
                            println(" [/user/get_user_device_data][$type][$key] ERROR: ${err.message}")
                        },
                    )
                }
            }
        }
    }

    private fun writeQrPng(content: String, outFile: File, size: Int = 512) {
        val hints = mapOf(EncodeHintType.MARGIN to 2)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until size) {
            for (y in 0 until size) {
                val rgb = if (matrix[x, y]) 0x000000 else 0xFFFFFF
                image.setRGB(x, y, rgb)
            }
        }
        ImageIO.write(image, "PNG", outFile)
    }
}
