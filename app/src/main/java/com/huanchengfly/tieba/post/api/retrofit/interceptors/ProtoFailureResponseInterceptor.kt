package com.huanchengfly.tieba.post.api.retrofit.interceptors

import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.protos.ProtoCommonResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import okhttp3.Interceptor
import okhttp3.Response

object ProtoFailureResponseInterceptor : Interceptor {
    internal const val MAX_ERROR_PEEK_BYTES = 512L * 1024L

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val body = response.body
        if (!response.isSuccessful || body == null || body.contentLength() == 0L) return response
        if (body.contentLength() > MAX_ERROR_PEEK_BYTES) return response

        val protoCommonResponse = try {
            response.peekBody(MAX_ERROR_PEEK_BYTES).use { peeked ->
                peeked.byteStream().use { inputStream ->
                    ProtoCommonResponse.ADAPTER.decode(inputStream)
                }
            }
        } catch (_: Exception) {
            // If payload exceeds peek limit or is not valid protobuf, let Retrofit converter handle it
            return response
        }

        if (protoCommonResponse.error != null && protoCommonResponse.error.error_code != 0) {
            throw TiebaApiException(CommonResponse(protoCommonResponse.error.error_code, protoCommonResponse.error.error_msg))
        }
        return response
    }
}