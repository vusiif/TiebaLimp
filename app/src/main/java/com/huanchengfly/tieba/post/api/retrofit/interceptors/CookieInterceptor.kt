package com.huanchengfly.tieba.post.api.retrofit.interceptors

import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.utils.ClientUtils
import com.huanchengfly.tieba.post.utils.AppCoroutines
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.Response

object CookieInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!App.isInitialized || App.isIsolatedProcess) {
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
                    ) && ClientUtils.baiduId.isNullOrEmpty()
                ) {
                    AppCoroutines.ioScope.launch {
                        ClientUtils.saveBaiduId(App.INSTANCE, cookieValue)
                    }
                }
            }
        }

        return response
    }
}