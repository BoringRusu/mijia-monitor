package com.mijia.acmonitor.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mijia.acmonitor.data.mijia.MijiaAuthRepository
import com.mijia.acmonitor.data.mijia.MijiaSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.mijiaDataStore by preferencesDataStore(name = "mijia_ac_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class AppPreferences(
    val selectedHomeId: String = "",
    val mockMode: Boolean = false,
    val autoRefreshEnabled: Boolean = false,
    val autoRefreshIntervalSec: Int = 15,
    val showAllDevices: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

/**
 * Hardware-backed Android Keystore (AES-256-GCM) + Jetpack DataStore persistence for Mijia
 * credentials and UI preferences. Zero deprecated `security-crypto` dependencies.
 */
class SecureSessionStore(
    private val context: Context,
    private val json: Json = MijiaAuthRepository.DefaultMijiaJson,
) {
    private object Keys {
        val ENCRYPTED_SESSION = stringPreferencesKey("encrypted_session_v1")
        val SELECTED_HOME_ID = stringPreferencesKey("selected_home_id")
        val MOCK_MODE = booleanPreferencesKey("mock_mode")
        val AUTO_REFRESH_ENABLED = booleanPreferencesKey("auto_refresh_enabled")
        val AUTO_REFRESH_INTERVAL = intPreferencesKey("auto_refresh_interval_sec")
        val SHOW_ALL_DEVICES = booleanPreferencesKey("show_all_devices")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val preferencesFlow: Flow<AppPreferences> = context.mijiaDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(rawTheme) }.getOrDefault(ThemeMode.SYSTEM)
        AppPreferences(
            selectedHomeId = prefs[Keys.SELECTED_HOME_ID].orEmpty(),
            mockMode = prefs[Keys.MOCK_MODE] ?: false,
            autoRefreshEnabled = prefs[Keys.AUTO_REFRESH_ENABLED] ?: false,
            autoRefreshIntervalSec = (prefs[Keys.AUTO_REFRESH_INTERVAL] ?: 15).coerceAtLeast(15),
            showAllDevices = prefs[Keys.SHOW_ALL_DEVICES] ?: false,
            themeMode = theme,
        )
    }

    suspend fun loadSession(): MijiaSession? {
        val encoded = context.mijiaDataStore.data.first()[Keys.ENCRYPTED_SESSION] ?: return null
        return runCatching {
            val plaintext = decrypt(encoded)
            json.decodeFromString(MijiaSession.serializer(), plaintext)
        }.getOrNull()
    }

    suspend fun saveSession(session: MijiaSession) {
        val rawJson = json.encodeToString(MijiaSession.serializer(), session)
        val encrypted = encrypt(rawJson)
        context.mijiaDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_SESSION] = encrypted
        }
    }

    suspend fun clearSession() {
        context.mijiaDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_SESSION)
        }
    }

    suspend fun setSelectedHomeId(homeId: String) {
        context.mijiaDataStore.edit { it[Keys.SELECTED_HOME_ID] = homeId }
    }

    suspend fun setMockMode(enabled: Boolean) {
        context.mijiaDataStore.edit { it[Keys.MOCK_MODE] = enabled }
    }

    suspend fun setAutoRefresh(enabled: Boolean, intervalSec: Int) {
        context.mijiaDataStore.edit {
            it[Keys.AUTO_REFRESH_ENABLED] = enabled
            it[Keys.AUTO_REFRESH_INTERVAL] = intervalSec.coerceAtLeast(15)
        }
    }

    suspend fun setShowAllDevices(showAll: Boolean) {
        context.mijiaDataStore.edit { it[Keys.SHOW_ALL_DEVICES] = showAll }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.mijiaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv // 12 bytes
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.getEncoder().encodeToString(combined)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.getDecoder().decode(encoded)
        require(combined.size > GCM_IV_LENGTH) { "Invalid encrypted payload" }
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "mijia_ac_session_aes_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }
}
