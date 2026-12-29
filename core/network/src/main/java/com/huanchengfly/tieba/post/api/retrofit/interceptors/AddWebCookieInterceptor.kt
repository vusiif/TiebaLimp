package com.huanchengfly.tieba.post.api.retrofit.interceptors

import com.huanchengfly.tieba.post.api.Header
import com.huanchengfly.tieba.post.api.TiebaNetworkRuntime
import com.huanchengfly.tieba.post.utils.matchesHostOrSubdomain
import okhttp3.Interceptor
import okhttp3.Response

object AddWebCookieInterceptor : Interceptor {
    fun isTrustedCookieHost(host: String): Boolean {
        return matchesHostOrSubdomain(host, "baidu.com") || matchesHostOrSubdomain(host, "tieba.com")
    }

    fun mergeCookies(existingCookie: String?, accountCookie: String?): String {
        val merged = LinkedHashMap<String, String>()
        listOf(existingCookie, accountCookie).forEach { raw ->
            if (!raw.isNullOrBlank()) {
                raw.split(";").forEach { segment ->
                    val trimmed = segment.trim()
                    if (trimmed.isNotEmpty()) {
                        val parts = trimmed.split("=", limit = 2)
                        if (parts.size == 2 && parts[0].isNotBlank()) {
                            merged[parts[0].trim()] = parts[1].trim()
                        }
                    }
                }
            }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var headers = request.headers
        val httpUrl = request.url
        val body = request.body

        var addCookie = true
        val addCookieHeader = headers[Header.ADD_WEB_COOKIE]
        if (addCookieHeader != null) {
            if (addCookieHeader == Header.ADD_WEB_COOKIE_FALSE) addCookie = false
            headers = headers.newBuilder()
                .removeAll(Header.ADD_WEB_COOKIE)
                .build()
        }

        if (addCookie && isTrustedCookieHost(httpUrl.host)) {
            val existingCookie = headers.values(Header.COOKIE)
                .filter { it.isNotBlank() }
                .joinToString("; ")
            val merged = mergeCookies(existingCookie, TiebaNetworkRuntime.config.session.getCookie())
            if (merged.isNotBlank()) {
                headers = headers.newBuilder()
                    .removeAll(Header.COOKIE)
                    .add(Header.COOKIE, merged)
                    .build()
            }
        }

        return chain.proceed(
            request.newBuilder()
                .headers(headers)
                .url(httpUrl)
                .method(request.method, body)
                .build()
        )
    }
}
