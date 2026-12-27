package com.huanchengfly.tieba.post.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class QrLoginFatalException(val errno: Int, message: String) : IllegalStateException(message)

sealed class QrLoginState {
    object Loading : QrLoginState()
    data class WaitingForScan(val imgUrl: String, val sign: String) : QrLoginState()
    data class Scanned(val imgUrl: String) : QrLoginState()
    data class Verifying(
        val sessionId: Int,
        val bduss: String,
        val sToken: String,
        val cookieStr: String,
    ) : QrLoginState() {
        override fun toString(): String = "Verifying(sessionId=$sessionId, bduss=***, sToken=***, cookieStr=***)"
    }
    data class Success(val bduss: String, val sToken: String, val cookieStr: String) : QrLoginState() {
        override fun toString(): String = "Success(bduss=***, sToken=***, cookieStr=***)"
    }
    object Expired : QrLoginState()
    data class Error(val message: String) : QrLoginState()
}

data class QrCodeData(
    val imgUrl: String,
    val sign: String,
)

data class QrTokenResult(
    val bduss: String,
    val sToken: String,
    val cookieStr: String,
    val baiduId: String? = null,
) {
    override fun toString(): String = "QrTokenResult(bduss=***, sToken=***, baiduId=$baiduId)"
}

object BaiduQrLoginHelper {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    internal fun buildGetQrCodeUrl(timestamp: Long): HttpUrl =
        HttpUrl.Builder()
            .scheme("https")
            .host("passport.baidu.com")
            .addPathSegments("v2/api/getqrcode")
            .addQueryParameter("lp", "pc")
            .addQueryParameter("qrloginfrom", "pc")
            .addQueryParameter("apiver", "v3")
            .addQueryParameter("tt", timestamp.toString())
            .build()

    internal fun buildPollStatusUrl(sign: String, timestamp: Long): HttpUrl =
        HttpUrl.Builder()
            .scheme("https")
            .host("passport.baidu.com")
            .addPathSegments("channel/unicast")
            .addQueryParameter("channel_id", sign)
            .addQueryParameter("tpl", "tb")
            .addQueryParameter("apiver", "v3")
            .addQueryParameter("tt", timestamp.toString())
            .build()

    internal fun buildExchangeTokensUrl(tokenV: String): HttpUrl =
        HttpUrl.Builder()
            .scheme("https")
            .host("passport.baidu.com")
            .addPathSegments("v3/login/main/qrbdusslogin")
            .addQueryParameter("alg", "v3")
            .addQueryParameter("apiver", "v3")
            .addQueryParameter("bduss", tokenV)
            .addQueryParameter("loginVersion", "v4")
            .addQueryParameter("qrcode", "1")
            .addQueryParameter("tpl", "tb")
            .build()

    private suspend fun executeCancellable(request: Request): Response =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) {
                        continuation.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }

    internal fun normalizeQrImgUrl(raw: String): String {
        return when {
            raw.startsWith("https://", ignoreCase = true) -> raw
            raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.substring(7)
            else -> "https://$raw"
        }
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchQrCode(): Result<QrCodeData> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val url = buildGetQrCodeUrl(System.currentTimeMillis())
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://passport.baidu.com/v2/?login")
                .get()
                .build()

            executeCancellable(request).use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Failed to get qrcode, HTTP ${response.code}")
                }
                val responseBody = response.body?.string().orEmpty()
                val json = JSONObject(responseBody)
                val errno = json.optInt("errno", -1)
                if (errno == 0) {
                    val rawImgUrl = normalizeQrImgUrl(json.getString("imgurl"))
                    val sign = json.getString("sign")
                    QrCodeData(imgUrl = rawImgUrl, sign = sign)
                } else {
                    throw IllegalStateException("Failed to get qrcode, errno: $errno")
                }
            }
        }
    }

    /**
     * Poll unicast endpoint once.
     * @return null if still waiting, "SCANNED" if scanned but waiting confirm, or token string `v` if confirmed.
     */
    suspend fun pollStatusOnce(sign: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val url = buildPollStatusUrl(sign, System.currentTimeMillis())
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://passport.baidu.com/v2/?login")
                .get()
                .build()

            executeCancellable(request).use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Unicast HTTP error: ${response.code}")
                }
                val responseBody = response.body?.string().orEmpty()
                if (responseBody.isBlank()) return@runCatchingCancellable null

                val json = JSONObject(responseBody)
                val errno = json.optInt("errno", -1)
                val channelV = json.optString("channel_v", "")

                if (channelV.isNotEmpty()) {
                    val vJson = JSONObject(channelV)
                    val token = vJson.optString("v", "")
                    if (token.isNotEmpty()) {
                        return@runCatchingCancellable token
                    }
                    val status = vJson.optInt("status", -1)
                    if (status == 1) {
                        return@runCatchingCancellable "SCANNED"
                    }
                }

                if (errno == 1) {
                    // Timeout / still waiting
                    null
                } else if (errno != 0) {
                    throw QrLoginFatalException(errno, "Unicast returned error errno: $errno")
                } else {
                    null
                }
            }
        }
    }

    suspend fun exchangeTokens(tokenV: String): Result<QrTokenResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val url = buildExchangeTokensUrl(tokenV)
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://passport.baidu.com/v2/?login")
                .get()
                .build()

            executeCancellable(request).use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Failed to exchange QR token, HTTP ${response.code}")
                }
                val setCookies = response.headers("Set-Cookie")
                val cookieMap = mutableMapOf<String, String>()
                for (header in setCookies) {
                    val parts = header.split(";")
                    if (parts.isNotEmpty()) {
                        val kv = parts[0].split("=", limit = 2)
                        if (kv.size == 2) {
                            cookieMap[kv[0].trim().uppercase()] = kv[1].trim()
                        }
                    }
                }

                val bodyString = response.body?.string().orEmpty()
                var bduss = cookieMap["BDUSS"].orEmpty()
                var sToken = cookieMap["STOKEN"].orEmpty()

                if (bodyString.isNotEmpty() && (bduss.isEmpty() || sToken.isEmpty())) {
                    runCatching {
                        val trimmed = bodyString.trim()
                        val jsonText = if (trimmed.startsWith("{")) {
                            trimmed
                        } else {
                            val start = trimmed.indexOf('{')
                            val end = trimmed.lastIndexOf('}')
                            if (start in 0 until end) trimmed.substring(start, end + 1) else trimmed
                        }
                        val json = JSONObject(jsonText)
                        val data = json.optJSONObject("data")
                        val session = data?.optJSONObject("session")
                        if (session != null) {
                            if (bduss.isEmpty()) {
                                bduss = session.optString("bduss", "")
                            }
                            if (sToken.isEmpty()) {
                                sToken = session.optString("stoken", "")
                            }
                        }
                    }
                }

                if (bduss.isEmpty()) {
                    throw IllegalStateException("Cannot extract BDUSS from qrbdusslogin response")
                }

                val cookieBuilder = StringBuilder("BDUSS=$bduss;")
                if (sToken.isNotEmpty()) {
                    cookieBuilder.append("STOKEN=$sToken;")
                }
                cookieMap["BAIDUID"]?.let {
                    cookieBuilder.append("BAIDUID=$it;")
                }

                QrTokenResult(
                    bduss = bduss,
                    sToken = sToken,
                    cookieStr = cookieBuilder.toString(),
                    baiduId = cookieMap["BAIDUID"],
                )
            }
        }
    }
}
