package com.huanchengfly.tieba.post.utils

import android.util.Log
import androidx.annotation.VisibleForTesting
import com.huanchengfly.tieba.post.App
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Collections
import java.util.LinkedHashMap

/**
 * Two-tier (L1 Memory LRU + L2 Disk) Stale-While-Revalidate (SWR) cache manager.
 * Provides instant 0ms cold-start rendering and feed switching with background asynchronous revalidation
 * and degraded offline fallback.
 */
object SwrCacheManager {
    private const val TAG = "SwrCacheManager"

    const val DEFAULT_TTL_MILLIS: Long = 10 * 60 * 1000L // 10 minutes fresh window
    const val DEFAULT_STALE_TOLERATE_MILLIS: Long = 7 * 24 * 60 * 60 * 1000L // 7 days stale tolerance
    const val MAX_DISK_CACHE_BYTES: Long = 32L * 1024 * 1024 // 32 MB L2 disk cache cap
    const val MAX_DISK_CACHE_FILES: Int = 256
    internal const val MAX_MEMORY_BYTES: Long = 4L * 1024 * 1024 // 4 MB L1 memory budget
    private const val DISK_QUOTA_CHECK_INTERVAL_MILLIS: Long = 30_000L
    private const val MAX_MEMORY_ENTRIES = 64
    private const val MAGIC_HEADER: Int = 0x53575231 // 'SWR1'

    @Volatile
    private var lastDiskQuotaCheckTime: Long = 0L
    private val diskQuotaLock = Any()
    private const val FILE_LOCK_STRIPES = 64
    private val fileLocks = Array(FILE_LOCK_STRIPES) { Any() }

    private fun lockForFile(file: File): Any {
        val index = (file.name.hashCode() and Int.MAX_VALUE) % FILE_LOCK_STRIPES
        return fileLocks[index]
    }

    data class CacheEntry<T>(
        val data: T,
        val createTimestamp: Long,
        val ttlMillis: Long,
        val sizeBytes: Long = 0L,
    ) {
        val isStale: Boolean
            get() = (System.currentTimeMillis() - createTimestamp) > ttlMillis

        fun isExpired(staleTolerateMillis: Long): Boolean =
            (System.currentTimeMillis() - createTimestamp) > staleTolerateMillis
    }

    private data class DiskPayload(
        val bytes: ByteArray,
        val timestamp: Long,
        val ttlMillis: Long,
    )

    // L1 LRU Memory Cache bounded by both entry count and serialized byte size
    private val memoryCacheLock = Any()
    private var memoryCacheBytes: Long = 0L
    private val memoryCache = LinkedHashMap<String, CacheEntry<*>>(32, 0.75f, true)

    private fun putMemoryEntry(key: String, entry: CacheEntry<*>) {
        synchronized(memoryCacheLock) {
            val previous = memoryCache.put(key, entry)
            if (previous != null) {
                memoryCacheBytes = (memoryCacheBytes - previous.sizeBytes).coerceAtLeast(0L)
            }
            memoryCacheBytes += entry.sizeBytes.coerceAtLeast(0L)
            val iterator = memoryCache.entries.iterator()
            while (iterator.hasNext() && (memoryCache.size > MAX_MEMORY_ENTRIES || memoryCacheBytes > MAX_MEMORY_BYTES)) {
                val eldest = iterator.next()
                if (memoryCache.size == 1) break
                iterator.remove()
                memoryCacheBytes = (memoryCacheBytes - eldest.value.sizeBytes).coerceAtLeast(0L)
            }
        }
    }

    internal fun currentMemoryCacheBytes(): Long = synchronized(memoryCacheLock) { memoryCacheBytes }
    internal fun currentMemoryCacheSize(): Int = synchronized(memoryCacheLock) { memoryCache.size }

    @Volatile
    private var customBaseDir: File? = null

    @VisibleForTesting
    fun setCustomBaseDirForTesting(dir: File?) {
        customBaseDir = dir
    }

