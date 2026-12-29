package com.huanchengfly.tieba.post.components

import android.net.Uri
import android.os.Bundle
import androidx.navigation.NavType
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.urlDecode
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageExtra
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong

/**
 * Compact route serializer for [ThreadInfo] navigation previews.
 *
 * Stores the full [ThreadInfo] proto in a bounded in-memory LRU cache and puts only a short
 * cache key (`c_<seq>_<threadId>`) into the Compose Navigation route string, preventing
 * SavedStateHandle bloat and `TransactionTooLargeException` on media-rich threads.
 */
class ThreadInfoSerializer {
    fun toRouteString(value: ThreadInfo): String {
        val threadId = if (value.threadId != 0L) value.threadId else value.id
        val key = "${CACHE_KEY_PREFIX}${nextId.incrementAndGet()}_$threadId"
        synchronized(cacheLock) {
            cache[key] = value
        }
        return key
    }

    fun fromRouteString(routeStr: String): ThreadInfo {
        if (routeStr.startsWith(CACHE_KEY_PREFIX)) {
            synchronized(cacheLock) {
                cache[routeStr]?.let { return it }
            }
            val fallbackId = routeStr.substringAfterLast('_').toLongOrNull() ?: 0L
            return ThreadInfo(id = fallbackId, threadId = fallbackId)
        }
        return runCatching {
            val decoded = routeStr.urlDecode()
            val bytes = runCatching { Base64.getUrlDecoder().decode(decoded) }
                .getOrElse { Base64.getDecoder().decode(decoded) }
            ThreadInfo.ADAPTER.decode(bytes)
        }.getOrElse {
            ThreadInfo()
        }
    }

    companion object {
        private const val CACHE_KEY_PREFIX = "c_"
        private const val MAX_CACHE_ENTRIES = 32
        private val nextId = AtomicLong(0L)
        private val cacheLock = Any()
        private val cache = object : LinkedHashMap<String, ThreadInfo>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ThreadInfo>?): Boolean {
                return size > MAX_CACHE_ENTRIES
            }
        }

        fun clearCache() {
            synchronized(cacheLock) {
                cache.clear()
            }
        }

        internal fun cacheSize(): Int = synchronized(cacheLock) { cache.size }
    }
}

object ThreadInfoKSerializer : KSerializer<ThreadInfo> {
    private val delegate = ThreadInfoSerializer()

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ThreadInfoRouteKey", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ThreadInfo) {
        encoder.encodeString(delegate.toRouteString(value))
    }

    override fun deserialize(decoder: Decoder): ThreadInfo {
        return delegate.fromRouteString(decoder.decodeString())
    }
}

object ThreadInfoNavType : NavType<ThreadInfo?>(isNullableAllowed = true) {
    private val delegate = ThreadInfoSerializer()

    override fun put(bundle: Bundle, key: String, value: ThreadInfo?) {
        bundle.putString(key, value?.let { delegate.toRouteString(it) })
    }

    override fun get(bundle: Bundle, key: String): ThreadInfo? {
        return bundle.getString(key)?.let { delegate.fromRouteString(it) }
    }

    override fun parseValue(value: String): ThreadInfo? {
        if (value == "null") return null
        return delegate.fromRouteString(value)
    }

    override fun serializeAsValue(value: ThreadInfo?): String {
        return value?.let { delegate.toRouteString(it) } ?: "null"
    }
}

object ThreadPageExtraNavType : NavType<ThreadPageExtra?>(isNullableAllowed = true) {
    private val json = Json { ignoreUnknownKeys = true }

    override fun put(bundle: Bundle, key: String, value: ThreadPageExtra?) {
        bundle.putString(key, value?.let { json.encodeToString(ThreadPageExtra.serializer(), it) })
    }

    override fun get(bundle: Bundle, key: String): ThreadPageExtra? {
        return bundle.getString(key)?.let {
            runCatching { json.decodeFromString(ThreadPageExtra.serializer(), it) }.getOrNull()
        }
    }

    override fun parseValue(value: String): ThreadPageExtra? {
        if (value == "null") return null
        return runCatching {
            json.decodeFromString(ThreadPageExtra.serializer(), Uri.decode(value))
        }.getOrNull()
    }

    override fun serializeAsValue(value: ThreadPageExtra?): String {
        return value?.let { Uri.encode(json.encodeToString(ThreadPageExtra.serializer(), it)) } ?: "null"
    }
}
