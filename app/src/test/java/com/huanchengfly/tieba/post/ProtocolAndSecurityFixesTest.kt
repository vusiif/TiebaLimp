package com.huanchengfly.tieba.post

import android.content.Intent
import android.webkit.WebSettings
import com.huanchengfly.tieba.post.api.ClientVersion
import com.huanchengfly.tieba.post.api.CommonRequestDeps
import com.huanchengfly.tieba.post.api.buildCommonRequestInternal
import com.huanchengfly.tieba.post.api.buildProtobufRequestBody
import com.huanchengfly.tieba.post.api.getCookie
import com.huanchengfly.tieba.post.api.models.protos.getUserInfo.GetUserInfoRequest
import com.huanchengfly.tieba.post.api.models.protos.getUserInfo.GetUserInfoRequestData
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ConnectivityInterceptor
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.ui.page.webview.WebResourceInterceptor
import com.huanchengfly.tieba.post.ui.page.webview.buildExternalLaunchPermissionKey
import com.huanchengfly.tieba.post.ui.page.webview.isAllowedExternalIntentAction
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.BlockFilterUtil
import com.huanchengfly.tieba.post.utils.MAX_LAUNCH_URL_REDIRECT_DEPTH
import com.huanchengfly.tieba.post.utils.WebViewHelper
import com.huanchengfly.tieba.post.utils.isTrustedCheckUrlHost
import com.huanchengfly.tieba.post.utils.unwrapLaunchUrl
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

class ProtocolAndSecurityFixesTest {

    private class FakeCommonRequestDeps(
        private val fallbackBduss: String? = "account_bduss",
        private val fallbackStoken: String? = "account_stoken",
    ) : CommonRequestDeps {
        override fun getBduss(): String? = fallbackBduss
        override fun getSToken(): String? = fallbackStoken
        override fun getZid(): String? = "test_zid"
        override fun getClientId(): String = "test_client_id"
        override fun getOsVersion(): String = "35"
        override fun getPhoneImei(): String = "000000000000000"
        override fun getTimestamp(): Long = 1700000000000L
        override fun getActiveTimestamp(): Long = 1700000000000L
        override fun getAndroidId(): String = "android_id_000"
        override fun getEncodedAndroidId(): String = "YW5kcm9pZF9pZF8wMDA="
        override fun getBrand(): String = "TestBrand"
        override fun getAid(): String = "test_aid"
        override fun getCuid(): String = "test_cuid"
        override fun getDeviceScore(): String = "1.0"
        override fun getEventDay(): String = "20261212"
        override fun getFirstInstallTime(): Long = 1700000000000L
        override fun getLastUpdateTime(): Long = 1700000000000L
        override fun getModel(): String = "TestModel"
        override fun getNetType(): Int = 1
        override fun getOaidJson(): String = "{}"
        override fun getEncodedOaid(): String = ""
        override fun getSampleId(): String? = "sample_1"
        override fun getScreenDip(): Double = 3.0
        override fun getScreenHeight(): Int = 2400
        override fun getScreenWidth(): Int = 1080
        override fun getUserAgent(append: String): String = "TestUA $append"
    }

    private class FakeChain(
        private val request: Request,
        private val handler: (Request, Int) -> Response,
    ) : BaseFakeChain() {
        var callCount = 0

        override fun request(): Request = request

        override fun proceed(request: Request): Response {
            callCount++
            return handler(request, callCount)
        }
    }

    // --- Protocol fixes ---

    @Test
    fun getCookie_usesEqualsDelimiterAndSkipsBlankValues() {
        val cookie = getCookie(
            "BDUSS" to { "bduss_token_123" },
            "STOKEN" to { "stoken_token_456" },
            "EMPTY" to { "" },
            "NULL_VAL" to { null },
            "ka" to { "open" },
        )
        assertEquals("BDUSS=bduss_token_123; STOKEN=stoken_token_456; ka=open", cookie)
        assertFalse(cookie.contains(":"))
    }