    private fun getCacheDir(): File? {
        customBaseDir?.let {
            if (!it.exists()) it.mkdirs()
            return it
        }
        return runCatching {
            val dir = File(App.INSTANCE.filesDir, "swr_cache")
            if (!dir.exists()) dir.mkdirs()
            dir
        }.getOrNull()
    }

    private fun getCacheFile(key: String): File? {
        val dir = getCacheDir() ?: return null
        val hash = MD5Util.toMd5(key) ?: key.hashCode().toString()
        return File(dir, "$hash.swr")
    }

    /**
     * Put item into L1 memory cache and persist to L2 disk cache.
     */
    fun <T : Any> put(
        key: String,
        data: T,
        serializer: (T) -> ByteArray,
        ttlMillis: Long = DEFAULT_TTL_MILLIS,
        timestamp: Long = System.currentTimeMillis()
    ) {
        val file = getCacheFile(key)
        if (file == null) {
            val sizeBytes = runCatching { serializer(data).size.toLong() }.getOrDefault(0L)
            putMemoryEntry(key, CacheEntry(data, timestamp, ttlMillis, sizeBytes))
            return
        }
        val lock = lockForFile(file)
        synchronized(lock) {
            val bytes = runCatching { serializer(data) }.onFailure {
                Log.w(TAG, "Failed to serialize SWR cache entry for key: $key", it)
            }.getOrNull()
            putMemoryEntry(key, CacheEntry(data, timestamp, ttlMillis, bytes?.size?.toLong() ?: 0L))
            if (bytes != null) {
                runCatching {
                    writeToDiskLocked(file, bytes, timestamp, ttlMillis)
                }.onFailure {
                    Log.w(TAG, "Failed to persist SWR cache entry to disk for key: $key", it)
                }
            }
        }
        scheduleDiskQuotaCheckIfNeeded(file.parentFile, System.currentTimeMillis())
    }

    /**
     * Retrieve item from L1 memory cache or fallback to L2 disk cache.
     * Returns null if not found or if expired past staleTolerateMillis.
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(
        key: String,
        deserializer: (ByteArray) -> T,
        staleTolerateMillis: Long = DEFAULT_STALE_TOLERATE_MILLIS
    ): CacheEntry<T>? {
        // 1. Try L1 memory cache
        val memEntry = synchronized(memoryCacheLock) { memoryCache[key] as? CacheEntry<T> }
        if (memEntry != null) {
            if (!memEntry.isExpired(staleTolerateMillis)) {
                return memEntry
            } else {
                synchronized(memoryCacheLock) {
                    val removed = memoryCache.remove(key)
                    if (removed != null) {
                        memoryCacheBytes = (memoryCacheBytes - removed.sizeBytes).coerceAtLeast(0L)
                    }
                }
            }
        }

        // 2. Try L2 disk cache
        val file = getCacheFile(key) ?: return null
        val diskPayload = readFromDisk(file, staleTolerateMillis) ?: return null
        return runCatching {
            val data = deserializer(diskPayload.bytes)
            val entry = CacheEntry(data, diskPayload.timestamp, diskPayload.ttlMillis, diskPayload.bytes.size.toLong())
            putMemoryEntry(key, entry)
            entry
        }.onFailure {
            Log.w(TAG, "Failed to deserialize SWR cache entry for key: $key, deleting corrupt file", it)
            synchronized(lockForFile(file)) {
                runCatching { file.delete() }
            }
        }.getOrNull()
    }

    /**
     * Remove an entry from both L1 memory cache and L2 disk cache.
     */
    fun evict(key: String) {
        synchronized(memoryCacheLock) {
            val removed = memoryCache.remove(key)
            if (removed != null) {
                memoryCacheBytes = (memoryCacheBytes - removed.sizeBytes).coerceAtLeast(0L)
            }
        }
        runCatching {
            val file = getCacheFile(key) ?: return
            synchronized(lockForFile(file)) {
                file.delete()
            }
        }
    }

    /**
     * Purge all in-memory caches upon low-memory signal.
     */
    fun clearMemoryCache() {
        synchronized(memoryCacheLock) {
            memoryCache.clear()
            memoryCacheBytes = 0L
        }
        Log.d(TAG, "Cleared SWR in-memory cache.")
    }

