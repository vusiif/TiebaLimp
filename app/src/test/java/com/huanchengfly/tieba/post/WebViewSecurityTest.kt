package com.huanchengfly.tieba.post

import android.content.Intent
import com.huanchengfly.tieba.post.ui.page.webview.isExternalPackageAllowed
import com.huanchengfly.tieba.post.ui.page.webview.isInternalHost
import com.huanchengfly.tieba.post.ui.page.webview.isSafeHttpScheme
import com.huanchengfly.tieba.post.ui.page.webview.isSafeHttpUrl
import com.huanchengfly.tieba.post.ui.page.webview.isTiebaHost
import com.huanchengfly.tieba.post.ui.page.webview.matchesHostOrSubdomain
import com.huanchengfly.tieba.post.ui.page.webview.stripDangerousIntentFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewSecurityTest {

    @Test
    fun isTiebaHost_enforcesExactAndSubdomainBoundaries() {
        assertTrue(isTiebaHost("tieba.baidu.com"))
        assertTrue(isTiebaHost("c.tieba.baidu.com"))
        assertTrue(isTiebaHost("sub.c.tieba.baidu.com"))
        assertTrue(isTiebaHost("wapp.baidu.com"))
        assertTrue(isTiebaHost("tiebac.baidu.com"))
        assertTrue(isTiebaHost("  TIEBA.BAIDU.COM  "))

        assertFalse(isTiebaHost("tieba.baidu.com.attacker.tld"))
        assertFalse(isTiebaHost("eviltieba.baidu.com"))
        assertFalse(isTiebaHost("not-tieba.baidu.com"))
        assertFalse(isTiebaHost("evilwapp.baidu.com"))
        assertFalse(isTiebaHost("tiebac.baidu.com.evil.com"))
        assertFalse(isTiebaHost(".tieba.baidu.com"))
        assertFalse(isTiebaHost(""))
        assertFalse(isTiebaHost("   "))
    }

    @Test
    fun isInternalHost_enforcesExactAndSubdomainBoundaries() {
        assertTrue(isInternalHost("tieba.baidu.com"))
        assertTrue(isInternalHost("c.tieba.baidu.com"))
        assertTrue(isInternalHost("wappass.baidu.com"))
        assertTrue(isInternalHost("sub.wappass.baidu.com"))
        assertTrue(isInternalHost("ufosdk.baidu.com"))
        assertTrue(isInternalHost("m.help.baidu.com"))

        assertFalse(isInternalHost("tieba.baidu.com.attacker.tld"))
        assertFalse(isInternalHost("eviltieba.baidu.com"))
        assertFalse(isInternalHost("wappass.baidu.com.attacker.tld"))
        assertFalse(isInternalHost("evilwappass.baidu.com"))
        assertFalse(isInternalHost("ufosdk.baidu.com.evil.com"))
        assertFalse(isInternalHost("m.help.baidu.com.evil.com"))
        assertFalse(isInternalHost("baidu.com"))
        assertFalse(isInternalHost("example.com"))
    }

    @Test
    fun matchesHostOrSubdomain_handlesTrustedCookieDomains() {
        assertTrue(matchesHostOrSubdomain("baidu.com", "baidu.com"))
        assertTrue(matchesHostOrSubdomain("tieba.baidu.com", "baidu.com"))
        assertTrue(matchesHostOrSubdomain("static.tieba.com", "tieba.com"))

        assertFalse(matchesHostOrSubdomain("baidu.com.evil.tld", "baidu.com"))
        assertFalse(matchesHostOrSubdomain("evilbaidu.com", "baidu.com"))
        assertFalse(matchesHostOrSubdomain(".baidu.com", "baidu.com"))
        assertFalse(matchesHostOrSubdomain(null, "baidu.com"))
    }

    @Test
    fun isSafeHttpScheme_allowsOnlyHttpAndHttps() {
        assertTrue(isSafeHttpScheme("http"))
        assertTrue(isSafeHttpScheme("https"))
        assertTrue(isSafeHttpScheme("HTTP"))
        assertTrue(isSafeHttpScheme("HTTPS"))
        assertTrue(isSafeHttpScheme(" https "))

        assertFalse(isSafeHttpScheme("httpfoo"))
        assertFalse(isSafeHttpScheme("httpss"))
        assertFalse(isSafeHttpScheme("javascript"))
        assertFalse(isSafeHttpScheme("file"))
        assertFalse(isSafeHttpScheme("content"))
        assertFalse(isSafeHttpScheme("intent"))
        assertFalse(isSafeHttpScheme("data"))
        assertFalse(isSafeHttpScheme(""))
        assertFalse(isSafeHttpScheme(null))
    }

    @Test
    fun isSafeHttpUrl_allowsValidHttpUrlsAndRejectsDangerousSchemes() {
        assertTrue(isSafeHttpUrl("https://tieba.baidu.com/p/123456"))
        assertTrue(isSafeHttpUrl("http://c.tieba.baidu.com/f?kw=android"))
        assertTrue(isSafeHttpUrl("https://tieba.baidu.com/f?kw=测试 贴吧"))
        assertTrue(isSafeHttpUrl("HTTP://TIEBA.BAIDU.COM/p/1"))

        assertFalse(isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(isSafeHttpUrl("JAVASCRIPT:alert(1)"))
        assertFalse(isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(isSafeHttpUrl("content://com.huanchengfly.tieba.post.share.FileProvider/a.png"))
        assertFalse(isSafeHttpUrl("httpfoo://tieba.baidu.com"))
        assertFalse(isSafeHttpUrl("data:text/html,<script>alert(1)</script>"))
        assertFalse(isSafeHttpUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(isSafeHttpUrl("http://"))
        assertFalse(isSafeHttpUrl("https://"))
        assertFalse(isSafeHttpUrl("http:opaque"))
        assertFalse(isSafeHttpUrl("https://tieba.baidu.com\n/evil"))
        assertFalse(isSafeHttpUrl(""))
        assertFalse(isSafeHttpUrl("   "))
        assertFalse(isSafeHttpUrl(null))
    }

    @Test
    fun stripDangerousIntentFlags_clearsUriGrantFlagsAndPreservesOthers() {
        val combined = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

        val sanitized = stripDangerousIntentFlags(combined)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, sanitized)
        assertEquals(0, sanitized and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals(0, sanitized and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals(0, sanitized and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        assertEquals(0, sanitized and Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
    }

    @Test
    fun isExternalPackageAllowed_blocksOwnPackageTargeting() {
        val ownPkg = "com.huanchengfly.tieba.post"

        assertFalse(isExternalPackageAllowed(ownPkg, listOf("com.external.app"), ownPkg))
        assertFalse(isExternalPackageAllowed(null, listOf(ownPkg), ownPkg))
        assertFalse(isExternalPackageAllowed(null, emptyList(), ownPkg))
        assertTrue(isExternalPackageAllowed(null, listOf(ownPkg, "com.external.app"), ownPkg))
        assertTrue(isExternalPackageAllowed("com.external.app", listOf("com.external.app"), ownPkg))
    }
}