    @Test
    fun buildCommonRequest_v12AndV12PostRespectCredentialOverridesAndFallbacks() {
        val deps = FakeCommonRequestDeps(
            fallbackBduss = "stored_bduss",
            fallbackStoken = "stored_stoken",
        )

        val v12Override = buildCommonRequestInternal(
            clientVersion = ClientVersion.TIEBA_V12,
            bduss = "new_login_bduss",
            stoken = "new_login_stoken",
            deps = deps,
        )
        assertEquals("new_login_bduss", v12Override.BDUSS)
        assertEquals("new_login_stoken", v12Override.stoken)

        val v12Fallback = buildCommonRequestInternal(
            clientVersion = ClientVersion.TIEBA_V12,
            deps = deps,
        )
        assertEquals("stored_bduss", v12Fallback.BDUSS)
        assertEquals("stored_stoken", v12Fallback.stoken)

        val v12PostOverride = buildCommonRequestInternal(
            clientVersion = ClientVersion.TIEBA_V12_POST,
            bduss = "post_bduss",
            stoken = "post_stoken",
            tbs = "post_tbs",
            deps = deps,
        )
        assertEquals("post_bduss", v12PostOverride.BDUSS)
        assertEquals("post_stoken", v12PostOverride.stoken)
        assertEquals("post_tbs", v12PostOverride.tbs)

        val v12PostFallback = buildCommonRequestInternal(
            clientVersion = ClientVersion.TIEBA_V12_POST,
            deps = deps,
        )
        assertEquals("stored_bduss", v12PostFallback.BDUSS)
        assertEquals("stored_stoken", v12PostFallback.stoken)
    }

    @Test
    fun buildProtobufRequestBody_respectsExplicitStokenOverride() {
        val previous = AccountUtil.getLoginInfo()
        try {
            AccountUtil.updateCurrentAccount(
                Account(uid = "1001", bduss = "acc_bduss", sToken = "acc_stoken")
            )
            val msg = GetUserInfoRequest(GetUserInfoRequestData(uid = 1001L))

            val overrideBody = buildProtobufRequestBody(
                data = msg,
                clientVersion = ClientVersion.TIEBA_V12,
                needSToken = true,
                stoken = "fresh_login_stoken",
            )
            val overrideBuffer = Buffer()
            overrideBody.writeTo(overrideBuffer)
            val overrideText = overrideBuffer.readUtf8()
            assertTrue(overrideText.contains("name=\"stoken\""))
            assertTrue(overrideText.contains("fresh_login_stoken"))
            assertFalse(overrideText.contains("acc_stoken"))

            val fallbackBody = buildProtobufRequestBody(
                data = msg,
                clientVersion = ClientVersion.TIEBA_V12,
                needSToken = true,
            )
            val fallbackBuffer = Buffer()
            fallbackBody.writeTo(fallbackBuffer)
            val fallbackText = fallbackBuffer.readUtf8()
            assertTrue(fallbackText.contains("name=\"stoken\""))
            assertTrue(fallbackText.contains("acc_stoken"))
        } finally {
            AccountUtil.updateCurrentAccount(previous)
        }
    }

    // --- BlockFilterUtil ReDoS hardening ---

