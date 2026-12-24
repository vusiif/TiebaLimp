package com.huanchengfly.tieba.post.utils

import android.util.Base64
import android.util.Log
import com.huanchengfly.tieba.post.api.models.SofireResponseData
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.toMD5
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class SofireRequestBody(
    @SerialName("module_section")
    val moduleSection: List<Map<String, String>>
)

private val secureRandom = SecureRandom()
private const val RANDOM_CHAR_POOL = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

fun generateRandomString(length: Int): String {
    return buildString(length) {
        repeat(length) {
            append(RANDOM_CHAR_POOL[secureRandom.nextInt(RANDOM_CHAR_POOL.length)])
        }
    }
}

object SofireUtils {
    private const val TAG = "SofireUtils"
    const val DEFAULT_APP_KEY = "200033"
    const val DEFAULT_SECRET_KEY = "ea737e4f435b53786043369d2e5ace4f"
    private const val MD5_DIGEST_SIZE = 16
    private val json = Json { ignoreUnknownKeys = true }

    internal fun decryptAndVerifyPayload(
        rawPayload: ByteArray,
        resSkey: ByteArray,
        iv: IvParameterSpec,
    ): String {
        if (rawPayload.size <= MD5_DIGEST_SIZE) {
            throw SecurityException("Sofire payload too short: ${rawPayload.size}")
        }
        val ciphertext = rawPayload.copyOfRange(0, rawPayload.size - MD5_DIGEST_SIZE)
        val trailingDigest = rawPayload.copyOfRange(rawPayload.size - MD5_DIGEST_SIZE, rawPayload.size)
        val decryptCipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        decryptCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(resSkey, "AES"), iv)
        val plaintext = decryptCipher.doFinal(ciphertext)
        val expectedDigest = MessageDigest.getInstance("MD5").digest(plaintext)
        if (!MessageDigest.isEqual(expectedDigest, trailingDigest)) {
            throw SecurityException("Sofire response MD5 integrity check failed")
        }
        return plaintext.decodeToString()
    }

    fun fetchZid(): Flow<String> {
        val appKey = DEFAULT_APP_KEY
        val secKey = DEFAULT_SECRET_KEY
        val cuid = "${UIDUtil.uUID.toMD5().uppercase()}|0"
        val cuidMd5 = cuid.toMD5().lowercase()
        val currTime = "${System.currentTimeMillis() / 1000}"
        val reqBody =
            json.encodeToString(SofireRequestBody(listOf(mapOf("zid" to cuid)))).gzipCompress()
        val randomKey = generateRandomString(16)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val iv = IvParameterSpec(ByteArray(16))
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(randomKey.toByteArray(), "AES"), iv)
        val encBody = cipher.doFinal(reqBody)
        val reqBodyMd5Digest = MessageDigest.getInstance("MD5").apply { update(reqBody) }.digest()
        val finalBody =
            (encBody + reqBodyMd5Digest).toRequestBody("application/x-www-form-urlencoded".toMediaType())
        val headers = mapOf(
            "Pragma" to "no-cache",
            "Accept" to "*/*",
            "Accept-Language" to Locale.getDefault().language,
            "x-device-id" to cuidMd5,
            "x-client-src" to "src",
            "User-Agent" to "x6/$appKey/12.35.1.0/4.4.1.3",
            "x-sdk-ver" to "sofire/3.5.9.6",
            "x-plu-ver" to "x6/4.4.1.3",
            "x-app-ver" to "com.baidu.tieba/12.35.1.0",
            "x-api-ver" to "33"
        )
        val pathMd5 = listOf(appKey, currTime, secKey).joinToString("").toMD5().lowercase()
        val skey = Base64.encodeToString(
            rc442Crypt(randomKey.encodeToByteArray(), cuidMd5.encodeToByteArray(), 16, 32),
            Base64.DEFAULT
        )
        val url = "https://sofire.baidu.com/c/11/z/100/$appKey/$currTime/$pathMd5"
        return RetrofitTiebaApi.SOFIRE_API
            .post(url, skey, finalBody, headers)
            .map {
                val resSkey = rc442Crypt(
                    Base64.decode(it.skey, Base64.DEFAULT),
                    cuidMd5.encodeToByteArray(),
                    16,
                    32
                )
                val rawPayload = Base64.decode(it.data, Base64.DEFAULT)
                val decryptData = json.decodeFromString<SofireResponseData>(
                    decryptAndVerifyPayload(rawPayload, resSkey, iv)
                )
                decryptData.token
            }
            .catch {
                runCatching { Log.w(TAG, "Failed to fetch Sofire ZID", it) }
                emit("")
            }
    }
}