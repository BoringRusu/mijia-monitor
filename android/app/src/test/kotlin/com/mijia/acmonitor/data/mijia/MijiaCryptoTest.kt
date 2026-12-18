package com.mijia.acmonitor.data.mijia

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPOutputStream

class MijiaCryptoTest {

    @Test
    fun generateNonce_contains8RandomBytesAnd4ByteMinuteTimestamp() {
        val fixedTimeMs = 1_700_000_040_000L
        val expectedMinutes = (fixedTimeMs / 60_000L).toInt()
        val nonce = MijiaCrypto.generateNonce(fixedTimeMs)
        val decoded = Base64.getDecoder().decode(nonce)
        assertEquals(12, decoded.size)
        val minutePart = ByteBuffer.wrap(decoded, 8, 4).int
        assertEquals(expectedMinutes, minutePart)
    }

    @Test
    fun signedNonce_matchesSha256OfSsecurityPlusNonce() {
        val ssecurityBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16)
        val nonceBytes = byteArrayOf(21, 22, 23, 24, 25, 26, 27, 28, 0, 1, 2, 3)
        val ssecurity = Base64.getEncoder().encodeToString(ssecurityBytes)
        val nonce = Base64.getEncoder().encodeToString(nonceBytes)

        val expected = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(ssecurityBytes + nonceBytes)
        )
        assertEquals(expected, MijiaCrypto.signedNonce(ssecurity, nonce))
    }

    @Test
    fun rc4Drop1024_roundTripsAndDiffersFromPlainRc4() {
        val key = "test-signed-nonce-key".toByteArray(Charsets.UTF_8)
        val plaintext = """{"did":"123456","siid":2,"piid":1}""".toByteArray(Charsets.UTF_8)

        val cipher = MijiaCrypto.MiRc4(key).crypt(plaintext)
        val decrypted = MijiaCrypto.MiRc4(key).crypt(cipher)
        assertArrayEquals(plaintext, decrypted)

        val plainRc4Cipher = plainRc4WithoutDrop(key, plaintext)
        assertNotEquals(
            Base64.getEncoder().encodeToString(plainRc4Cipher),
            Base64.getEncoder().encodeToString(cipher),
        )
    }

    @Test
    fun buildEncryptedPostParams_producesValidRc4HashAndSignature() {
        val ssecurity = Base64.getEncoder().encodeToString(ByteArray(16) { (it + 1).toByte() })
        val nonce = MijiaCrypto.generateNonce(1_700_000_000_000L)
        val uri = "/app/miotspec/prop/get"
        val jsonData = """{"params":[{"did":"1001","siid":2,"piid":1}]}"""

        val (signed, form) = MijiaCrypto.buildEncryptedPostParams(
            uri = uri,
            ssecurity = ssecurity,
            jsonData = jsonData,
            nonce = nonce,
        )

        assertEquals(setOf("data", "rc4_hash__", "signature", "ssecurity", "_nonce"), form.keys)
        assertEquals(ssecurity, form["ssecurity"])
        assertEquals(nonce, form["_nonce"])

        // Decrypt data and rc4_hash__ using independent RC4-drop1024 instances
        val decryptedData = MijiaCrypto.decryptResponse(signed, form.getValue("data"))
        assertEquals(jsonData, decryptedData)

        val decryptedRc4Hash = MijiaCrypto.decryptResponse(signed, form.getValue("rc4_hash__"))
        val expectedRc4Hash = MijiaCrypto.generateEncSignature(
            uri = "/miotspec/prop/get",
            method = "POST",
            signedNonce = signed,
            params = linkedMapOf("data" to jsonData),
        )
        assertEquals(expectedRc4Hash, decryptedRc4Hash)

        val expectedSignature = MijiaCrypto.generateEncSignature(
            uri = "/miotspec/prop/get",
            method = "POST",
            signedNonce = signed,
            params = linkedMapOf(
                "data" to form.getValue("data"),
                "rc4_hash__" to form.getValue("rc4_hash__"),
            ),
        )
        assertEquals(expectedSignature, form["signature"])
    }

    @Test
    fun decryptResponse_handlesPlainAndGzipPayloads() {
        val ssecurity = Base64.getEncoder().encodeToString("0123456789abcdef".toByteArray())
        val nonce = MijiaCrypto.generateNonce(1_700_000_000_000L)
        val signed = MijiaCrypto.signedNonce(ssecurity, nonce)
        val payload = """{"code":0,"message":"ok","result":{"list":[{"did":"ac1"}]}}"""

        // Plain RC4 response
        val plainEnc = MijiaCrypto.encryptRc4(signed, payload)
        assertEquals(payload, MijiaCrypto.decryptResponse(signed, plainEnc))

        // GZIP + RC4 response
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val gzippedCipher = MijiaCrypto.MiRc4(Base64.getDecoder().decode(signed)).crypt(baos.toByteArray())
        val gzipEncBase64 = Base64.getEncoder().encodeToString(gzippedCipher)
        assertEquals(payload, MijiaCrypto.decryptResponse(signed, gzipEncBase64))
    }

    @Test
    fun airConditionerMapper_parsesTelemetryAndHandlesMissingPowerFieldsGracefully() {
        val sampleSpecJson = """
            {
              "type": "urn:miot-spec-v2:device:air-conditioner:0000A004:xiaomi-m1:1",
              "description": "Air Conditioner",
              "services": [
                {
                  "iid": 2,
                  "type": "urn:miot-spec-v2:service:air-conditioner:0000780F:xiaomi-m1:1",
                  "description": "Air Conditioner",
                  "properties": [
                    {
                      "iid": 1,
                      "type": "urn:miot-spec-v2:property:on:00000001:xiaomi-m1:1",
                      "description": "Switch Status",
                      "format": "bool",
                      "access": ["read", "write", "notify"]
                    },
                    {
                      "iid": 2,
                      "type": "urn:miot-spec-v2:property:mode:00000008:xiaomi-m1:1",
                      "description": "Mode",
                      "format": "uint8",
                      "access": ["read", "write", "notify"],
                      "value-list": [
                        {"value": 2, "description": "Cool"},
                        {"value": 5, "description": "Heat"}
                      ]
                    },
                    {
                      "iid": 4,
                      "type": "urn:miot-spec-v2:property:target-temperature:00000021:xiaomi-m1:1",
                      "description": "Target Temperature",
                      "format": "float",
                      "access": ["read", "write", "notify"],
                      "unit": "celsius"
                    },
                    {
                      "iid": 9,
                      "type": "urn:miot-spec-v2:property:fault:00000009:xiaomi-m1:1",
                      "description": "Device Fault",
                      "format": "uint8",
                      "access": ["read", "notify"]
                    }
                  ]
                },
                {
                  "iid": 4,
                  "type": "urn:miot-spec-v2:service:environment:0000780A:xiaomi-m1:1",
                  "description": "Environment",
                  "properties": [
                    {
                      "iid": 7,
                      "type": "urn:miot-spec-v2:property:temperature:00000020:xiaomi-m1:1",
                      "description": "Temperature",
                      "format": "float",
                      "access": ["read", "notify"],
                      "unit": "celsius"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val spec = MijiaAuthRepository.DefaultMijiaJson.decodeFromString(MiotSpecDocument.serializer(), sampleSpecJson)
        val device = MijiaDevice(
            did = "100200300",
            name = "客厅空调",
            model = "xiaomi.aircondition.m1",
            isOnline = true,
        )
        val values = listOf(
            MiotPropValue(did = device.did, siid = 2, piid = 1, code = 0, value = JsonPrimitive(true)),
            MiotPropValue(did = device.did, siid = 2, piid = 2, code = 0, value = JsonPrimitive(2)),
            MiotPropValue(did = device.did, siid = 2, piid = 4, code = 0, value = JsonPrimitive(25.5)),
            MiotPropValue(did = device.did, siid = 2, piid = 9, code = 0, value = JsonPrimitive(0)),
            MiotPropValue(did = device.did, siid = 4, piid = 7, code = 0, value = JsonPrimitive(27.2)),
        )

        val snapshot = AirConditionerMapper.mapSnapshot(device, spec, values, updatedAtMs = 12345L)
        assertEquals(true, snapshot.isOn)
        assertEquals("Cool (2)", snapshot.modeText)
        assertEquals(25.5, snapshot.targetTemperature!!, 0.001)
        assertEquals(27.2, snapshot.indoorTemperature!!, 0.001)
        assertEquals(1.7, snapshot.temperatureDelta!!, 0.001)
        assertEquals(0, snapshot.faultCode)
        assertEquals(AcHealthStatus.NORMAL, snapshot.healthStatus)
        assertNull(snapshot.powerWatts)
        assertNull(snapshot.energyKwh)
        assertEquals(5, snapshot.allReadableProperties.size)
        assertTrue(snapshot.allReadableProperties.any { it.idLabel == "4.7" && it.displayValue == "27.2 °C" })
    }

    @Test
    fun airConditionerMapper_parsesExtendedMachineStateAndHomeRoomEnrichment() {
        val sampleSpecJson = """
            {
              "type": "urn:miot-spec-v2:device:air-conditioner:0000A004:xiaomi-m9:7",
              "description": "Air Conditioner",
              "services": [
                {
                  "iid": 4,
                  "type": "urn:miot-spec-v2:service:environment:0000780A:xiaomi-m9:1",
                  "description": "Environment",
                  "properties": [
                    {
                      "iid": 9,
                      "type": "urn:miot-spec-v2:property:relative-humidity:0000000C:xiaomi-m9:1",
                      "description": "Relative Humidity",
                      "format": "uint8",
                      "access": ["read"],
                      "unit": "percentage"
                    }
                  ]
                },
                {
                  "iid": 12,
                  "type": "urn:miot-spec-v2:service:machine-state:0000780B:xiaomi-m9:1",
                  "description": "machine-state",
                  "properties": [
                    {"iid": 1, "type": "urn:miot-spec-v2:property:indoor-pipe-temp:00000001:xiaomi-m9:1", "description": "indoor-pipe-temp", "format": "float", "access": ["read"]},
                    {"iid": 4, "type": "urn:miot-spec-v2:property:real-heater-switch:00000004:xiaomi-m9:1", "description": "real-heater-switch", "format": "bool", "access": ["read"]},
                    {"iid": 7, "type": "urn:miot-spec-v2:property:outdoor-temp:00000007:xiaomi-m9:1", "description": "outdoor-temp", "format": "float", "access": ["read"]},
                    {"iid": 11, "type": "urn:miot-spec-v2:property:compressor-frequency:0000000B:xiaomi-m9:1", "description": "compressor-frequency", "format": "uint16", "access": ["read"]},
                    {"iid": 13, "type": "urn:miot-spec-v2:property:outdoor-mach-current:0000000D:xiaomi-m9:1", "description": "outdoor-mach-current", "format": "float", "access": ["read"]},
                    {"iid": 14, "type": "urn:miot-spec-v2:property:outdoor-mach-voltage:0000000E:xiaomi-m9:1", "description": "outdoor-mach-voltage", "format": "uint16", "access": ["read"]}
                  ]
                }
              ]
            }
        """.trimIndent()

        val spec = MijiaAuthRepository.DefaultMijiaJson.decodeFromString(MiotSpecDocument.serializer(), sampleSpecJson)
        val rawDevice = MijiaDevice(did = "d1", name = "客厅空调", model = "xiaomi.aircondition.m9", isOnline = true)
        val homes = listOf(
            MijiaHome(
                id = "h1",
                name = "我的家",
                dids = listOf("d1"),
                rooms = listOf(MijiaRoom(id = "r1", name = "客厅", dids = listOf("d1"))),
            )
        )
        val repo = MijiaDeviceRepository(specCacheDir = java.io.File(System.getProperty("java.io.tmpdir") ?: "."))
        val enriched = repo.enrichDevicesWithHomes(listOf(rawDevice), homes).single()
        assertEquals("h1", enriched.homeId)
        assertEquals("我的家", enriched.homeName)
        assertEquals("客厅", enriched.roomName)

        val values = listOf(
            MiotPropValue(did = "d1", siid = 4, piid = 9, code = 0, value = JsonPrimitive(46)),
            MiotPropValue(did = "d1", siid = 12, piid = 1, code = 0, value = JsonPrimitive(14.3)),
            MiotPropValue(did = "d1", siid = 12, piid = 4, code = 0, value = JsonPrimitive(false)),
            MiotPropValue(did = "d1", siid = 12, piid = 7, code = 0, value = JsonPrimitive(2.1)),
            MiotPropValue(did = "d1", siid = 12, piid = 11, code = 0, value = JsonPrimitive(48)),
            MiotPropValue(did = "d1", siid = 12, piid = 13, code = 0, value = JsonPrimitive(3.2)),
            MiotPropValue(did = "d1", siid = 12, piid = 14, code = 0, value = JsonPrimitive(233)),
        )
        val snapshot = AirConditionerMapper.mapSnapshot(enriched, spec, values)
        assertEquals(46.0, snapshot.relativeHumidity!!, 0.001)
        assertEquals(14.3, snapshot.indoorPipeTemp!!, 0.001)
        assertEquals(false, snapshot.realHeaterOn)
        assertEquals(2.1, snapshot.outdoorTemp!!, 0.001)
        assertEquals(48.0, snapshot.compressorFrequency!!, 0.001)
        assertEquals(3.2, snapshot.outdoorCurrent!!, 0.001)
        assertEquals(233.0, snapshot.outdoorVoltage!!, 0.001)
        assertEquals(3.2 * 233.0, snapshot.estimatedOutdoorPowerVa!!, 0.01)
    }

    @Test
    fun miotZhGlossary_translatesServicesPropertiesAndValues() {
        assertEquals("底层硬件状态", MiotZhGlossary.translateService("machine-state"))
        assertEquals("空调主控", MiotZhGlossary.translateService("Air Conditioner"))
        assertEquals("压缩机运行频率", MiotZhGlossary.translateProperty("compressor-frequency"))
        assertEquals("露点温度", MiotZhGlossary.translateProperty("dew-point-temper"))
        assertEquals("制热", MiotZhGlossary.translateValueHint("Heat (5)"))
        assertEquals("5 档", MiotZhGlossary.translateValueHint("Level5 (5)"))
        assertEquals("无告警/正常", MiotZhGlossary.translateValueHint("P2.1 CLEAR (-7)"))
        assertNull(MiotZhGlossary.translateProperty("已是中文属性"))
    }

    @Test
    fun airConditionerMapper_parsesFanSpeedFourWayValveProtectionFlagAndDewPoint() {
        val sampleSpecJson = """
            {
              "type": "urn:miot-spec-v2:device:air-conditioner:0000A004:xiaomi-m9:7",
              "description": "Air Conditioner",
              "services": [
                {
                  "iid": 4,
                  "type": "urn:miot-spec-v2:service:environment:0000780A:xiaomi-m9:1",
                  "description": "Environment",
                  "properties": [
                    {"iid": 7, "type": "urn:miot-spec-v2:property:temperature:00000020:xiaomi-m9:1", "description": "Temperature", "format": "float", "access": ["read"], "unit": "celsius"}
                  ]
                },
                {
                  "iid": 10,
                  "type": "urn:xiaomi-spec:service:enhance:00007801:xiaomi-m9:1",
                  "description": "enhance",
                  "properties": [
                    {"iid": 1, "type": "urn:xiaomi-spec:property:fan-percent:00000001:xiaomi-m9:1", "description": "fan-percent", "format": "uint8", "access": ["read"]}
                  ]
                },
                {
                  "iid": 12,
                  "type": "urn:xiaomi-spec:service:machine-state:00007802:xiaomi-m9:1",
                  "description": "machine-state",
                  "properties": [
                    {"iid": 1, "type": "urn:xiaomi-spec:property:indoor-pipe-temp:00000001:xiaomi-m9:1", "description": "indoor-pipe-temp", "format": "float", "access": ["read"], "unit": "celsius"},
                    {"iid": 3, "type": "urn:xiaomi-spec:property:indoor-fan-speed:00000003:xiaomi-m9:1", "description": "indoor-fan-speed", "format": "uint16", "access": ["read"]},
                    {"iid": 5, "type": "urn:xiaomi-spec:property:realindoor-fan-lever:00000005:xiaomi-m9:1", "description": "realindoor-fan-lever", "format": "uint8", "access": ["read"], "value-list": [{"value": 4, "description": "Lever4"}]},
                    {"iid": 10, "type": "urn:xiaomi-spec:property:outdoor-fan-lever:0000000a:xiaomi-m9:1", "description": "outdoor-fan-lever", "format": "uint8", "access": ["read"], "value-list": [{"value": 3, "description": "Lever3"}]},
                    {"iid": 12, "type": "urn:xiaomi-spec:property:fourway-valve-switch:0000000c:xiaomi-m9:1", "description": "fourway-valve-switch", "format": "bool", "access": ["read"]},
                    {"iid": 21, "type": "urn:xiaomi-spec:property:dew-point-temper:00000015:xiaomi-m9:1", "description": "dew-point-temper", "format": "float", "access": ["read"]}
                  ]
                },
                {
                  "iid": 13,
                  "type": "urn:xiaomi-spec:service:flag-bit:00007803:xiaomi-m9:1",
                  "description": "flag-bit",
                  "properties": [
                    {"iid": 1, "type": "urn:xiaomi-spec:property:fault-value:00000001:xiaomi-m9:1", "description": "fault-value", "format": "int16", "access": ["read"], "value-list": [{"value": -7, "description": "P2.1 CLEAR"}]}
                  ]
                }
              ]
            }
        """.trimIndent()

        val spec = MijiaAuthRepository.DefaultMijiaJson.decodeFromString(MiotSpecDocument.serializer(), sampleSpecJson)
        val device = MijiaDevice(did = "d1", name = "客厅空调", model = "xiaomi.aircondition.m9", isOnline = true)
        val values = listOf(
            MiotPropValue("d1", 4, 7, 0, JsonPrimitive(20.3)),
            MiotPropValue("d1", 10, 1, 0, JsonPrimitive(58)),
            MiotPropValue("d1", 12, 1, 0, JsonPrimitive(36.3)),
            MiotPropValue("d1", 12, 3, 0, JsonPrimitive(840)),
            MiotPropValue("d1", 12, 5, 0, JsonPrimitive(4)),
            MiotPropValue("d1", 12, 10, 0, JsonPrimitive(3)),
            MiotPropValue("d1", 12, 12, 0, JsonPrimitive(true)),
            MiotPropValue("d1", 12, 21, 0, JsonPrimitive(12.1)),
            MiotPropValue("d1", 13, 1, 0, JsonPrimitive(-7)),
        )
        val snap = AirConditionerMapper.mapSnapshot(device, spec, values)
        assertEquals(16.0, snap.indoorCoilDeltaTemp!!, 0.01)
        assertEquals(58, snap.fanPercent)
        assertEquals(840, snap.indoorFanSpeedRpm)
        assertEquals("Lever4 (4)", snap.realIndoorFanLevel)
        assertEquals("Lever3 (3)", snap.outdoorFanLevel)
        assertEquals(true, snap.fourWayValveOn)
        assertEquals(12.1, snap.dewPointTemp!!, 0.01)
        assertEquals("P2.1 CLEAR (-7)", snap.protectionFlagText)
        assertEquals(-7, snap.protectionFlagCode)
        assertTrue(snap.allReadableProperties.any { it.idLabel == "12.21" && it.propertyZh == "露点温度" })
    }

    @Test
    fun parseHistoryPoints_unwrapsXiaomiJsonValuesAndSortsChronologically() {
        val repo = MijiaDeviceRepository(specCacheDir = java.io.File(System.getProperty("java.io.tmpdir") ?: "."))
        val arr = JsonArray(
            listOf(
                buildJsonObject {
                    put("time", 1765814400L)
                    put("value", "[7.15]")
                },
                buildJsonObject {
                    put("time", 1765728000L)
                    put("value", "[5.9]")
                },
                buildJsonObject {
                    put("time", 1765818000L)
                    put("value", "[true]")
                },
            )
        )
        val parsed = repo.parseHistoryPoints(arr)
        assertEquals(3, parsed.size)
        assertEquals(1765728000L, parsed[0].timestampSec)
        assertEquals(5.9, parsed[0].value!!, 0.001)
        assertEquals(7.15, parsed[1].value!!, 0.001)
        assertEquals(1.0, parsed[2].value!!, 0.001)
        assertEquals("true", parsed[2].rawText)
    }

    @Test
    fun hvacDiagnostics_computesMagnusDewPointRegimeAndThermalMetrics() {
        val dew = HvacDiagnosticsCalculator.calculateDewPointMagnus(20.3, 43.0)!!
        assertEquals(7.25, dew, 0.25)

        val runningSnapshot = AirConditionerSnapshot(
            device = MijiaDevice("d2", "卧室空调", "xiaomi.aircondition.m27", isOnline = true),
            specDescription = "Air Conditioner",
            isOn = true,
            targetTemperature = 20.0,
            indoorTemperature = 20.3,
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
            allReadableProperties = emptyList(),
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
            fourWayValveOn = true,
        )
        val diag = HvacDiagnosticsCalculator.analyze(runningSnapshot)
        assertEquals("中频稳态运行", diag.regime.title)
        assertTrue(diag.dewPointIsCalculated)
        assertEquals(7.25, diag.effectiveDewPointTemp!!, 0.25)
        assertEquals(2.7, diag.outdoorFrostDelta!!, 0.01)
        assertEquals(23.0, diag.exhaustSuperheatDelta!!, 0.01)
        assertEquals(21.4, diag.ipmTempRise!!, 0.01)
        assertEquals(75.0 / 480.0 * 100.0, diag.eevPercent!!, 0.1)
        assertEquals(212.0 * 2.8 * 0.96, diag.estimatedActiveWatts!!, 0.5)

        val standbySnapshot = runningSnapshot.copy(
            isOn = false,
            compressorFrequency = 0.0,
            expansionValve = 474,
            energyKwh = 3663.84,
            runningDurationHours = 4860.4,
            dewPointTemp = 12.1,
        )
        val standbyDiag = HvacDiagnosticsCalculator.analyze(standbySnapshot)
        assertEquals("待机泄压平衡", standbyDiag.regime.title)
        assertEquals(12.1, standbyDiag.effectiveDewPointTemp!!, 0.01)
        assertEquals(3663.84 / 4860.4, standbyDiag.historicalAvgKw!!, 0.01)
    }

    private fun plainRc4WithoutDrop(key: ByteArray, data: ByteArray): ByteArray {
        val s = IntArray(256) { it }
        var j = 0
        for (i in 0 until 256) {
            j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
        }
        var i = 0
        j = 0
        val out = ByteArray(data.size)
        for (idx in data.indices) {
            i = (i + 1) and 0xFF
            j = (j + s[i]) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
            val k = s[(s[i] + s[j]) and 0xFF]
            out[idx] = ((data[idx].toInt() and 0xFF) xor k).toByte()
        }
        return out
    }
}
