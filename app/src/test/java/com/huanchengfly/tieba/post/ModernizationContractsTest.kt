package com.huanchengfly.tieba.post

import android.annotation.SuppressLint
import androidx.navigation.serialization.generateNavArguments
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import okhttp3.HttpUrl.Companion.toHttpUrl
import com.huanchengfly.tieba.post.components.ThreadInfoSerializer
import com.huanchengfly.tieba.post.ui.page.destinations.AboutPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.AccountManagePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.AppThemePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.BlockListPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.BlockSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.CopyTextDialogPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.CustomSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumRuleDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumSearchPostPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HabitSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HistoryPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotTopicDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotTopicListPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.LoginPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.MainPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.MonetTestPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.MoreSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.NotificationsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.OKSignSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ReplyPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SearchPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SubPostsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SubPostsSheetPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadSnapshotPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadStorePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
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

    @SuppressLint("RestrictedApi")
    @Test
    fun `All 32 AppDestinations generate valid Navigation Compose route patterns with empty typeMap`() {
        val serializers = listOf(
            MainPageDestination.serializer(),
            MonetTestPageDestination.serializer(),
            CopyTextDialogPageDestination.serializer(),
            ForumPageDestination.serializer(),
            ForumDetailPageDestination.serializer(),
            ForumRuleDetailPageDestination.serializer(),
            ForumSearchPostPageDestination.serializer(),
            HistoryPageDestination.serializer(),
            HotTopicDetailPageDestination.serializer(),
            HotTopicListPageDestination.serializer(),
            LoginPageDestination.serializer(),
            HotPageDestination.serializer(),
            NotificationsPageDestination.serializer(),
            ReplyPageDestination.serializer(),
            SearchPageDestination.serializer(),
            SettingsPageDestination.serializer(),
            AboutPageDestination.serializer(),
            AccountManagePageDestination.serializer(),
            BlockSettingsPageDestination.serializer(),
            BlockListPageDestination.serializer(),
            CustomSettingsPageDestination.serializer(),
            HabitSettingsPageDestination.serializer(),
            MoreSettingsPageDestination.serializer(),
            OKSignSettingsPageDestination.serializer(),
            AppThemePageDestination.serializer(),
            SubPostsPageDestination.serializer(),
            SubPostsSheetPageDestination.serializer(),
            ThreadPageDestination.serializer(),
            ThreadSnapshotPageDestination.serializer(),
            ThreadStorePageDestination.serializer(),
            UserProfilePageDestination.serializer(),
            WebViewPageDestination.serializer(),
        )

        for (serializer in serializers) {
            val navArgs = serializer.generateNavArguments(typeMap = emptyMap())
            assertNotNull("NavArguments must build cleanly for ${serializer.descriptor.serialName}", navArgs)
        }
    }

    @Test
    fun `AppSketchFactory upgrades cleartext tiebapic and imgsrc image URLs to HTTPS`() {
        val tiebapic = "http://tiebapic.baidu.com/forum/pic/sample.jpg?tbpicau=1".toHttpUrl()
        assertEquals("https", AppSketchFactory.upgradeImageUrlIfNeeded(tiebapic).scheme)
        assertEquals("tiebapic.baidu.com", AppSketchFactory.upgradeImageUrlIfNeeded(tiebapic).host)

        val imgsrc = "http://imgsrc.baidu.com/forum/pic/sample.jpg".toHttpUrl()
        assertEquals("https", AppSketchFactory.upgradeImageUrlIfNeeded(imgsrc).scheme)

        val alreadyHttps = "https://tiebapic.baidu.com/forum/pic/sample.jpg".toHttpUrl()
        assertEquals(alreadyHttps, AppSketchFactory.upgradeImageUrlIfNeeded(alreadyHttps))

        val legacyAllowed = "http://tb.himg.baidu.com/sys/portrait/item/abc".toHttpUrl()
        assertEquals("http", AppSketchFactory.upgradeImageUrlIfNeeded(legacyAllowed).scheme)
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
        assertEquals(ThreadPageFromStoreExtra(maxPid = 789L, maxFloor = 12), decoded.resolveExtra())
        assertEquals(threadInfo, decoded.resolveThreadInfo())
        assertTrue(decoded.scrollToReply)

        val noExtraDest = ThreadPageDestination(threadId = 1L, extra = ThreadPageNoExtra)
        val decodedNoExtra = json.decodeFromString(
            ThreadPageDestination.serializer(),
            json.encodeToString(ThreadPageDestination.serializer(), noExtraDest),
        )
        assertEquals(ThreadPageNoExtra, decodedNoExtra.resolveExtra())
        assertNull(decodedNoExtra.resolveThreadInfo())
    }

    @Test
    fun `ThreadInfoSerializer supports cache hit, cache eviction fallback, and bounded LRU`() {
        val serializer = ThreadInfoSerializer()
        val info = ThreadInfo(id = 4242L, threadId = 4242L, title = "Cached thread")
        val token = serializer.toRouteString(info)
        assertTrue(token.startsWith("c_"))
        assertEquals(info, serializer.fromRouteString(token))

        // After cache clear, fallback preserves threadId/id instead of crashing.
        ThreadInfoSerializer.clearCache()
        val fallback = serializer.fromRouteString(token)
        assertEquals(4242L, fallback.threadId)
        assertEquals(4242L, fallback.id)
        assertEquals("", fallback.title)

        // LRU cache stays bounded at <= 32 entries.
        repeat(50) { idx ->
            serializer.toRouteString(ThreadInfo(id = idx.toLong(), threadId = idx.toLong()))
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
