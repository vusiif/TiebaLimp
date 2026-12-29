package com.huanchengfly.tieba.post.components

import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.urlDecode
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageExtra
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

object ThreadPageExtraCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(extra: ThreadPageExtra): String =
        json.encodeToString(ThreadPageExtra.serializer(), extra)

    fun decode(raw: String): ThreadPageExtra? =
        runCatching { json.decodeFromString(ThreadPageExtra.serializer(), raw) }.getOrNull()
}
