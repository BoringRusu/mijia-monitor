package com.mijia.acmonitor.desktop.platform

import com.mijia.acmonitor.data.mijia.MijiaSession
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class WindowsSessionStoreTest {

    @Test
    fun saveLoadAndClearSession_roundTripsEncryptedPayload() = runBlocking {
        val tempDir: File = Files.createTempDirectory("mijia_win_store_test").toFile()
        try {
            val store = WindowsSessionStore(dataDir = tempDir)
            assertNull(store.loadSession())

            val session = MijiaSession(
                userId = "135278520",
                cUserId = "c_user_1",
                ssecurity = "dGVzdC1zc2VjdXJpdHk=",
                serviceToken = "tok_test_abc123",
                passToken = "pass_abc",
                deviceId = "WIN1234567890ABC",
                region = "cn",
            )
            store.saveSession(session)

            val rawFile = File(tempDir, "session.dpapi")
            assertTrue(rawFile.exists())
            val encryptedText = rawFile.readText(Charsets.UTF_8)
            assertTrue(encryptedText.startsWith("DPAPI:") || encryptedText.startsWith("AES:"))
            assertTrue(!encryptedText.contains("tok_test_abc123"))

            val loaded = store.loadSession()
            assertNotNull(loaded)
            assertEquals(session.userId, loaded!!.userId)
            assertEquals(session.ssecurity, loaded.ssecurity)
            assertEquals(session.serviceToken, loaded.serviceToken)
            assertEquals(session.deviceId, loaded.deviceId)

            val prefs = DesktopPreferences(
                selectedHomeId = "home_1",
                mockMode = true,
                autoRefreshEnabled = true,
                autoRefreshIntervalSec = 10, // should clamp to >= 15
                showAllDevices = true,
                themeMode = ThemeMode.DARK,
                minimizeToTrayOnClose = true,
                efficiencyModePolicy = EfficiencyModePolicy.ALWAYS,
            )
            store.savePreferences(prefs)
            val loadedPrefs = store.loadPreferences()
            assertEquals("home_1", loadedPrefs.selectedHomeId)
            assertEquals(15, loadedPrefs.autoRefreshIntervalSec)
            assertEquals(ThemeMode.DARK, loadedPrefs.themeMode)
            assertTrue(loadedPrefs.minimizeToTrayOnClose)
            assertEquals(EfficiencyModePolicy.ALWAYS, loadedPrefs.efficiencyModePolicy)

            // Verify backward compatibility with legacy prefs.json missing minimizeToTrayOnClose and efficiencyModePolicy
            val legacyJson = """{"selectedHomeId":"legacy_home","mockMode":false,"autoRefreshEnabled":false,"autoRefreshIntervalSec":20,"showAllDevices":false,"themeMode":"LIGHT"}"""
            File(tempDir, "prefs.json").writeText(legacyJson, Charsets.UTF_8)
            val legacyLoaded = store.loadPreferences()
            assertEquals("legacy_home", legacyLoaded.selectedHomeId)
            assertEquals(false, legacyLoaded.minimizeToTrayOnClose)
            assertEquals(EfficiencyModePolicy.BACKGROUND_ONLY, legacyLoaded.efficiencyModePolicy)

            store.clearSession()
            assertNull(store.loadSession())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
