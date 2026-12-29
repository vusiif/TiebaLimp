package com.huanchengfly.tieba.post

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.huanchengfly.tieba.post.utils.AppDatabaseManager
import com.huanchengfly.tieba.post.utils.MD5Util
import com.huanchengfly.tieba.post.utils.OutboxStore
import com.huanchengfly.tieba.post.utils.PendingReplyItem
import com.huanchengfly.tieba.post.utils.PreferenceSnapshotCoordinator
import com.huanchengfly.tieba.post.utils.ReplyOutboxManager
import com.huanchengfly.tieba.post.utils.SwrCacheManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class SwrAndOutboxFixesTest {

    private lateinit var tempDir: File

    private class InMemoryOutboxStore : OutboxStore {
        private val map = linkedMapOf<String, PendingReplyItem>()

        fun getAll(): List<PendingReplyItem> = map.values.toList()

        override suspend fun getAllSuspend(): List<PendingReplyItem> = map.values.toList()

        override suspend fun putSuspend(item: PendingReplyItem) {
            map[item.id] = item
        }

        override suspend fun removeSuspend(id: String) {
            map.remove(id)
        }
    }

    private class FakeDataStore(
        initialPreferences: Preferences = mutablePreferencesOf()
    ) : DataStore<Preferences> {
        val stateFlow = MutableStateFlow(initialPreferences)
        val collectCount = AtomicInteger(0)

        override val data: Flow<Preferences> = flow {
            collectCount.incrementAndGet()
            stateFlow.collect { emit(it) }
        }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(stateFlow.value)
            stateFlow.value = updated
            return updated
        }
    }

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "swr_fixes_test_${System.nanoTime()}")
        tempDir.mkdirs()
        SwrCacheManager.setCustomBaseDirForTesting(tempDir)
        SwrCacheManager.clearAll()
        PreferenceSnapshotCoordinator.clear()
    }

    @After
    fun tearDown() {
        SwrCacheManager.clearAll()
        SwrCacheManager.setCustomBaseDirForTesting(null)
        tempDir.deleteRecursively()
        PreferenceSnapshotCoordinator.clear()
    }

    @Test
    fun testSwrFlowPropagatesCancellationExceptionAfterCachedEmit() = runBlocking {
        val key = "swr_cancel_key"
        SwrCacheManager.put(
            key = key,
            data = "cached_snapshot",
            serializer = { it.toByteArray(Charsets.UTF_8) },
            ttlMillis = 60_000L
        )

        var errorCallbackInvoked = false
        val emitted = mutableListOf<String>()
        try {
            SwrCacheManager.flowWithSwr(
                key = key,
                fetcher = {
                    flow {
                        throw CancellationException("caller cancelled")
                    }
                },
                serializer = { it.toByteArray(Charsets.UTF_8) },
                deserializer = { String(it, Charsets.UTF_8) },
                forceRefresh = true,
                onRevalidationError = {
                    errorCallbackInvoked = true
                }
            ).collect { emitted.add(it) }
            fail("Expected CancellationException to be propagated even after cached emit")
        } catch (e: CancellationException) {
            assertEquals("caller cancelled", e.message)
        }

        assertEquals(listOf("cached_snapshot"), emitted)
        assertFalse("CancellationException must not trigger onRevalidationError", errorCallbackInvoked)
    }

    @Test
    fun testSwrFlowFirstStopsImmediatelyWithoutSwallowingAbortFlowException() = runBlocking {
        val key = "swr_first_key"
        SwrCacheManager.put(
            key = key,
            data = "cached_first",
            serializer = { it.toByteArray(Charsets.UTF_8) },
            ttlMillis = 60_000L
        )

        val fetcherCalls = AtomicInteger(0)
        var errorCallbackInvoked = false
        val firstValue = SwrCacheManager.flowWithSwr(
            key = key,
            fetcher = {
                flow {
                    fetcherCalls.incrementAndGet()
                    emit("network_value")
                }
            },
            serializer = { it.toByteArray(Charsets.UTF_8) },
            deserializer = { String(it, Charsets.UTF_8) },
            forceRefresh = true,
            onRevalidationError = {
                errorCallbackInvoked = true
            }
        ).first()

        assertEquals("cached_first", firstValue)
        assertEquals(0, fetcherCalls.get())
        assertFalse(errorCallbackInvoked)
    }

    @Test
    fun testSwrConcurrentPerKeyDiskWritesLeaveNoTempFiles() {
        val key = "concurrent_disk_key"
        val threads = 8
        val iterations = 40
        val pool = Executors.newFixedThreadPool(threads)
        val startLatch = CountDownLatch(1)
        val doneLatch = CountDownLatch(threads)
        val errorRef = AtomicReference<Throwable?>(null)

        try {
            repeat(threads) { t ->
                pool.submit {
                    startLatch.await()
                    try {
                        repeat(iterations) { i ->
                            val payload = "thread_${t}_iter_${i}_payload"
                            SwrCacheManager.put(
                                key = key,
                                data = payload,
                                serializer = { it.toByteArray(Charsets.UTF_8) },
                                ttlMillis = 60_000L
                            )
                            if (i % 5 == 0) {
                                SwrCacheManager.clearMemoryCache()
                            }
                            val readBack = SwrCacheManager.get(
                                key = key,
                                deserializer = { String(it, Charsets.UTF_8) }
                            )
                            assertNotNull("Read back should remain readable during concurrent writes", readBack)
                        }
                    } catch (tErr: Throwable) {
                        errorRef.compareAndSet(null, tErr)
                    } finally {
                        doneLatch.countDown()
                    }
                }
            }
            startLatch.countDown()
            assertTrue(doneLatch.await(15, TimeUnit.SECONDS))
            errorRef.get()?.let { throw AssertionError("Concurrent SWR read/write failed", it) }
        } finally {
            pool.shutdownNow()
        }

        SwrCacheManager.clearMemoryCache()
        val finalEntry = SwrCacheManager.get(key = key, deserializer = { String(it, Charsets.UTF_8) })
        assertNotNull(finalEntry)
        assertTrue(finalEntry!!.data.startsWith("thread_"))

        val leftoverTmpFiles = tempDir.listFiles { file -> file.name.endsWith(".tmp") } ?: emptyArray()
        assertEquals(
            "No .tmp files should remain after concurrent disk writes",
            0,
            leftoverTmpFiles.size
        )
    }

    @Test
    fun testSwrFailedDiskWriteCleansUpTempFile() {
        val key = "unwritable_target_key"
        val hash = MD5Util.toMd5(key) ?: key.hashCode().toString()
        val blockingDir = File(tempDir, "$hash.swr")
        assertTrue(blockingDir.mkdirs())
        // A non-empty directory at the target path forces File.delete() and renameTo() to fail deterministically
        File(blockingDir, "blocker").writeText("keep")

        SwrCacheManager.put(
            key = key,
            data = "payload_cannot_rename",
            serializer = { it.toByteArray(Charsets.UTF_8) }
        )

        val leftoverTmpFiles = tempDir.listFiles { file -> file.name.endsWith(".tmp") } ?: emptyArray()
        assertEquals(
            "Failed writeToDisk must clean up its .tmp file in finally",
            0,
            leftoverTmpFiles.size
        )
    }

    @Test
    fun testPreferenceSnapshotCoordinatorAtomicConcurrentUpdates() {
        val fakeDataStore = FakeDataStore(mutablePreferencesOf())
        PreferenceSnapshotCoordinator.setSnapshotForTesting(fakeDataStore, mutablePreferencesOf())

        val threadCount = 8
        val updatesPerThread = 25
        val pool = Executors.newFixedThreadPool(threadCount)
        val startLatch = CountDownLatch(1)
        val doneLatch = CountDownLatch(threadCount)
        val errorRef = AtomicReference<Throwable?>(null)

        try {
            repeat(threadCount) { t ->
                pool.submit {
                    startLatch.await()
                    try {
                        repeat(updatesPerThread) { i ->
                            val key = intPreferencesKey("k_${t}_$i")
                            val expectedVal = t * 1000 + i
                            PreferenceSnapshotCoordinator.updateSnapshot(fakeDataStore) { prefs ->
                                prefs[key] = expectedVal
                            }
                        }
                    } catch (e: Throwable) {
                        errorRef.compareAndSet(null, e)
                    } finally {
                        doneLatch.countDown()
                    }
                }
            }
            startLatch.countDown()
            assertTrue(doneLatch.await(10, TimeUnit.SECONDS))
            errorRef.get()?.let { throw AssertionError("Concurrent updateSnapshot failed", it) }
        } finally {
            pool.shutdownNow()
        }

        val finalSnapshot = PreferenceSnapshotCoordinator.getSnapshot(fakeDataStore)
        assertNotNull(finalSnapshot)
        for (t in 0 until threadCount) {
            for (i in 0 until updatesPerThread) {
                val key = intPreferencesKey("k_${t}_$i")
                assertEquals(
                    "Missing or clobbered update for $key",
                    t * 1000 + i,
                    finalSnapshot!![key]
                )
            }
        }
    }

    @Test
    fun testPreferenceSnapshotCoordinatorAttachWarmsSnapshotWithoutDuplicateRead() {
        val key = intPreferencesKey("warm_key")
        val fakeDataStore = FakeDataStore(mutablePreferencesOf(key to 77))
        val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())

        val snapshot = PreferenceSnapshotCoordinator.getOrLoadSnapshot(fakeDataStore, scope)
        assertEquals(77, snapshot[key])
        // Attached collector populated the snapshot immediately; getOrLoadSnapshot must not trigger a 2nd collection
        assertEquals(1, fakeDataStore.collectCount.get())
    }

    @Test
    fun testReplyOutboxAccountUidMismatchGuardDefersCleanly() = runBlocking {
        val store = InMemoryOutboxStore()
        val sentIds = mutableListOf<String>()
        var activeUid: String? = "uid-A"
        val now = 1_000_000L

        val manager = ReplyOutboxManager(
            store = store,
            sender = { item -> sentIds.add(item.id) },
            onDelivered = { },
            timeProvider = { now },
            activeAccountUidProvider = { activeUid }
        )

        val itemA = PendingReplyItem(
            id = "reply-A",
            accountUid = "uid-A",
            content = "hello from A",
            forumId = 1L,
            forumName = "forum",
            threadId = 100L,
            createdAt = now
        )
        val itemB = PendingReplyItem(
            id = "reply-B",
            accountUid = "uid-B",
            content = "hello from B",
            forumId = 1L,
            forumName = "forum",
            threadId = 200L,
            createdAt = now
        )
        val itemBlank = PendingReplyItem(
            id = "reply-blank",
            accountUid = "  ",
            content = "hello blank uid",
            forumId = 1L,
            forumName = "forum",
            threadId = 300L,
            createdAt = now
        )
        val itemNull = PendingReplyItem(
            id = "reply-null",
            accountUid = null,
            content = "hello null uid",
            forumId = 1L,
            forumName = "forum",
            threadId = 400L,
            createdAt = now
        )

        assertTrue(manager.enqueue(itemA))
        assertTrue(manager.enqueue(itemB))
        assertTrue(manager.enqueue(itemBlank))
        assertTrue(manager.enqueue(itemNull))

        // Retrying account B's item while logged into account A must skip/defer cleanly
        assertFalse(manager.retryItem("reply-B", isNetworkAvailable = true))
        assertTrue(sentIds.isEmpty())
        assertEquals(0, store.getAll().first { it.id == "reply-B" }.retryCount)

        // Flushing while logged into account A must deliver ONLY reply-A and preserve reply-B / blank / null untouched
        assertEquals(1, manager.flushPendingReplies(isNetworkAvailable = true))
        assertEquals(listOf("reply-A"), sentIds)
        assertEquals(setOf("reply-B", "reply-blank", "reply-null"), store.getAll().map { it.id }.toSet())
        assertEquals(0, store.getAll().first { it.id == "reply-B" }.retryCount)

        // Logged out (null activeUid) must send nothing
        activeUid = null
        assertEquals(0, manager.flushPendingReplies(isNetworkAvailable = true))
        assertFalse(manager.retryItem("reply-B", isNetworkAvailable = true))
        assertEquals(listOf("reply-A"), sentIds)

        // Switching to account B allows reply-B to deliver, while blank/null UID items remain blocked
        activeUid = "uid-B"
        assertEquals(1, manager.flushPendingReplies(isNetworkAvailable = true))
        assertEquals(listOf("reply-A", "reply-B"), sentIds)
        assertEquals(setOf("reply-blank", "reply-null"), store.getAll().map { it.id }.toSet())
    }

    @Test
    fun testReplyOutboxRetryItemAlignedWithFlushForNonTransientAndMaxRetries() = runBlocking {
        val store = InMemoryOutboxStore()
        var failureToThrow: Throwable = IllegalStateException("server rejected: banned")
        val manager = ReplyOutboxManager(
            store = store,
            sender = { throw failureToThrow },
            onDelivered = { },
            activeAccountUidProvider = { "uid-1" }
        )

        // 1. Non-transient failure in retryItem must remove the item (same as flushPendingReplies)
        val nonTransient = PendingReplyItem(
            id = "non-transient-1",
            accountUid = "uid-1",
            content = "content 1",
            forumId = 1L,
            forumName = "forum",
            threadId = 10L
        )
        assertTrue(manager.enqueue(nonTransient))
        assertFalse(manager.retryItem("non-transient-1", isNetworkAvailable = true))
        assertEquals(0, manager.pendingCount())

        // 2. Transient failure reaching MAX_RETRIES in retryItem must remove the item (same as flushPendingReplies)
        failureToThrow = IOException("network reset")
        val maxRetryItem = PendingReplyItem(
            id = "max-retry-1",
            accountUid = "uid-1",
            content = "content 2",
            forumId = 1L,
            forumName = "forum",
            threadId = 20L,
            retryCount = ReplyOutboxManager.MAX_RETRIES - 1
        )
        assertTrue(manager.enqueue(maxRetryItem))
        assertFalse(manager.retryItem("max-retry-1", isNetworkAvailable = true))
        assertEquals(0, manager.pendingCount())
    }

    @Test
    fun testAppDatabaseManagerNoDuplicateHistoryDataTypeIndex() {
        val statements = AppDatabaseManager.indexStatements
        assertFalse(
            "Duplicate non-unique idx_history_data_type must be removed in favor of idx_history_data_type_unique",
            statements.any { it.contains("idx_history_data_type", ignoreCase = true) }
        )
    }
}