    /**
     * Clear all disk and memory caches.
     */
    fun clearAll() {
        clearMemoryCache()
        lastDiskQuotaCheckTime = 0L
        runCatching {
            getCacheDir()?.listFiles()?.forEach { file ->
                synchronized(lockForFile(file)) {
                    file.delete()
                }
            }
        }
    }

    private fun scheduleDiskQuotaCheckIfNeeded(dir: File?, nowMillis: Long) {
        if (dir == null) return
        if (nowMillis - lastDiskQuotaCheckTime < DISK_QUOTA_CHECK_INTERVAL_MILLIS) return
        synchronized(diskQuotaLock) {
            if (nowMillis - lastDiskQuotaCheckTime < DISK_QUOTA_CHECK_INTERVAL_MILLIS) return
            lastDiskQuotaCheckTime = nowMillis
        }
        AppCoroutines.ioScope.launch {
            runCatching {
                enforceDiskCacheQuota(dir = dir, nowMillis = System.currentTimeMillis())
            }.onFailure {
                Log.w(TAG, "Failed to enforce SWR disk cache quota", it)
            }
        }
    }

    /**
     * Prunes expired `.swr` files (past [staleTolerateMillis]) and evicts the oldest-modified
     * entries whenever total disk usage exceeds [maxBytes] or file count exceeds [maxFiles].
     *
     * @return number of deleted files.
     */
    fun enforceDiskCacheQuota(
        dir: File? = getCacheDir(),
        maxBytes: Long = MAX_DISK_CACHE_BYTES,
        maxFiles: Int = MAX_DISK_CACHE_FILES,
        nowMillis: Long = System.currentTimeMillis(),
        staleTolerateMillis: Long = DEFAULT_STALE_TOLERATE_MILLIS,
    ): Int {
        if (dir == null || !dir.exists() || !dir.isDirectory) return 0
        val swrFiles = dir.listFiles { file ->
            file.isFile && file.name.endsWith(".swr")
        } ?: return 0
        if (swrFiles.isEmpty()) return 0

        var deleted = 0
        val survivors = ArrayList<File>(swrFiles.size)

        // 1. Prune files whose header timestamp is older than staleTolerateMillis (or corrupted).
        for (file in swrFiles) {
            val survived = synchronized(lockForFile(file)) {
                val headerTimestamp = readHeaderTimestampLocked(file)
                if (headerTimestamp == null || (nowMillis - headerTimestamp) > staleTolerateMillis) {
                    if (file.delete()) {
                        deleted++
                    }
                    false
                } else {
                    true
                }
            }
            if (survived) {
                survivors.add(file)
            }
        }

        // 2. Evict oldest-modified files if remaining size or count exceeds quota.
        var totalBytes = survivors.sumOf { it.length() }
        val safeMaxBytes = maxBytes.coerceAtLeast(0L)
        val safeMaxFiles = maxFiles.coerceAtLeast(0)
        if (totalBytes > safeMaxBytes || survivors.size > safeMaxFiles) {
            survivors.sortBy { it.lastModified() }
            var remainingFiles = survivors.size
            for (file in survivors) {
                if (totalBytes <= safeMaxBytes && remainingFiles <= safeMaxFiles) break
                val deletedSize = synchronized(lockForFile(file)) {
                    val size = file.length()
                    if (file.delete()) size else -1L
                }
                if (deletedSize >= 0L) {
                    deleted++
                    totalBytes -= deletedSize
                    remainingFiles--
                }
            }
        }
        return deleted
    }

    private fun readHeaderTimestampLocked(file: File): Long? {
        if (!file.exists() || !file.isFile || file.length() < 20) return null
        return runCatching {
            FileInputStream(file).use { fis ->
                DataInputStream(fis).use { dis ->
                    val magic = dis.readInt()
                    if (magic != MAGIC_HEADER) return null
                    dis.readLong()
                }
            }
        }.getOrNull()
    }

