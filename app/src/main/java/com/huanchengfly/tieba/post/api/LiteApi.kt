package com.huanchengfly.tieba.post.api

import com.huanchengfly.tieba.post.api.retrofit.NullOnEmptyConverterFactory
import com.huanchengfly.tieba.post.api.retrofit.adapter.DeferredCallAdapterFactory
import com.huanchengfly.tieba.post.api.retrofit.interceptors.CommonHeaderInterceptor
import com.huanchengfly.tieba.post.api.retrofit.interfaces.LiteApiInterface
import com.huanchengfly.tieba.post.utils.AppJson
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

object LiteApi {
    private val connectionPool = ConnectionPool()

    val instance: LiteApiInterface by lazy {
        Retrofit.Builder()
            .baseUrl("https://github.com/")
            .addCallAdapterFactory(DeferredCallAdapterFactory())
            .addConverterFactory(NullOnEmptyConverterFactory())
            .addConverterFactory(AppJson.asConverterFactory("application/json; charset=UTF8".toMediaType()))
            .client(OkHttpClient.Builder().apply {
                addInterceptor(
                    CommonHeaderInterceptor(
                        Header.USER_AGENT to { System.getProperty("http.agent") },
                    )
                )
                connectionPool(connectionPool)
            }.build())
            .build()
            .create(LiteApiInterface::class.java)
    }
}
