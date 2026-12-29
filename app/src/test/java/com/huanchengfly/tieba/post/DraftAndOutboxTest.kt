package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.models.DraftModel
import com.huanchengfly.tieba.post.toJson
import com.huanchengfly.tieba.post.utils.OutboxStore
import com.huanchengfly.tieba.post.utils.PendingReplyItem
import com.huanchengfly.tieba.post.utils.ReplyOutboxManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

class DraftAndOutboxTest {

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

    @Test
    fun testDraftModelHasSameContentIgnoresTimestamp() {
        val d1 = DraftModel(
            text = "hello",
            imageUris = listOf("content://img/1"),
            isOriginImage = true,
            updateTimestamp = 1000L
        )
        val d2 = DraftModel(
            text = "hello",
            imageUris = listOf("content://img/1"),
            isOriginImage = true,
            updateTimestamp = 9999L
        )
        val d3 = DraftModel(
            text = "hello world",
            imageUris = listOf("content://img/1"),
            isOriginImage = true,
            updateTimestamp = 9999L
        )

        assertTrue(d1.hasSameContent(d2))
        assertFalse(d1.hasSameContent(d3))
        assertFalse(d1.hasSameContent(d1.copy(isOriginImage = false)))
    }

    @Test
    fun testDraftModelSerializeAndDeserialize() {
        val original = DraftModel(
            text = "multi line\ndraft",
            imageUris = listOf("file:///a.jpg"),
            isOriginImage = true,
            updateTimestamp = 123456L,
            forumId = 88L,
            forumName = "android",
            threadId = 999L,
            postId = 1001L
        )
        val restored = DraftModel.deserialize(original.serialize())
        assertTrue(original.hasSameContent(restored))
        assertEquals(123456L, restored.updateTimestamp)
        assertEquals(88L, restored.forumId)
        assertEquals("android", restored.forumName)
        assertEquals(999L, restored.threadId)
        assertEquals(1001L, restored.postId)

        val legacy = DraftModel.deserialize("legacy plain text")
        assertEquals("legacy plain text", legacy.text)
        assertTrue(legacy.imageUris.isEmpty())
    }

    @Test
    fun testTransientNetworkErrorClassification() {
        assertTrue(ReplyOutboxManager.isTransientNetworkError(IOException("broken pipe")))
        assertTrue(ReplyOutboxManager.isTransientNetworkError(SocketTimeoutException("timeout")))
        assertTrue(ReplyOutboxManager.isTransientNetworkError(UnknownHostException("offline")))
        assertTrue(
            ReplyOutboxManager.isTransientNetworkError(
                RuntimeException("wrapped", IOException("reset"))
            )
        )
        assertFalse(ReplyOutboxManager.isTransientNetworkError(IllegalArgumentException("bad param")))
    }

    @Test
    fun testOutboxEnqueueDeduplicationAndFlushDelivery() = runBlocking {
        val store = InMemoryOutboxStore()
        val deliveredIds = mutableListOf<String>()
        var currentTime = 1_000_000L

        val manager = ReplyOutboxManager(
            store = store,
            sender = { item -> deliveredIds.add(item.id) },
            onDelivered = { },
            timeProvider = { currentTime }
        )

        val item = PendingReplyItem(
            id = "req-1",
            accountUid = "1001",
            content = "test reply",
            forumId = 10L,
            forumName = "test",
            threadId = 20L,
            tbs = "tbs-xyz",
            createdAt = currentTime
        )

        assertTrue(manager.enqueue(item))
        // Duplicate same target + same content should be ignored
        assertFalse(manager.enqueue(item.copy(id = "req-2")))
        assertEquals(1, manager.pendingCount())

        // Offline flush does nothing
        assertEquals(0, manager.flushPendingReplies(isNetworkAvailable = false))
        assertEquals(1, manager.pendingCount())

        // Online flush delivers and removes from store
        assertEquals(1, manager.flushPendingReplies(isNetworkAvailable = true))
        assertEquals(listOf("req-1"), deliveredIds)
        assertEquals(0, manager.pendingCount())
    }