    @Test
    fun blockFilterUtil_blocksAllThreeRedosBypassClasses() {
        // 1) Non-ASCII character class bypass
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("([a你]|你)+"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("([^a]|你)+"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("([\\u4f60]|你)+"))

        // 2) Hex / Unicode / Quote / Property escape bypass
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("(a|\\x61)+"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("(a|\\u0061)+"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("(a|\\Qa\\E)+"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("(a|\\p{Lower})+"))

        // 3) Multi-segment unbounded quantifiers with shorthand & arbitrary classes
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("\\w+x\\w+x\\w+x\\w+x\\w+y"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("[a-z]+x[a-z]+x[a-z]+y"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("\\d+x\\d+x\\d+y"))
        assertTrue(BlockFilterUtil.isDangerousRegexPattern("\\w+\\d+"))

        // Safe patterns remain accepted
        assertFalse(BlockFilterUtil.isDangerousRegexPattern("https?://[a-z0-9.-]+/\\S+"))
        assertFalse(BlockFilterUtil.isDangerousRegexPattern("(广告|兼职)+"))
        assertFalse(BlockFilterUtil.isDangerousRegexPattern("([a-z]|[0-9])+"))
    }

    @Test
    fun blockFilterUtil_safeContainsMatchInAbortsCatastrophicBacktracking() {
        assertTrue(BlockFilterUtil.safeContainsMatchIn(Regex("广告|刷单"), "包含刷单信息"))
        assertFalse(BlockFilterUtil.safeContainsMatchIn(Regex("广告|刷单"), "正常回复内容"))

        // Defense-in-depth: even if an evil regex is compiled directly, step budget aborts safely
        val evilRegex = Regex("(a+)+$")
        val evilInput = "a".repeat(30) + "!"
        assertFalse(
            BlockFilterUtil.safeContainsMatchIn(
                regex = evilRegex,
                input = evilInput,
                maxCharAccess = 10_000,
                timeoutMs = 500L,
            )
        )
    }

    // --- launchUrl domain & recursion guard ---

    @Test
    fun unwrapLaunchUrl_enforcesTrustedCheckUrlDomainAndMaxDepth() {
        assertTrue(isTrustedCheckUrlHost("tieba.baidu.com"))
        assertTrue(isTrustedCheckUrlHost("wapp.baidu.com"))
        assertTrue(isTrustedCheckUrlHost("tieba.com"))
        assertFalse(isTrustedCheckUrlHost("evil.com"))
        assertFalse(isTrustedCheckUrlHost("tieba.baidu.com.evil.com"))

        // Trusted checkurl unwrapping + http://https:// normalization
        val target = "https://example.com/article?id=42"
        val trustedCheckUrl = "https://tieba.baidu.com/mo/q/checkurl?url=${URLEncoder.encode(target, "UTF-8")}"
        assertEquals(target, unwrapLaunchUrl(trustedCheckUrl))

        val doubleScheme = "https://tieba.baidu.com/mo/q/checkurl?url=" +
            URLEncoder.encode("http://https://example.com/fixed", "UTF-8")
        assertEquals("https://example.com/fixed", unwrapLaunchUrl(doubleScheme))

        // Untrusted domain must NOT be unwrapped
        val untrusted = "https://evil.com/mo/q/checkurl?url=${URLEncoder.encode("https://tieba.baidu.com/p/123", "UTF-8")}"
        assertEquals(untrusted, unwrapLaunchUrl(untrusted))

        val spoofed = "https://tieba.baidu.com.evil.com/mo/q/checkurl?url=${URLEncoder.encode(target, "UTF-8")}"
        assertEquals(spoofed, unwrapLaunchUrl(spoofed))

        // Nested checkurl within limit succeeds, exceeding maxDepth aborts safely
        var withinLimit = target
        repeat(MAX_LAUNCH_URL_REDIRECT_DEPTH) {
            withinLimit = "https://tieba.baidu.com/mo/q/checkurl?url=${URLEncoder.encode(withinLimit, "UTF-8")}"
        }
        assertEquals(target, unwrapLaunchUrl(withinLimit))

        val overLimit = "https://tieba.baidu.com/mo/q/checkurl?url=${URLEncoder.encode(withinLimit, "UTF-8")}"
        assertNull(unwrapLaunchUrl(overLimit))

        // tiebaclient preview_file recursion limit
        var clientChain = target
        repeat(MAX_LAUNCH_URL_REDIRECT_DEPTH + 1) {
            clientChain = "tiebaclient://open?action=preview_file&url=${URLEncoder.encode(clientChain, "UTF-8")}"
        }
        assertNull(unwrapLaunchUrl(clientChain))
    }

    // --- WebView security & SSL policy ---

    @Test
    fun webResourceInterceptor_restrictsCookiesAndStripsEncodingHeaders() {
        assertTrue(WebResourceInterceptor.isAuthenticatedHost("tieba.baidu.com"))
        assertTrue(WebResourceInterceptor.isAuthenticatedHost("wappass.baidu.com"))
        assertTrue(WebResourceInterceptor.isAuthenticatedHost("passport.baidu.com"))
        assertFalse(WebResourceInterceptor.isAuthenticatedHost("tb1.bdstatic.com"))
        assertFalse(WebResourceInterceptor.isAuthenticatedHost("imgsrc.baidu.com"))
        assertFalse(WebResourceInterceptor.isAuthenticatedHost("evil.com"))
        assertFalse(WebResourceInterceptor.isAuthenticatedHost("tieba.baidu.com.evil.com"))

        // High-05: WebResourceInterceptor never injects cookies and skips disk cache on auth hosts
        assertFalse(WebResourceInterceptor.shouldAttachCookies("tieba.baidu.com"))
        assertFalse(WebResourceInterceptor.shouldAttachCookies("passport.baidu.com"))
        assertFalse(WebResourceInterceptor.shouldInterceptForDiskCache("tieba.baidu.com", "application/javascript"))
        assertFalse(WebResourceInterceptor.shouldInterceptForDiskCache("wappass.baidu.com", "image/png"))
        assertFalse(WebResourceInterceptor.shouldInterceptForDiskCache("passport.baidu.com", "text/css"))
        assertTrue(WebResourceInterceptor.shouldInterceptForDiskCache("tb1.bdstatic.com", "application/javascript"))

        val filteredReq = WebResourceInterceptor.filterRequestHeaders(
            mapOf(
                "Accept-Encoding" to "gzip, deflate, br",
                "accept-encoding" to "gzip",
                "Cookie" to "BDUSS=secret",
                "Authorization" to "Bearer secret",
                "Referer" to "https://tieba.baidu.com/",
                "User-Agent" to "TestAgent",
            )
        )
        assertFalse(filteredReq.keys.any { it.equals("Accept-Encoding", ignoreCase = true) })
        assertFalse(filteredReq.keys.any { it.equals("Cookie", ignoreCase = true) })
        assertFalse(filteredReq.keys.any { it.equals("Authorization", ignoreCase = true) })
        assertEquals("https://tieba.baidu.com/", filteredReq["Referer"])
        assertEquals("TestAgent", filteredReq["User-Agent"])

        val filteredResp = WebResourceInterceptor.filterResponseHeaders(
            Headers.Builder()
                .add("Content-Encoding", "gzip")
                .add("Content-Length", "1234")
                .add("Cache-Control", "max-age=3600")
                .add("ETag", "\"abc\"")
                .build()
        )
        assertFalse(filteredResp.keys.any { it.equals("Content-Encoding", ignoreCase = true) })
        assertFalse(filteredResp.keys.any { it.equals("Content-Length", ignoreCase = true) })
        assertEquals("max-age=3600", filteredResp["Cache-Control"])
        assertEquals("\"abc\"", filteredResp["ETag"])
    }

    @Test
    fun externalIntentHardening_enforcesViewActionAndPackageScopedPermissionKey() {
        assertTrue(isAllowedExternalIntentAction(Intent.ACTION_VIEW))
        assertTrue(isAllowedExternalIntentAction(null))
        assertTrue(isAllowedExternalIntentAction(""))
        assertFalse(isAllowedExternalIntentAction(Intent.ACTION_SENDTO))
        assertFalse(isAllowedExternalIntentAction(Intent.ACTION_DELETE))
        assertFalse(isAllowedExternalIntentAction("com.attacker.CUSTOM_ACTION"))

        val keyAppA = buildExternalLaunchPermissionKey(
            host = "tieba.baidu.com",
            scheme = "myapp",
            targetPackage = "com.example.appa",
            resolvedPackages = listOf("com.example.appa"),
        )
        val keyAppB = buildExternalLaunchPermissionKey(
            host = "tieba.baidu.com",
            scheme = "myapp",
            targetPackage = "com.example.appb",
            resolvedPackages = listOf("com.example.appb"),
        )
        assertNotEquals(keyAppA, keyAppB)
        assertTrue(keyAppA.contains("com.example.appa"))
        assertTrue(keyAppB.contains("com.example.appb"))
    }

    @Test
    fun connectivityInterceptor_surfacesSslHandshakeExceptionWithoutMaskingAsTimeout() {
        val request = Request.Builder().url("https://c.tieba.baidu.com/c/f/frs/page").get().build()
        val interceptor = ConnectivityInterceptor(networkConnectedProvider = { true })
        val originalCause = SSLHandshakeException("CertPathValidatorException: Trust anchor not found")
        val chain = FakeChain(request) { _, _ -> throw originalCause }

        try {
            interceptor.intercept(chain)
            fail("Expected SSLHandshakeException")
        } catch (e: NoConnectivityException) {
            fail("SSLHandshakeException must not be masked as NoConnectivityException: ${e.message}")
        } catch (e: SSLHandshakeException) {
            assertEquals(1, chain.callCount)
            assertTrue(e.message.orEmpty().contains("SSL/TLS"))
            assertEquals(originalCause, e.cause)
        }
    }

    @Test
    fun webViewHelper_defaultsToMixedContentCompatibilityMode() {
        assertEquals(
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE,
            WebViewHelper.resolveMixedContentMode()
        )
        assertEquals(
            WebSettings.MIXED_CONTENT_NEVER_ALLOW,
            WebViewHelper.resolveMixedContentMode(allowMixedContent = false)
        )
    }
}
