package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.components.ThreadInfoNavType
import com.huanchengfly.tieba.post.components.ThreadInfoSerializer
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ReplyPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SubPostsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageFromStoreExtra
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageNoExtra
import com.huanchengfly.tieba.post.ui.widgets.compose.VoicePlaybackSnapshot
import com.huanchengfly.tieba.post.ui.widgets.compose.VoicePlaybackState
import com.huanchengfly.tieba.post.ui.widgets.compose.VoicePlayerManager
import com.huanchengfly.tieba.post.ui.widgets.compose.formatVoiceTime
import com.huanchengfly.tieba.post.utils.helios.Hasher
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernizationContractsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @After
    fun tearDown() {
        ThreadInfoSerializer.clearCache()
        VoicePlayerManager.release()
    }

    @Test
    fun `Hasher produces deterministic 5-byte digest across all block boundaries`() {
        val payloads = listOf(
            ByteArray(0),
            "a".toByteArray(),
            "123456789012345".toByteArray(), // 15 bytes (< 1 block)
            "1234567890123456".toByteArray(), // 16 bytes (exact block)
            "12345678901234567".toByteArray(), // 17 bytes (1 block + 1)
            "TiebaLimp-Kotlin-XXHash32-CRC32-multi-block-stability-vector-0123456789".toByteArray(),
        )

        val digests = mutableListOf<ByteArray>()
        for (payload in payloads) {
            val snapshot = payload.copyOf()
            val first = Hasher.hash(payload)
            val second = Hasher.hash(payload)

            assertEquals(5, first.size)
            assertArrayEquals(first, second)
            assertArrayEquals("Hasher must not mutate caller input", snapshot, payload)
            digests.add(first)
        }

        // All distinct payloads must map to distinct 5-byte digests.
        val uniqueHexes = digests.map { bytes -> bytes.joinToString("") { "%02x".format(it) } }.toSet()
        assertEquals(payloads.size, uniqueHexes.size)
    }

    @Test
    fun `AppDestinations serialize and deserialize cleanly with kotlinx serialization`() {
        val forum = ForumPageDestination(forumName = "android")
        assertEquals(
            forum,
            json.decodeFromString(ForumPageDestination.serializer(), json.encodeToString(ForumPageDestination.serializer(), forum)),
        )

        val reply = ReplyPageDestination(
            forumId = 1001L,
            forumName = "kotlin",
            threadId = 999888L,
            postId = 42L,
            replyUserName = "tester",
        )
        assertEquals(
            reply,
            json.decodeFromString(ReplyPageDestination.serializer(), json.encodeToString(ReplyPageDestination.serializer(), reply)),
        )

        val subPosts = SubPostsPageDestination(
            threadId = 777L,
            forumId = 88L,
            postId = 99L,
            subPostId = 101L,
            loadFromSubPost = true,
        )
        assertEquals(
            subPosts,
            json.decodeFromString(SubPostsPageDestination.serializer(), json.encodeToString(SubPostsPageDestination.serializer(), subPosts)),
        )

        val threadInfo = ThreadInfo(id = 123456L, threadId = 123456L, title = "Type-safe route test")
        val threadDest = ThreadPageDestination(
            threadId = 123456L,
            forumId = 55L,
            postId = 66L,
            seeLz = true,
            sortType = 1,
            from = "store",
            extra = ThreadPageFromStoreExtra(maxPid = 789L, maxFloor = 12),
            threadInfo = threadInfo,
            scrollToReply = true,
        )
        val encoded = json.encodeToString(ThreadPageDestination.serializer(), threadDest)
        val decoded = json.decodeFromString(ThreadPageDestination.serializer(), encoded)
        assertEquals(threadDest.threadId, decoded.threadId)
        assertEquals(threadDest.extra, decoded.extra)
        assertEquals(threadInfo, decoded.threadInfo)
        assertTrue(decoded.scrollToReply)

        val noExtraDest = ThreadPageDestination(threadId = 1L, extra = ThreadPageNoExtra)
        val decodedNoExtra = json.decodeFromString(
            ThreadPageDestination.serializer(),
            json.encodeToString(ThreadPageDestination.serializer(), noExtraDest),
        )
        assertEquals(ThreadPageNoExtra, decodedNoExtra.extra)
    }

    @Test
    fun `ThreadInfoNavType supports null, cache hit, cache eviction fallback, and bounded LRU`() {
        assertEquals("null", ThreadInfoNavType.serializeAsValue(null))
        assertNull(ThreadInfoNavType.parseValue("null"))

        val info = ThreadInfo(id = 4242L, threadId = 4242L, title = "Cached thread")
        val token = ThreadInfoNavType.serializeAsValue(info)
        assertTrue(token.startsWith("c_"))
        assertEquals(info, ThreadInfoNavType.parseValue(token))

        // After cache clear, fallback preserves threadId/id instead of crashing.
        ThreadInfoSerializer.clearCache()
        val fallback = ThreadInfoNavType.parseValue(token)
        assertNotNull(fallback)
        assertEquals(4242L, fallback?.threadId)
        assertEquals(4242L, fallback?.id)
        assertEquals("", fallback?.title)

        // LRU cache stays bounded at <= 32 entries.
        repeat(50) { idx ->
            ThreadInfoNavType.serializeAsValue(ThreadInfo(id = idx.toLong(), threadId = idx.toLong()))
        }
        assertTrue(ThreadInfoSerializer.cacheSize() <= 32)
    }

    @Test
    fun `formatVoiceTime handles negative, zero, seconds, and minute boundaries`() {
        assertEquals("0''", formatVoiceTime(-5))
        assertEquals("0''", formatVoiceTime(0))
        assertEquals("7''", formatVoiceTime(7))
        assertEquals("59''", formatVoiceTime(59))
        assertEquals("1'0''", formatVoiceTime(60))
        assertEquals("2'5''", formatVoiceTime(125))
    }

    @Test
    fun `VoicePlayerManager stays idle when released or inactive`() {
        VoicePlayerManager.release()
        assertEquals(VoicePlaybackSnapshot(activeUrl = null, state = VoicePlaybackState.IDLE), VoicePlayerManager.snapshot.value)
        assertEquals(0L, VoicePlayerManager.currentPositionMs("https://example.com/voice.mp3"))
        VoicePlayerManager.releaseIfPlaying("https://example.com/other.mp3")
        assertFalse(VoicePlayerManager.snapshot.value.state == VoicePlaybackState.PLAYING)
    }
}
