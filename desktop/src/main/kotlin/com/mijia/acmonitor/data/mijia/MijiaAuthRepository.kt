package com.mijia.acmonitor.data.mijia

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Handles Xiaomi Account QR code login and `serviceToken` exchange for `sid=xiaomiio`.
 */
class MijiaAuthRepository(
    baseClient: OkHttpClient = OkHttpClient(),
    private val json: Json = DefaultMijiaJson,
) {
    private class MemoryCookieJar : CookieJar {
        private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val hostCookies = store.getOrPut(url.host) { mutableListOf() }
            synchronized(hostCookies) {
                for (cookie in cookies) {
                    hostCookies.removeAll { it.name == cookie.name && it.domain == cookie.domain }
                    hostCookies.add(cookie)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val result = mutableListOf<Cookie>()
            for ((_, list) in store) {
                synchronized(list) {
                    list.removeAll { it.expiresAt < now }
                    for (cookie in list) {
                        if (cookie.matches(url)) {
                            result.add(cookie)
                        }
                    }
                }
            }
            return result
        }

        fun findCookie(name: String): String? {
            for ((_, list) in store) {
                synchronized(list) {
                    val found = list.lastOrNull { it.name == name && it.value.isNotBlank() }
                    if (found != null) return found.value
                }
            }
            return null
        }

        fun clear() = store.clear()
    }

    private val shortClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val longPollClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .build()

    /**
     * Step 1 of QR login: obtains `loginUrl` (QR content) and `lp` (long-polling URL).
     */
    suspend fun createQrLoginChallenge(): QrLoginChallenge = withContext(Dispatchers.IO) {
        val url = "https://account.xiaomi.com/longPolling/loginUrl".toHttpUrl().newBuilder()
            .addQueryParameter("_group", "DEFAULT")
            .addQueryParameter("_qrsize", "240")
            .addQueryParameter("qs", "?sid=xiaomiio&_json=true")
            .addQueryParameter("bizDeviceType", "")
            .addQueryParameter("callback", "https://sts.api.io.mi.com/sts")
            .addQueryParameter("_hasLogo", "false")
            .addQueryParameter("theme", "")
            .addQueryParameter("sid", "xiaomiio")
            .addQueryParameter("needTheme", "false")
            .addQueryParameter("showActiveX", "false")
            .addQueryParameter("serviceParam", """{"checkSafePhone":false,"checkSafeAddress":false,"lsrp_score":0.0}""")
            .addQueryParameter("_locale", "zh_CN")
            .addQueryParameter("_dc", System.currentTimeMillis().toString())
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LOGIN_USER_AGENT)
            .get()
            .build()

        shortClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw MijiaApiException("获取登录二维码失败 (HTTP ${response.code})", response.code)
            }
            val root = parseXiaomiJson(rawBody)
            val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
            if (code != 0) {
                val desc = root["desc"]?.jsonPrimitive?.contentOrNull ?: "code=$code"
                throw MijiaApiException("获取登录二维码失败: $desc", code)
            }
            val loginUrl = root["loginUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val qrImageUrl = root["qr"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val lp = root["lp"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val timeoutSec = root["timeout"]?.jsonPrimitive?.intOrNull ?: 300
            if (loginUrl.isBlank() || lp.isBlank()) {
                throw MijiaApiException("小米登录接口返回缺少 loginUrl 或 lp")
            }
            QrLoginChallenge(
                loginUrl = loginUrl,
                qrImageUrl = qrImageUrl,
                longPollUrl = lp,
                timeoutSec = timeoutSec,
            )
        }
    }

    /**
     * Step 2 of QR login: long-polls `challenge.lp` until user confirms in Mi Home app, then exchanges
     * `location` for `serviceToken`.
     */
    suspend fun awaitQrLogin(challenge: QrLoginChallenge): QrLoginPollResult = withContext(Dispatchers.IO) {
        val pollRequest = Request.Builder()
            .url(challenge.longPollUrl)
            .header("User-Agent", LOGIN_USER_AGENT)
            .get()
            .build()

        val pollJson: JsonObject = try {
            longPollClient.newCall(pollRequest).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext QrLoginPollResult.Error("长轮询失败 (HTTP ${response.code})")
                }
                parseXiaomiJson(raw)
            }
        } catch (_: SocketTimeoutException) {
            return@withContext QrLoginPollResult.Expired
        } catch (e: IOException) {
            return@withContext QrLoginPollResult.Error("网络错误: ${e.message ?: "连接中断"}")
        }

        val code = pollJson["code"]?.jsonPrimitive?.intOrNull ?: -1
        if (code != 0) {
            // 70016 / timeout codes typically indicate QR expiration.
            return@withContext if (code == 70016 || code == 70002) {
                QrLoginPollResult.Expired
            } else {
                val desc = pollJson["desc"]?.jsonPrimitive?.contentOrNull ?: "code=$code"
                QrLoginPollResult.Error("扫码登录未完成 ($desc)")
            }
        }

        val userId = pollJson["userId"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val cUserId = pollJson["cUserId"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val ssecurity = pollJson["ssecurity"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val passToken = pollJson["passToken"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val location = pollJson["location"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val nonce = pollJson["nonce"]?.jsonPrimitive?.contentOrNull.orEmpty()

        if (userId.isBlank() || ssecurity.isBlank() || location.isBlank()) {
            return@withContext QrLoginPollResult.Error("扫码返回缺少必要凭证字段")
        }

        val serviceTokenResult = exchangeLocationForServiceToken(
            location = location,
            nonce = nonce,
            ssecurity = ssecurity,
        )

        val serviceToken = serviceTokenResult.first
        if (serviceToken.isNullOrBlank()) {
            return@withContext QrLoginPollResult.Error("未能从小米认证服务获取 serviceToken")
        }

        QrLoginPollResult.Success(
            MijiaSession(
                userId = serviceTokenResult.second ?: userId,
                cUserId = serviceTokenResult.third ?: cUserId,
                ssecurity = ssecurity,
                serviceToken = serviceToken,
                passToken = passToken,
                deviceId = MijiaCrypto.generateDeviceId(),
                region = "cn",
            )
        )
    }

    private fun exchangeLocationForServiceToken(
        location: String,
        nonce: String,
        ssecurity: String,
    ): Triple<String?, String?, String?> {
        val exchangeUrl = if (!location.contains("clientSign=") && nonce.isNotBlank()) {
            val clientSign = MijiaCrypto.generateClientSign(nonce, ssecurity)
            val encodedSign = URLEncoder.encode(clientSign, "UTF-8")
            val sep = if (location.contains("?")) "&" else "?"
            "$location${sep}clientSign=$encodedSign"
        } else {
            location
        }

        val cookieJar = MemoryCookieJar()
        val capturedSetCookies = mutableMapOf<String, String>()
        val client = shortClient.newBuilder()
            .cookieJar(cookieJar)
            .followRedirects(true)
            .addNetworkInterceptor { chain ->
                val resp = chain.proceed(chain.request())
                for (header in resp.headers("Set-Cookie")) {
                    val firstPair = header.substringBefore(";").trim()
                    val eqIdx = firstPair.indexOf('=')
                    if (eqIdx > 0) {
                        val name = firstPair.substring(0, eqIdx).trim()
                        val value = firstPair.substring(eqIdx + 1).trim()
                        if (value.isNotBlank() && value != "EXPIRED") {
                            capturedSetCookies[name] = value
                        }
                    }
                }
                resp
            }
            .build()

        val req = Request.Builder()
            .url(exchangeUrl)
            .header("User-Agent", LOGIN_USER_AGENT)
            .get()
            .build()

        client.newCall(req).execute().use { _ ->
            val serviceToken = cookieJar.findCookie("serviceToken") ?: capturedSetCookies["serviceToken"]
            val cookieUserId = cookieJar.findCookie("userId") ?: capturedSetCookies["userId"]
            val cookieCUserId = cookieJar.findCookie("cUserId") ?: capturedSetCookies["cUserId"]
            return Triple(serviceToken, cookieUserId, cookieCUserId)
        }
    }

    private fun parseXiaomiJson(raw: String): JsonObject {
        val cleaned = raw.trim().removePrefix("&&&START&&&").trim()
        return json.decodeFromString(JsonObject.serializer(), cleaned)
    }

    companion object {
        private const val LOGIN_USER_AGENT =
            "Android-7.1.1-1.0.0-ONEPLUS A3010-136-MI_APP_STORE"

        val DefaultMijiaJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }
}
