package com.huanchengfly.tieba.post.api.retrofit.interceptors

import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.utils.AppJson
import okhttp3.Interceptor
import okhttp3.Response

object FailureResponseInterceptor : Interceptor {
    internal const val MAX_ERROR_PEEK_BYTES = 256L * 1024L

    internal fun shouldInspectContentType(type: String?, subtype: String?): Boolean {
        if (type == null || subtype == null) return true
        val lowerType = type.lowercase()
        val lowerSubtype = subtype.lowercase()
        return lowerSubtype.contains("json") ||
            (lowerType == "text" && (lowerSubtype == "plain" || lowerSubtype == "html" || lowerSubtype == "javascript"))
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val body = response.body
        if (!response.isSuccessful || body == null || body.contentLength() == 0L) return response
        if (body.contentLength() > MAX_ERROR_PEEK_BYTES) return response

        val contentType = body.contentType()
        if (!shouldInspectContentType(contentType?.type, contentType?.subtype)) {
            return response
        }

        val charset = contentType?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        val commonResponse: CommonResponse = runCatching {
            response.peekBody(MAX_ERROR_PEEK_BYTES).use { peeked ->
                val raw = peeked.byteStream().reader(charset).use { it.readText() }
                AppJson.decodeFromString<CommonResponse>(raw)
            }
        }.getOrNull() ?: return response

        if (commonResponse.errorCode != 0) {
            throw TiebaApiException(commonResponse)
        }
        return response
    }
}