    private fun writeToDiskLocked(file: File, bytes: ByteArray, timestamp: Long, ttlMillis: Long) {
        val parent = file.parentFile ?: return
        if (!parent.exists()) parent.mkdirs()
        val tempFile = File(parent, "${file.name}.${System.identityHashCode(Thread.currentThread())}.${System.nanoTime()}.tmp")
        var renamed = false
        try {
            FileOutputStream(tempFile).use { fos ->
                DataOutputStream(fos).use { dos ->
                    dos.writeInt(MAGIC_HEADER)
                    dos.writeLong(timestamp)
                    dos.writeLong(ttlMillis)
                    dos.write(bytes)
                    dos.flush()
                }
            }
            renamed = tempFile.renameTo(file)
            if (!renamed) {
                if (file.exists()) {
                    file.delete()
                }
                renamed = tempFile.renameTo(file)
            }
            if (!renamed) {
                throw IOException("Failed to rename temp SWR cache file ${tempFile.name} to ${file.name}")
            }
        } finally {
            if (!renamed && tempFile.exists()) {
                runCatching { tempFile.delete() }
            }
        }
    }

    private fun readFromDisk(file: File, staleTolerateMillis: Long): DiskPayload? {
        return synchronized(lockForFile(file)) {
            if (!file.exists() || !file.isFile) return@synchronized null
            if (file.length() < 20) {
                runCatching { file.delete() }
                return@synchronized null
            }
            var shouldDelete = false
            val payload = runCatching {
                FileInputStream(file).use { fis ->
                    DataInputStream(fis).use { dis ->
                        val magic = dis.readInt()
                        if (magic != MAGIC_HEADER) {
                            shouldDelete = true
                            return@runCatching null
                        }
                        val timestamp = dis.readLong()
                        val ttlMillis = dis.readLong()
                        val age = System.currentTimeMillis() - timestamp
                        if (age > staleTolerateMillis) {
                            shouldDelete = true
                            return@runCatching null
                        }
                        val payloadBytes = dis.readBytes()
                        DiskPayload(payloadBytes, timestamp, ttlMillis)
                    }
                }
            }.onFailure {
                shouldDelete = true
            }.getOrNull()
            if (shouldDelete) {
                runCatching { file.delete() }
            }
            payload
        }
    }

    /**
     * SWR Flow Operator:
     * 1. If cache hit and emitStaleFirst: immediately emits cached snapshot.
     * 2. If fresh and not forceRefresh: finishes immediately (0ms).
     * 3. Revalidates from fetcher() in background. Emits fresh data on success and updates cache.
     * 4. If revalidation fails: if cached data was emitted, suppresses error to keep UI usable;
     *    if no cached data, rethrows to trigger standard error handling.
     */
    fun <T : Any> flowWithSwr(
        key: String,
        fetcher: () -> Flow<T>,
        serializer: (T) -> ByteArray,
        deserializer: (ByteArray) -> T,
        ttlMillis: Long = DEFAULT_TTL_MILLIS,
        staleTolerateMillis: Long = DEFAULT_STALE_TOLERATE_MILLIS,
        forceRefresh: Boolean = false,
        emitStaleFirst: Boolean = true,
        onRevalidationError: ((Throwable) -> Unit)? = null,
    ): Flow<T> = flow {
        val cached = withContext(Dispatchers.IO) {
            get(key, deserializer, staleTolerateMillis)
        }
        var hasEmittedCached = false

        if (cached != null && emitStaleFirst) {
            emit(cached.data)
            hasEmittedCached = true
            if (!forceRefresh && !cached.isStale) {
                return@flow
            }
        }

        try {
            fetcher().collect { freshData ->
                withContext(Dispatchers.IO) {
                    put(key, freshData, serializer, ttlMillis)
                }
                emit(freshData)
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            if (!hasEmittedCached) {
                throw e
            }
            onRevalidationError?.invoke(e)
            Log.w(TAG, "SWR background revalidation failed for key: $key, falling back to cached snapshot", e)
        }
    }
}
