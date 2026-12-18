package com.mijia.acmonitor.data.mijia

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AirConditionerMapperTest {

    @Test
    fun `mapSnapshot ignores bool electricity-info and maps real power-consumption energyKwh`() {
        val device = MijiaDevice(
            did = "100000001",
            name = "卧室空调",
            model = "xiaomi.aircondition.m27",
            isOnline = true,
        )
        val spec = MiotSpecDocument(
            type = "urn:miot-spec-v2:device:air-conditioner:0000A004:xiaomi-m27:4",
            description = "Air Conditioner",
            services = listOf(
                MiotServiceSpec(
                    iid = 1,
                    type = "urn:miot-spec-v2:service:device-information:00007801:xiaomi-m27:1",
                    description = "Device Information",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 1,
                            type = "urn:miot-spec-v2:property:manufacturer:00000001:xiaomi-m27:1",
                            description = "Device Manufacturer",
                            format = "string",
                            access = listOf("read"),
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 2,
                    type = "urn:miot-spec-v2:service:air-conditioner:0000780F:xiaomi-m27:1",
                    description = "Air Conditioner",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 1,
                            type = "urn:miot-spec-v2:property:on:00000006:xiaomi-m27:1",
                            description = "Switch Status",
                            format = "bool",
                            access = listOf("read", "write", "notify"),
                        ),
                        MiotPropertySpec(
                            iid = 7,
                            type = "urn:miot-spec-v2:property:eco:00000024:xiaomi-m27:1",
                            description = "ECO",
                            format = "bool",
                            access = listOf("read", "write", "notify"),
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 4,
                    type = "urn:miot-spec-v2:service:environment:0000780A:xiaomi-m27:1",
                    description = "Environment",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 7,
                            type = "urn:miot-spec-v2:property:temperature:00000020:xiaomi-m27:1",
                            description = "Temperature",
                            format = "float",
                            access = listOf("read", "notify"),
                            unit = "celsius",
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 8,
                    type = "urn:xiaomi-spec:service:electricity:00007802:xiaomi-m27:1",
                    description = "electricity",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 7,
                            type = "urn:xiaomi-spec:property:electricity-info:00000002:xiaomi-m27:1",
                            description = "",
                            format = "bool",
                            access = listOf("read", "notify", "write"),
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 9,
                    type = "urn:xiaomi-spec:service:maintenance:00007801:xiaomi-m27:1",
                    description = "maintenance",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 5,
                            type = "urn:xiaomi-spec:property:running-duration:00000005:xiaomi-m27:1",
                            description = "running-duration",
                            format = "float",
                            access = listOf("read", "notify"),
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 12,
                    type = "urn:xiaomi-spec:service:machine-state:00007805:xiaomi-m27:1",
                    description = "machine-state",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 1,
                            type = "urn:xiaomi-spec:property:indoor-pipe-temp:00000001:xiaomi-m27:1",
                            description = "indoor-pipe-temp",
                            format = "float",
                            access = listOf("read", "notify"),
                        ),
                        MiotPropertySpec(
                            iid = 11,
                            type = "urn:xiaomi-spec:property:compressor-frequency:0000000a:xiaomi-m27:1",
                            description = "compressor-frequency",
                            format = "float",
                            access = listOf("read", "notify"),
                        ),
                        MiotPropertySpec(
                            iid = 15,
                            type = "urn:xiaomi-spec:property:expansion-valve:0000000e:xiaomi-m27:1",
                            description = "expansion-valve",
                            format = "uint16",
                            access = listOf("read", "notify"),
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 20,
                    type = "urn:xiaomi-spec:service:power-consumption:00007804:xiaomi-m27:1",
                    description = "power-consumption",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 1,
                            type = "urn:xiaomi-spec:property:power-consumption:00000001:xiaomi-m27:1",
                            description = "",
                            format = "uint16",
                            access = listOf("read", "notify"),
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 25,
                    type = "urn:miot-spec-v2:service:air-conditioner-dev-mode:00007909:xiaomi-m27:3",
                    description = "Air Conditioner Dev Mode",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 1,
                            type = "urn:miot-spec-v2:property:cooling-effect:000003CE:xiaomi-m27:3",
                            description = "Cooling Effect",
                            format = "uint8",
                            access = listOf("read", "write", "notify"),
                        ),
                    ),
                ),
                MiotServiceSpec(
                    iid = 39,
                    type = "urn:xiaomi-spec:service:system-parm:00007809:xiaomi-m27:4",
                    description = "system-parm",
                    properties = listOf(
                        MiotPropertySpec(
                            iid = 1,
                            type = "urn:xiaomi-spec:property:inner-unit-parm:00000001:xiaomi-m27:4",
                            description = "",
                            format = "string",
                            access = listOf("read", "notify", "write"),
                        ),
                    ),
                ),
            ),
        )

        val values = listOf(
            MiotPropValue(did = device.did, siid = 2, piid = 1, code = 0, value = JsonPrimitive(true), updateTimeSec = 1797513344L, exeTimeMs = 110),
            MiotPropValue(did = device.did, siid = 2, piid = 7, code = 0, value = JsonPrimitive(true), updateTimeSec = 1797513344L, exeTimeMs = 110),
            MiotPropValue(did = device.did, siid = 4, piid = 7, code = 0, value = JsonPrimitive(19.0), updateTimeSec = 1797513344L, exeTimeMs = 110),
            MiotPropValue(did = device.did, siid = 8, piid = 7, code = 0, value = JsonPrimitive(true), updateTimeSec = 1797513344L, exeTimeMs = 110),
            MiotPropValue(did = device.did, siid = 9, piid = 5, code = 0, value = JsonPrimitive(6919.8), updateTimeSec = 1797513344L, exeTimeMs = 110),
            MiotPropValue(did = device.did, siid = 12, piid = 1, code = 0, value = JsonPrimitive(31.7), updateTimeSec = 1797513344L, exeTimeMs = 110),
            MiotPropValue(did = device.did, siid = 12, piid = 11, code = 0, value = JsonPrimitive(28.0), updateTimeSec = 1797513345L, exeTimeMs = 120),
            MiotPropValue(did = device.did, siid = 12, piid = 15, code = 0, value = JsonPrimitive(70), updateTimeSec = 1797513345L, exeTimeMs = 120),
            MiotPropValue(did = device.did, siid = 20, piid = 1, code = 0, value = JsonPrimitive(1629), updateTimeSec = 1797513344L, exeTimeMs = 110),
        )

        val snap = AirConditionerMapper.mapSnapshot(device, spec, values)
        assertEquals(1629.0, snap.energyKwh ?: -1.0, 0.001)
        assertEquals(6919.8, snap.runningDurationHours ?: -1.0, 0.001)
        assertEquals(28.0, snap.compressorFrequency ?: -1.0, 0.001)
        assertTrue(snap.isLiveDirectRead)
        assertEquals(1797513345L, snap.hardwareUpdateTimeSec)

        val repo = MijiaDeviceRepository(specCacheDir = File(System.getProperty("java.io.tmpdir")))
        val coreTargets = repo.selectCoreAcTelemetryTargets(spec).toSet()
        assertTrue(coreTargets.contains(2 to 1))
        assertTrue(coreTargets.contains(2 to 7))
        assertTrue(coreTargets.contains(4 to 7))
        assertTrue(coreTargets.contains(9 to 5))
        assertTrue(coreTargets.contains(12 to 1))
        assertTrue(coreTargets.contains(12 to 11))
        assertTrue(coreTargets.contains(12 to 15))
        assertTrue(coreTargets.contains(20 to 1))
        assertFalse(coreTargets.contains(1 to 1))
        assertFalse(coreTargets.contains(8 to 7))
        assertFalse(coreTargets.contains(25 to 1))
        assertFalse(coreTargets.contains(39 to 1))

        // Pill status derivation rules (only real AcHealthStatus.FAULT triggers FAULT; protection flags stay informative)
        assertEquals(
            DevicePillStatus.RUNNING,
            repo.derivePillStatus(snap.copy(isOn = true, protectionFlagCode = -11, healthStatus = AcHealthStatus.NORMAL)),
        )
        assertEquals(
            DevicePillStatus.OFF,
            repo.derivePillStatus(snap.copy(isOn = false, protectionFlagCode = 11, healthStatus = AcHealthStatus.NORMAL)),
        )
        assertEquals(
            DevicePillStatus.FAULT,
            repo.derivePillStatus(snap.copy(isOn = true, healthStatus = AcHealthStatus.FAULT)),
        )
        assertEquals(
            DevicePillStatus.OFFLINE,
            repo.derivePillStatus(snap.copy(device = device.copy(isOnline = false), isOn = true)),
        )
    }
}
