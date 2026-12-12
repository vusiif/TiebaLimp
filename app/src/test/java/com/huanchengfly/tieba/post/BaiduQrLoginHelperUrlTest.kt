package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.BaiduQrLoginHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BaiduQrLoginHelperUrlTest {

    @Test
    fun buildGetQrCodeUrl_constructsExpectedParameters() {
        val url = BaiduQrLoginHelper.buildGetQrCodeUrl(timestamp = 1700000000123L)

        assertEquals("https", url.scheme)
        assertEquals("passport.baidu.com", url.host)
        assertEquals("/v2/api/getqrcode", url.encodedPath)
        assertEquals("pc", url.queryParameter("lp"))
        assertEquals("pc", url.queryParameter("qrloginfrom"))
        assertEquals("v3", url.queryParameter("apiver"))
        assertEquals("1700000000123", url.queryParameter("tt"))
    }

    @Test
    fun buildPollStatusUrl_encodesSpecialCharactersInSign() {
        val trickySign = "abc&tpl=evil=1+2#frag/path?x=y%20z space"
        val url = BaiduQrLoginHelper.buildPollStatusUrl(
            sign = trickySign,
            timestamp = 1700000000000L
        )

        assertEquals("https", url.scheme)
        assertEquals("passport.baidu.com", url.host)
        assertEquals("/channel/unicast", url.encodedPath)
        assertEquals(trickySign, url.queryParameter("channel_id"))
        assertEquals(listOf("tb"), url.queryParameterValues("tpl"))
        assertEquals("v3", url.queryParameter("apiver"))
        assertEquals("1700000000000", url.queryParameter("tt"))
        assertNull(url.queryParameter("x"))
        assertNull(url.fragment)

        val encodedQuery = url.encodedQuery
        assertNotNull(encodedQuery)
        assertTrue(encodedQuery!!.contains("%26"))
        assertTrue(encodedQuery.contains("%3D"))
        assertTrue(encodedQuery.contains("%2B"))
        assertTrue(encodedQuery.contains("%23"))
        assertTrue(encodedQuery.contains("%2520"))
    }

    @Test
    fun buildExchangeTokensUrl_encodesSpecialCharactersInTokenV() {
        val trickyTokenV = "tok+en/with=special&qrcode=0#hash%2Fval space"
        val url = BaiduQrLoginHelper.buildExchangeTokensUrl(tokenV = trickyTokenV)

        assertEquals("https", url.scheme)
        assertEquals("passport.baidu.com", url.host)
        assertEquals("/v3/login/main/qrbdusslogin", url.encodedPath)
        assertEquals(trickyTokenV, url.queryParameter("bduss"))
        assertEquals(listOf("1"), url.queryParameterValues("qrcode"))
        assertEquals("v3", url.queryParameter("alg"))
        assertEquals("v3", url.queryParameter("apiver"))
        assertEquals("v4", url.queryParameter("loginVersion"))
        assertEquals("tb", url.queryParameter("tpl"))
        assertNull(url.fragment)

        val encodedQuery = url.encodedQuery
        assertNotNull(encodedQuery)
        assertTrue(encodedQuery!!.contains("%2B"))
        assertTrue(encodedQuery.contains("%3D"))
        assertTrue(encodedQuery.contains("%26"))
        assertTrue(encodedQuery.contains("%23"))
        assertTrue(encodedQuery.contains("%252F"))
    }
}