    @Test
    fun testOutboxRetryAndTtlExpiration() = runBlocking {
        val store = InMemoryOutboxStore()
        var currentTime = 1_000_000L
        var shouldFailTransient = true

        val manager = ReplyOutboxManager(
            store = store,
            sender = {
                if (shouldFailTransient) throw SocketTimeoutException("timeout")
            },
            onDelivered = { },
            timeProvider = { currentTime }
        )

        val item = PendingReplyItem(
            id = "req-retry",
            accountUid = "1001",
            content = "retry me",
            forumId = 10L,
            forumName = "test",
            threadId = 30L,
            tbs = "tbs",
            createdAt = currentTime
        )
        manager.enqueue(item)

        // First transient failure increments retryCount to 1
        assertEquals(0, manager.flushPendingReplies(true))
        assertEquals(1, store.getAll().first().retryCount)

        // Second transient failure increments retryCount to 2
        assertEquals(0, manager.flushPendingReplies(true))
        assertEquals(2, store.getAll().first().retryCount)

        // Recovery succeeds on 3rd attempt
        shouldFailTransient = false
        assertEquals(1, manager.flushPendingReplies(true))
        assertEquals(0, manager.pendingCount())

        // Test TTL expiration
        val expiredItem = item.copy(id = "req-expired", createdAt = currentTime)
        manager.enqueue(expiredItem)
        currentTime += ReplyOutboxManager.OUTBOX_TTL_MS + 1000L
        assertEquals(0, manager.flushPendingReplies(true))
        assertEquals(0, manager.pendingCount())
    }

    @Test
    fun testOutboxManualInspectionRetryAndClear() = runBlocking {
        val store = InMemoryOutboxStore()
        var failSend = true
        val manager = ReplyOutboxManager(
            store = store,
            sender = { if (failSend) throw IOException("offline") },
            onDelivered = { }
        )

        val first = PendingReplyItem(
            id = "item-1",
            accountUid = "1001",
            content = "first",
            forumId = 1L,
            forumName = "f1",
            threadId = 10L,
            tbs = "t1",
            createdAt = 1000L
        )
        val second = PendingReplyItem(
            id = "item-2",
            accountUid = "1001",
            content = "second",
            forumId = 1L,
            forumName = "f1",
            threadId = 20L,
            tbs = "t2",
            createdAt = 2000L
        )
        manager.enqueue(first)
        manager.enqueue(second)

        val ordered = manager.getPendingItems()
        assertEquals(listOf("item-2", "item-1"), ordered.map { it.id })

        // Manual retry fails transiently -> increments retryCount
        assertFalse(manager.retryItem("item-2", isNetworkAvailable = true))
        assertEquals(1, manager.getPendingItems().first { it.id == "item-2" }.retryCount)

        // Manual retry succeeds -> removes item-2
        failSend = false
        assertTrue(manager.retryItem("item-2", isNetworkAvailable = true))
        assertEquals(listOf("item-1"), manager.getPendingItems().map { it.id })

        // Clear all removes remaining
        manager.clearAll()
        assertEquals(0, manager.pendingCount())
    }

