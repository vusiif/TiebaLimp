package com.huanchengfly.tieba.post.api

import android.os.Build

private val defaultUserAgent: String =
    "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL} Build/TKQ1.220829.002; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/109.0.5414.86 Mobile Safari/537.36"

fun getUserAgent(appendString: String? = null): String {
    val append = " ${appendString?.trim()}".takeIf { !appendString.isNullOrEmpty() }.orEmpty()
    return "${TiebaNetworkRuntime.config.getUserAgent() ?: defaultUserAgent}$append"
}

fun getCookie(vararg cookies: Pair<String, () -> String?>): String {
    return cookies.map { it.first to it.second() }.filterNot { it.second.isNullOrEmpty() }
        .joinToString("; ") { "${it.first}=${it.second}" }
}

fun getScreenHeight(): Int = TiebaNetworkRuntime.config.getScreenHeight()

fun getScreenWidth(): Int = TiebaNetworkRuntime.config.getScreenWidth()

fun Boolean.booleanToString(): String = if (this) "1" else "0"
