package com.huanchengfly.tieba.post.utils

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.util.Locale

private const val PORTRAIT_BASE_URL = "https://himg.bdimg.com/sys/portrait/item/"
private const val LEGACY_HTTPS_PORTRAIT_PREFIX = "https://tb.himg.baidu.com/sys/portrait/item/"
private const val LEGACY_HTTPS_BIG_PORTRAIT_PREFIX = "https://tb.himg.baidu.com/sys/portraith/item/"
private const val LEGACY_HTTP_PORTRAIT_PREFIX = "http://tb.himg.baidu.com/sys/portrait/item/"
private const val LEGACY_HTTP_BIG_PORTRAIT_PREFIX = "http://tb.himg.baidu.com/sys/portraith/item/"

fun base64EncodeUtf8(s: String?): String {
    if (s == null) return ""
    return Base64.encodeToString(s.toByteArray(StandardCharsets.UTF_8), Base64.DEFAULT)
}

fun base64DecodeUtf8(s: String?): String {
    if (s.isNullOrEmpty()) return ""
    return String(Base64.decode(s.toByteArray(StandardCharsets.UTF_8), Base64.DEFAULT), StandardCharsets.UTF_8)
}

fun normalizeAvatarUrl(portrait: String?): String {
    if (portrait.isNullOrEmpty()) return ""
    return when {
        portrait.startsWith(LEGACY_HTTPS_PORTRAIT_PREFIX) ->
            PORTRAIT_BASE_URL + portrait.removePrefix(LEGACY_HTTPS_PORTRAIT_PREFIX)
        portrait.startsWith(LEGACY_HTTPS_BIG_PORTRAIT_PREFIX) ->
            PORTRAIT_BASE_URL + portrait.removePrefix(LEGACY_HTTPS_BIG_PORTRAIT_PREFIX)
        portrait.startsWith(LEGACY_HTTP_PORTRAIT_PREFIX) ->
            PORTRAIT_BASE_URL + portrait.removePrefix(LEGACY_HTTP_PORTRAIT_PREFIX)
        portrait.startsWith(LEGACY_HTTP_BIG_PORTRAIT_PREFIX) ->
            PORTRAIT_BASE_URL + portrait.removePrefix(LEGACY_HTTP_BIG_PORTRAIT_PREFIX)
        portrait.startsWith("http://") || portrait.startsWith("https://") ->
            portrait
        else -> "$PORTRAIT_BASE_URL$portrait"
    }
}

fun matchesHostOrSubdomain(host: String?, domain: String): Boolean {
    val normalizedHost = host?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val normalizedDomain = domain.trim().lowercase(Locale.ROOT)
    if (normalizedHost.isEmpty() || normalizedHost.startsWith(".") || normalizedDomain.isEmpty()) {
        return false
    }
    return normalizedHost == normalizedDomain || normalizedHost.endsWith(".$normalizedDomain")
}