    @Test
    fun testOutboxMutexNotHeldDuringSlowNetworkSend() = runBlocking {
        val store = InMemoryOutboxStore()
        val retryEntered = CompletableDeferred<Unit>()
        val releaseRetry = CompletableDeferred<Unit>()
        val flushEntered = CompletableDeferred<Unit>()
        val releaseFlush = CompletableDeferred<Unit>()

        val manager = ReplyOutboxManager(
            store = store,
            sender = { item ->
                when (item.id) {
                    "slow-retry" -> {
                        retryEntered.complete(Unit)
                        releaseRetry.await()
                    }
                    "slow-flush" -> {
                        flushEntered.complete(Unit)
                        releaseFlush.await()
                    }
                }
            },
            onDelivered = { },
            timeProvider = { 5_000L }
        )

        val item1 = PendingReplyItem(
            id = "slow-retry",
            accountUid = "1001",
            content = "slow retry content",
            forumId = 1L,
            forumName = "f1",
            threadId = 100L,
            createdAt = 1000L
        )
        assertTrue(manager.enqueue(item1))

        val retryJob = async(Dispatchers.Default) {
            manager.retryItem("slow-retry", isNetworkAvailable = true)
        }
        withTimeout(2_000) { retryEntered.await() }

        // While retryItem is suspended in sender(), enqueue/getPendingItems/pendingCount must not block
        val item2 = PendingReplyItem(
            id = "slow-flush",
            accountUid = "1001",
            content = "concurrent enqueue during retry",
            forumId = 1L,
            forumName = "f1",
            threadId = 200L,
            createdAt = 2000L
        )
        withTimeout(1_000) {
            assertTrue(manager.enqueue(item2))
            assertEquals(2, manager.pendingCount())
            assertEquals(listOf("slow-flush", "slow-retry"), manager.getPendingItems().map { it.id })
        }

        releaseRetry.complete(Unit)
        assertTrue(retryJob.await())
        assertEquals(listOf("slow-flush"), manager.getPendingItems().map { it.id })

        // Same verification for flushPendingReplies()
        val flushJob = async(Dispatchers.Default) {
            manager.flushPendingReplies(isNetworkAvailable = true)
        }
        withTimeout(2_000) { flushEntered.await() }

        val item3 = PendingReplyItem(
            id = "queued-during-flush",
            accountUid = "1001",
            content = "concurrent enqueue during flush",
            forumId = 1L,
            forumName = "f1",
            threadId = 300L,
            createdAt = 3000L
        )
        withTimeout(1_000) {
            assertTrue(manager.enqueue(item3))
            assertEquals(2, manager.pendingCount())
            assertTrue(manager.getPendingItems().any { it.id == "queued-during-flush" })
        }

        releaseFlush.complete(Unit)
        assertEquals(1, flushJob.await())
        assertEquals(listOf("queued-during-flush"), manager.getPendingItems().map { it.id })
    }

    @Test
    fun testConcurrentRetryAndFlushDoNotDoubleSendSameItem() = runBlocking {
        val store = InMemoryOutboxStore()
        val sendCount = AtomicInteger(0)
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()

        val manager = ReplyOutboxManager(
            store = store,
            sender = {
                sendCount.incrementAndGet()
                firstEntered.complete(Unit)
                releaseFirst.await()
            },
            onDelivered = { },
            timeProvider = { 5_000L }
        )

        val item = PendingReplyItem(
            id = "dup-guard-1",
            accountUid = "1001",
            content = "send only once",
            forumId = 1L,
            forumName = "f1",
            threadId = 500L,
            createdAt = 1000L
        )
        assertTrue(manager.enqueue(item))

        val firstRetry = async(Dispatchers.Default) {
            manager.retryItem("dup-guard-1", isNetworkAvailable = true)
        }
        withTimeout(2_000) { firstEntered.await() }

        // Second retryItem and flushPendingReplies while first is in flight must skip this ID
        val secondRetryResult = withTimeout(1_000) {
            manager.retryItem("dup-guard-1", isNetworkAvailable = true)
        }
        val concurrentFlushCount = withTimeout(1_000) {
            manager.flushPendingReplies(isNetworkAvailable = true)
        }

        assertFalse(secondRetryResult)
        assertEquals(0, concurrentFlushCount)
        assertEquals(1, sendCount.get())

        releaseFirst.complete(Unit)
        assertTrue(firstRetry.await())
        assertEquals(1, sendCount.get())
        assertEquals(0, manager.pendingCount())
    }

    @Test
    fun testPendingReplyItemRedactsSensitiveFieldsAndDoesNotSerializeTbs() {
        val secretContent = "private-reply-body-secret"
        val secretTbs = "tbs-secret-token-123456"
        val item = PendingReplyItem(
            id = "redact-1",
            accountUid = "1001",
            content = secretContent,
            forumId = 42L,
            forumName = "android",
            threadId = 999L,
            tbs = secretTbs,
            createdAt = 123456L
        )

        val rendered = item.toString()
        assertFalse(rendered.contains(secretContent))
        assertFalse(rendered.contains(secretTbs))
        assertTrue(rendered.contains("contentLength=${secretContent.length}"))
        assertTrue(rendered.contains("tbs=<redacted>"))

        val json = item.toJson()
        assertFalse(json.contains(secretTbs))
        assertFalse(json.contains("\"tbs\""))
    }
}
