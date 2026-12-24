package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.BaiduQrLoginHelper
import com.huanchengfly.tieba.post.api.Header
import com.huanchengfly.tieba.post.api.Param
import com.huanchengfly.tieba.post.api.retrofit.adapter.BodyCallAdapter
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.AddWebCookieInterceptor
import com.huanchengfly.tieba.post.api.retrofit.interceptors.FailureResponseInterceptor
import com.huanchengfly.tieba.post.api.retrofit.interceptors.SortAndSignInterceptor
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.ui.page.webview.WebResourceInterceptor
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.SofireUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Connection
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class NetSecurityFixesTest {

    private class FakeChain(
        private val request: Request,
        private val onProceed: (Request) -> Response,
    ) : Interceptor.Chain {
        var proceededRequest: Request? = null

        override fun request(): Request = request

        override fun proceed(request: Request): Response {
            proceededRequest = request
            return onProceed(request)
        }

        override fun connection(): Connection? = null
        override fun call(): Call = throw UnsupportedOperationException()
        override fun connectTimeoutMillis(): Int = 1000
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun readTimeoutMillis(): Int = 1000
        override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun writeTimeoutMillis(): Int = 1000
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    }

    private class FakeRetrofitCall<T>(
        private val result: retrofit2.Response<T>,
    ) : retrofit2.Call<T> {
        override fun enqueue(callback: retrofit2.Callback<T>) {
            callback.onResponse(this, result)
        }

        override fun isExecuted(): Boolean = true
        override fun clone(): retrofit2.Call<T> = this
        override fun isCanceled(): Boolean = false
        override fun cancel() {}
        override fun execute(): retrofit2.Response<T> = result
        override fun request(): Request = Request.Builder().url("https://c.tieba.baidu.com/").build()
        override fun timeout(): Timeout = Timeout.NONE
    }

    private fun okResponse(request: Request, body: ResponseBody): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body)
            .build()

    @Test
    fun flowCallAdapter_httpErrorThrowsHttpExceptionInsteadOfNpe() = runBlocking {
        val adapter = BodyCallAdapter<String>(String::class.java)
        val errorBody = """{"error_code":500}""".toResponseBody("application/json".toMediaType())
        val call = FakeRetrofitCall<String>(retrofit2.Response.error(503, errorBody))
        try {
            adapter.adapt(call).first()
            fail("Expected HttpException")
        } catch (e: HttpException) {
            assertEquals(503, e.code())
        }
    }

    @Test
    fun sortAndSignInterceptor_handlesMultiEqualsAndEncodedAmpersand() {
        val interceptor = SortAndSignInterceptor("secret!")

        // FormBody containing value with '=' and an empty value edge case
        val formBody = FormBody.Builder()
            .add(Param.CLIENT_VERSION, "12.0")
            .add("token", "abc==def=ghi")
            .add("empty", "")
            .build()
        val formRequest = Request.Builder()
            .url("https://c.tieba.baidu.com/c/f/test")
            .post(formBody)
            .build()
        val formChain = FakeChain(formRequest) { req ->
            okResponse(req, "".toResponseBody())
        }
        interceptor.intercept(formChain)
        val signedForm = formChain.proceededRequest!!.body as FormBody
        val tokenValue = (0 until signedForm.size)
            .firstOrNull { signedForm.name(it) == "token" }
            ?.let { signedForm.value(it) }
        assertEquals("abc==def=ghi", tokenValue)
        assertTrue((0 until signedForm.size).any { signedForm.name(it) == Param.SIGN })

        // Query containing encoded '&' (%26)
        val queryRequest = Request.Builder()
            .url("https://c.tieba.baidu.com/c/f/test?BDUSS=test_b&word=a%26b")
            .get()
            .build()
        val queryChain = FakeChain(queryRequest) { req ->
            okResponse(req, "".toResponseBody())
        }
        interceptor.intercept(queryChain)
        val signedUrl = queryChain.proceededRequest!!.url
        val expectedSign = interceptor.calculateSign("BDUSS=test_bword=a&b", "secret!")
        assertEquals(expectedSign, signedUrl.queryParameter(Param.SIGN))
    }

    @Test
    fun addWebCookieInterceptor_mergesCookiesAndRestrictsHost() {
        val previous = AccountUtil.getLoginInfo()
        try {
            AccountUtil.updateCurrentAccount(
                Account(uid = "1", bduss = "b1", cookie = "BDUSS=new_bduss; STOKEN=s1")
            )

            val trustedReq = Request.Builder()
                .url("https://tieba.baidu.com/mo/q/search/forum")
                .header(Header.COOKIE, "CUID=abc; BDUSS=old_bduss")
                .get()
                .build()
            val trustedChain = FakeChain(trustedReq) { req -> okResponse(req, "".toResponseBody()) }
            AddWebCookieInterceptor.intercept(trustedChain)
            val merged = trustedChain.proceededRequest!!.header(Header.COOKIE).orEmpty()
            assertTrue(merged.contains("CUID=abc"))
            assertTrue(merged.contains("BDUSS=new_bduss"))
            assertTrue(merged.contains("STOKEN=s1"))

            val externalReq = Request.Builder()
                .url("https://evil.example.com/collect")
                .get()
                .build()
            val externalChain = FakeChain(externalReq) { req -> okResponse(req, "".toResponseBody()) }
            AddWebCookieInterceptor.intercept(externalChain)
            assertNull(externalChain.proceededRequest!!.header(Header.COOKIE))

            // Logged out: must not add empty Cookie header
            AccountUtil.updateCurrentAccount(null)
            val loggedOutReq = Request.Builder()
                .url("https://tieba.baidu.com/mo/q/search/forum")
                .get()
                .build()
            val loggedOutChain = FakeChain(loggedOutReq) { req -> okResponse(req, "".toResponseBody()) }
            AddWebCookieInterceptor.intercept(loggedOutChain)
            assertNull(loggedOutChain.proceededRequest!!.header(Header.COOKIE))
        } finally {
            AccountUtil.updateCurrentAccount(previous)
        }
    }

    @Test
    fun failureResponseInterceptor_skipsBinaryAndOversizedBodiesButCatchesSmallJsonError() {
        assertFalse(FailureResponseInterceptor.shouldInspectContentType("image", "png"))
        assertFalse(FailureResponseInterceptor.shouldInspectContentType("application", "octet-stream"))
        assertTrue(FailureResponseInterceptor.shouldInspectContentType("application", "json"))
        assertTrue(FailureResponseInterceptor.shouldInspectContentType("text", "html"))

        val binaryReq = Request.Builder().url("https://c.tieba.baidu.com/img.png").get().build()
        val binaryChain = FakeChain(binaryReq) { req ->
            okResponse(req, ByteArray(16).toResponseBody("image/png".toMediaType()))
        }
        assertEquals(200, FailureResponseInterceptor.intercept(binaryChain).code)

        val oversizedJson = """{"error_code":1,"data":"${"x".repeat(300 * 1024)}"}"""
        val bigReq = Request.Builder().url("https://c.tieba.baidu.com/big").get().build()
        val bigChain = FakeChain(bigReq) { req ->
            okResponse(req, oversizedJson.toResponseBody("application/json".toMediaType()))
        }
        assertEquals(200, FailureResponseInterceptor.intercept(bigChain).code)

        val errJson = """{"error_code":110000,"error_msg":"not logged in"}"""
        val errReq = Request.Builder().url("https://c.tieba.baidu.com/err").get().build()
        val errChain = FakeChain(errReq) { req ->
            okResponse(req, errJson.toResponseBody("application/json".toMediaType()))
        }
        try {
            FailureResponseInterceptor.intercept(errChain)
            fail("Expected TiebaApiException")
        } catch (e: TiebaApiException) {
            assertEquals(110000, e.code)
        }
    }

    @Test
    fun sofireUtils_verifiesTrailingMd5Digest() {
        val key = "0123456789abcdef".encodeToByteArray()
        val iv = IvParameterSpec(ByteArray(16))
        val plaintext = """{"token":"verified_zid_123"}""".encodeToByteArray()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), iv)
        }
        val ciphertext = cipher.doFinal(plaintext)
        val digest = MessageDigest.getInstance("MD5").digest(plaintext)

        val decoded = SofireUtils.decryptAndVerifyPayload(ciphertext + digest, key, iv)
        assertEquals("""{"token":"verified_zid_123"}""", decoded)

        val tamperedDigest = digest.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        try {
            SofireUtils.decryptAndVerifyPayload(ciphertext + tamperedDigest, key, iv)
            fail("Expected SecurityException on tampered MD5")
        } catch (_: SecurityException) {
            // Expected
        }
    }

    @Test
    fun qrLoginAndWebResourceHelpers_enforceHttpsAndSkipPassportJsDiskCache() {
        assertEquals(
            "https://passport.baidu.com/qrcode?sign=1",
            BaiduQrLoginHelper.normalizeQrImgUrl("http://passport.baidu.com/qrcode?sign=1")
        )
        assertEquals(
            "https://passport.baidu.com/qrcode?sign=1",
            BaiduQrLoginHelper.normalizeQrImgUrl("passport.baidu.com/qrcode?sign=1")
        )
        assertFalse(
            WebResourceInterceptor.shouldInterceptForDiskCache(
                "passport.baidu.com",
                "application/javascript"
            )
        )
        assertTrue(
            WebResourceInterceptor.shouldInterceptForDiskCache(
                "tb1.bdstatic.com",
                "application/javascript"
            )
        )
    }
}
