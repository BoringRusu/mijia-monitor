package com.mijia.acmonitor.desktop.platform

import com.mijia.acmonitor.data.mijia.MijiaAuthRepository
import com.mijia.acmonitor.data.mijia.MijiaSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

enum class EfficiencyModePolicy(val label: String) {
    OFF("关闭"),
    BACKGROUND_ONLY("仅后台"),
    ALWAYS("始终开启"),
}

@Serializable
data class DesktopPreferences(
    val selectedHomeId: String = "",
    val mockMode: Boolean = false,
    val autoRefreshEnabled: Boolean = false,
    val autoRefreshIntervalSec: Int = 15,
    val showAllDevices: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val localHistoryEnabled: Boolean = false,
    val localHistoryIntervalSec: Int = 30,
    val minimizeToTrayOnClose: Boolean = false,
    val efficiencyModePolicy: EfficiencyModePolicy = EfficiencyModePolicy.BACKGROUND_ONLY,
)

/**
 * Windows-native credential & preference store.
 *
 * Persists `MijiaSession` encrypted with Windows DPAPI (CurrentUser scope) in
 * `%LOCALAPPDATA%\MijiaACMonitorDesktop\session.dpapi`, with a transparent AES-256-GCM fallback.
 */
class WindowsSessionStore(
    val dataDir: File = defaultDataDir(),
    private val json: Json = MijiaAuthRepository.DefaultMijiaJson,
) {
    private val sessionFile = File(dataDir, "session.dpapi")
    private val prefsFile = File(dataDir, "prefs.json")
    val specCacheDir = File(dataDir, "spec_cache")

    init {
        dataDir.mkdirs()
        specCacheDir.mkdirs()
    }

    suspend fun loadSession(): MijiaSession? = withContext(Dispatchers.IO) {
        if (!sessionFile.exists() || sessionFile.length() == 0L) return@withContext null
        runCatching {
            val content = sessionFile.readText(Charsets.UTF_8).trim()
            val plaintext = when {
                content.startsWith("DPAPI:") -> dpapiUnprotect(content.removePrefix("DPAPI:"))
                content.startsWith("AES:") -> aesDecrypt(content.removePrefix("AES:"))
                else -> return@runCatching null
            }
            json.decodeFromString(MijiaSession.serializer(), plaintext)
        }.getOrNull()
    }

    suspend fun saveSession(session: MijiaSession) = withContext(Dispatchers.IO) {
        val rawJson = json.encodeToString(MijiaSession.serializer(), session)
        val payload = runCatching {
            "DPAPI:" + dpapiProtect(rawJson)
        }.getOrElse {
            "AES:" + aesEncrypt(rawJson)
        }
        sessionFile.writeText(payload, Charsets.UTF_8)
    }

    suspend fun clearSession() = withContext(Dispatchers.IO) {
        if (sessionFile.exists()) {
            sessionFile.delete()
        }
    }

    suspend fun loadPreferences(): DesktopPreferences = withContext(Dispatchers.IO) {
        if (!prefsFile.exists() || prefsFile.length() == 0L) return@withContext DesktopPreferences()
        runCatching {
            val loaded = json.decodeFromString(DesktopPreferences.serializer(), prefsFile.readText(Charsets.UTF_8))
            loaded.copy(
                autoRefreshIntervalSec = loaded.autoRefreshIntervalSec.coerceAtLeast(15),
                localHistoryIntervalSec = loaded.localHistoryIntervalSec.coerceAtLeast(15),
            )
        }.getOrDefault(DesktopPreferences())
    }

    suspend fun savePreferences(prefs: DesktopPreferences) = withContext(Dispatchers.IO) {
        val normalized = prefs.copy(
            autoRefreshIntervalSec = prefs.autoRefreshIntervalSec.coerceAtLeast(15),
            localHistoryIntervalSec = prefs.localHistoryIntervalSec.coerceAtLeast(15),
        )
        prefsFile.writeText(json.encodeToString(DesktopPreferences.serializer(), normalized), Charsets.UTF_8)
    }

    private fun dpapiProtect(plaintext: String): String {
        val b64In = Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))
        val script = """
            Add-Type -AssemblyName System.Security
            ${'$'}raw = [Convert]::FromBase64String([Console]::In.ReadToEnd().Trim())
            ${'$'}enc = [System.Security.Cryptography.ProtectedData]::Protect(${'$'}raw, ${'$'}null, [System.Security.Cryptography.DataProtectionScope]::CurrentUser)
            [Console]::Out.Write([Convert]::ToBase64String(${'$'}enc))
        """.trimIndent()
        return runPowerShellStdin(script, b64In)
    }

    private fun dpapiUnprotect(ciphertextBase64: String): String {
        val script = """
            Add-Type -AssemblyName System.Security
            ${'$'}enc = [Convert]::FromBase64String([Console]::In.ReadToEnd().Trim())
            ${'$'}raw = [System.Security.Cryptography.ProtectedData]::Unprotect(${'$'}enc, ${'$'}null, [System.Security.Cryptography.DataProtectionScope]::CurrentUser)
            [Console]::Out.Write([Convert]::ToBase64String(${'$'}raw))
        """.trimIndent()
        val outB64 = runPowerShellStdin(script, ciphertextBase64.trim())
        return Base64.getDecoder().decode(outB64.trim()).toString(Charsets.UTF_8)
    }

    private fun runPowerShellStdin(script: String, stdinText: String): String {
        val encodedCmd = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        val process = ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-EncodedCommand",
            encodedCmd,
        ).start()
        process.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(stdinText)
        }
        val stdout = process.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val stderr = process.errorStream.bufferedReader(Charsets.UTF_8).readText()
        val exitCode = process.waitFor()
        check(exitCode == 0 && stdout.isNotBlank()) { "DPAPI failed (exit=$exitCode): $stderr" }
        return stdout.trim()
    }

    private fun fallbackKey(): SecretKeySpec {
        val seed = (System.getProperty("user.name").orEmpty() + "|" + dataDir.absolutePath + "|mijia-desktop-v1")
        val hash = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(hash, "AES")
    }

    private fun aesEncrypt(plaintext: String): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, fallbackKey(), GCMParameterSpec(128, iv))
        val enc = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + enc.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(enc, 0, combined, iv.size, enc.size)
        return Base64.getEncoder().encodeToString(combined)
    }

    private fun aesDecrypt(encoded: String): String {
        val combined = Base64.getDecoder().decode(encoded.trim())
        require(combined.size > 12) { "Invalid encrypted payload" }
        val iv = combined.copyOfRange(0, 12)
        val enc = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, fallbackKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(enc).toString(Charsets.UTF_8)
    }

    companion object {
        fun defaultDataDir(): File {
            val localAppData = System.getenv("LOCALAPPDATA")
                ?: System.getProperty("user.home")
                ?: "."
            return File(localAppData, "MijiaACMonitorDesktop")
        }

        fun detectWindowsDarkTheme(): Boolean {
            return runCatching {
                val proc = ProcessBuilder(
                    "reg.exe",
                    "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                    "/v",
                    "AppsUseLightTheme",
                ).start()
                val out = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                out.contains("0x0")
            }.getOrDefault(false)
        }
    }
}
