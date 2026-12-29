package com.huanchengfly.tieba.post.api.retrofit.interceptors

import com.huanchengfly.tieba.post.api.TiebaNetworkRuntime
import com.huanchengfly.tieba.post.utils.AppCoroutines
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.Response

object CookieInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val config = TiebaNetworkRuntime.config
        if (!config.canPersistCookies()) {
            return response
        }

        val cookies = response.headers("Set-Cookie")
        if (cookies.isNotEmpty()) {
            cookies.forEach {
                val cookieName = it.substringBefore("=")
                val cookieValue = it.substringAfter("=").substringBefore(";")
                if (cookieName.equals(
                        "BAIDUID",
                        ignoreCase = true
                    ) && config.getBaiduId().isNullOrEmpty()
                ) {
                    AppCoroutines.ioScope.launch {
                        config.saveBaiduId(cookieValue)
                    }
                }
            }
        }

        return response
    }
}
