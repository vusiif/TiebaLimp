package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.models.ForumRecommend
import com.huanchengfly.tieba.post.api.models.protos.Anti
import com.huanchengfly.tieba.post.api.models.protos.Page
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.SubPost
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageResponse
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageResponseData
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.StableHolder
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.arch.buildSafeUiStateFlow
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.arch.wrapStable
import com.huanchengfly.tieba.post.repository.PbPageRepository
import com.huanchengfly.tieba.post.utils.SingleAccountSigner
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CoreStabilityFixesTest {

    // --- ComposeHolder equality tests ---

    @Test
    fun testImmutableHolderValueEqualityAndHashCode() {
        val a = wrapImmutable("hello")
        val b = ImmutableHolder("hello")
        val c = wrapImmutable("world")
        val nullA = ImmutableHolder<String?>(null)
        val nullB = ImmutableHolder<String?>(null)

        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertEquals("ImmutableHolder(item=hello)", a.toString())
        assertNotEquals(a, c)
        assertEquals(nullA, nullB)
        assertEquals(0, nullA.hashCode())
        assertNotEquals(a, wrapStable("hello"))
    }

    @Test
    fun testStableHolderValueEqualityAndHashCode() {
        val a = wrapStable(42)
        val b = StableHolder(42)
        val c = wrapStable(99)
        val nullA = StableHolder<Int?>(null)
        val nullB = StableHolder<Int?>(null)

        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertEquals("StableHolder(item=42)", a.toString())
        assertNotEquals(a, c)
        assertEquals(nullA, nullB)
        assertEquals(0, nullA.hashCode())
        assertNotEquals(a, wrapImmutable(42))
    }

    // --- PbPageRepository missing author safety tests ---

    @Test
    fun testPbPageNormalizeHandlesMissingAuthorsWithoutThrowing() {
        val threadAuthor = User(id = 100L, name = "op_user")
        val knownUser = User(id = 200L, name = "known_user")
        val postWithKnownAuthor = Post(
            id = 1L,
            floor = 2,
            author_id = 200L,
            author = null,
            sub_post_list = SubPost(
                pid = 1L,
                sub_post_list = listOf(
                    SubPostList(id = 11L, author_id = 200L, author = null),
                    SubPostList(id = 12L, author_id = 999L, author = null),
                )
            )
        )
        val postWithMissingAuthor = Post(
            id = 2L,
            floor = 3,
            author_id = 888L,
            author = null
        )
        val firstFloorPost = Post(
            id = 0L,
            floor = 1,
            author_id = 100L,
            sub_post_list = SubPost(
                pid = 0L,
                sub_post_list = listOf(
                    SubPostList(id = 21L, author_id = 777L, author = null),
                )
            )
        )
        val response = PbPageResponse(
            data_ = PbPageResponseData(
                page = Page(current_page = 1, total_page = 1),
                forum = SimpleForum(id = 10L, name = "test_forum"),
                anti = Anti(tbs = "tbs_val"),
                thread = ThreadInfo(id = 500L, author = threadAuthor),
                user_list = listOf(threadAuthor, knownUser),
                post_list = listOf(postWithKnownAuthor, postWithMissingAuthor),
                first_floor_post = firstFloorPost
            )
        )

        val normalized = PbPageRepository.normalizeResponse(response)
        val data = normalized.data_!!

        assertEquals(2, data.post_list.size)
        assertEquals(knownUser, data.post_list[0].author)
        assertEquals(200L, data.post_list[0].author_id)
        assertEquals(knownUser, data.post_list[0].sub_post_list?.sub_post_list?.get(0)?.author)
        assertNull(data.post_list[0].sub_post_list?.sub_post_list?.get(1)?.author)

        assertNull(data.post_list[1].author)
        assertEquals(888L, data.post_list[1].author_id)

        assertEquals(threadAuthor, data.first_floor_post?.author)
        assertNull(data.first_floor_post?.sub_post_list?.sub_post_list?.get(0)?.author)
    }

    @Test
    fun testPbPageNormalizeResolvesMissingThreadAuthorFromUserListOrFallback() {
        val resolvedAuthor = User(id = 300L, name = "resolved_op")
        val responseWithAuthorInUserList = PbPageResponse(
            data_ = PbPageResponseData(
                page = Page(current_page = 1, total_page = 1),
                forum = SimpleForum(id = 10L, name = "test_forum"),
                anti = Anti(tbs = "tbs_val"),
                thread = ThreadInfo(id = 600L, authorId = 300L, author = null),
                user_list = listOf(resolvedAuthor),
                post_list = listOf(Post(id = 1L, floor = 1, author_id = 300L, author = null))
            )
        )
        val normalizedFromUserList = PbPageRepository.normalizeResponse(responseWithAuthorInUserList)
        assertEquals(resolvedAuthor, normalizedFromUserList.data_?.thread?.author)
        assertEquals(resolvedAuthor, normalizedFromUserList.data_?.first_floor_post?.author)

        val responseWithoutAuthorAnywhere = PbPageResponse(
            data_ = PbPageResponseData(
                page = Page(current_page = 1, total_page = 1),
                forum = SimpleForum(id = 10L, name = "test_forum"),
                anti = Anti(tbs = "tbs_val"),
                thread = ThreadInfo(id = 601L, authorId = 404L, author = null),
                user_list = emptyList(),
                post_list = listOf(Post(id = 2L, floor = 2, author_id = 500L, author = null))
            )
        )
        val normalizedFallback = PbPageRepository.normalizeResponse(responseWithoutAuthorAnywhere)
        assertEquals(404L, normalizedFallback.data_?.thread?.author?.id)
    }

    // --- OKSigner mSign quota selection tests ---

    @Test
    fun testBuildSignDataListRespectsMSignQuotaAndSafeLevelParsing() {
        val forums = listOf(
            ForumRecommend.LikeForum("1", "signed_already", "10", "1", ""),
            ForumRecommend.LikeForum("2", "low_level", "3", "0", ""),
            ForumRecommend.LikeForum("3", "invalid_level", "bad", "0", ""),
            ForumRecommend.LikeForum("4", "eligible_1", "7", "0", ""),
            ForumRecommend.LikeForum("5", "eligible_2", "9", "0", ""),
            ForumRecommend.LikeForum("6", "eligible_over_quota", "12", "0", ""),
        )

        val result = SingleAccountSigner.buildSignDataList(
            likeForums = forums,
            userName = "tester",
            tbs = "tbs123",
            mSignLevel = 7,
            mSignMax = 2
        )

        // Already-signed forum must be excluded
        assertEquals(5, result.size)
        assertEquals(listOf("2", "3", "4", "5", "6"), result.map { it.forumId })

        val byId = result.associateBy { it.forumId }
        assertFalse(byId.getValue("2").canUseMSign)
        assertFalse(byId.getValue("3").canUseMSign)
        assertTrue(byId.getValue("4").canUseMSign)
        assertTrue(byId.getValue("5").canUseMSign)
        // Third eligible forum exceeds mSignMax=2 and must fall back to individual sign
        assertFalse(byId.getValue("6").canUseMSign)
    }

    @Test
    fun testBuildSignDataListWithZeroMSignMaxMarksNoneEligible() {
        val forums = listOf(
            ForumRecommend.LikeForum("1", "high_level", "15", "0", ""),
        )
        val result = SingleAccountSigner.buildSignDataList(
            likeForums = forums,
            userName = "tester",
            tbs = "tbs123",
            mSignLevel = 1,
            mSignMax = 0
        )

        assertEquals(1, result.size)
        assertFalse(result[0].canUseMSign)
    }

    // --- BaseViewModel safe state stream recovery tests ---

    private sealed interface TestIntent : UiIntent {
        data class Add(val delta: Int) : TestIntent
        data object CrashUpstream : TestIntent
        data object CrashReduce : TestIntent
        data object CrashEvent : TestIntent
    }

    private data class TestState(val count: Int = 0) : UiState

    private sealed interface TestPartialChange : PartialChange<TestState> {
        data class Added(val delta: Int) : TestPartialChange {
            override fun reduce(oldState: TestState): TestState =
                oldState.copy(count = oldState.count + delta)
        }

        data object ThrowInReduce : TestPartialChange {
            override fun reduce(oldState: TestState): TestState {
                throw IllegalStateException("reduce failure")
            }
        }

        data object TriggerEventError : TestPartialChange {
            override fun reduce(oldState: TestState): TestState =
                oldState.copy(count = oldState.count + 1)
        }
    }

    @Test
    fun testBaseViewModelStateFlowRecoversFromStreamReduceAndEventErrors() = runBlocking {
        val intentFlow = MutableSharedFlow<TestIntent>(extraBufferCapacity = 8)
        val subscriptionCount = AtomicInteger(0)
        val subscribedSignals = Channel<Int>(Channel.UNLIMITED)
        val emittedStates = Channel<TestState>(Channel.UNLIMITED)

        val producer = object : PartialChangeProducer<TestIntent, TestPartialChange, TestState> {
            override fun toPartialChangeFlow(intentFlow: Flow<TestIntent>): Flow<TestPartialChange> =
                intentFlow
                    .onStart { subscribedSignals.trySend(subscriptionCount.incrementAndGet()) }
                    .map { intent ->
                        when (intent) {
                            is TestIntent.Add -> TestPartialChange.Added(intent.delta)
                            is TestIntent.CrashUpstream -> throw RuntimeException("upstream failure")
                            is TestIntent.CrashReduce -> TestPartialChange.ThrowInReduce
                            is TestIntent.CrashEvent -> TestPartialChange.TriggerEventError
                        }
                    }
        }

        val job = launch {
            buildSafeUiStateFlow(
                intentFlow = intentFlow,
                initialState = TestState(0),
                partialChangeProducer = producer,
                onPartialChange = { partialChange ->
                    if (partialChange is TestPartialChange.TriggerEventError) {
                        throw IllegalArgumentException("dispatchEvent failure")
                    }
                },
                tag = "TestVM"
            ).collect { emittedStates.send(it) }
        }

        try {
            assertEquals(TestState(0), withTimeout(2_000L) { emittedStates.receive() })
            assertEquals(1, withTimeout(2_000L) { subscribedSignals.receive() })

            // Normal update
            intentFlow.emit(TestIntent.Add(5))
            assertEquals(TestState(5), withTimeout(2_000L) { emittedStates.receive() })

            // Unhandled exception in upstream flow: must recover and preserve state=5
            intentFlow.emit(TestIntent.CrashUpstream)
            assertEquals(2, withTimeout(2_000L) { subscribedSignals.receive() })

            // Subsequent intent still works on top of preserved state=5
            intentFlow.emit(TestIntent.Add(3))
            assertEquals(TestState(8), withTimeout(2_000L) { emittedStates.receive() })

            // Unhandled exception in reduce: keeps state=8, stream remains alive
            intentFlow.emit(TestIntent.CrashReduce)

            // Unhandled exception in dispatchEvent: stream remains alive and reduce still runs
            intentFlow.emit(TestIntent.CrashEvent)
            assertEquals(TestState(9), withTimeout(2_000L) { emittedStates.receive() })
        } finally {
            job.cancel()
        }
    }

    @Test
    fun testBaseViewModelStateFlowCapsInfiniteRapidRetries() = runBlocking {
        var attempts = 0
        val producer = object : PartialChangeProducer<TestIntent, TestPartialChange, TestState> {
            override fun toPartialChangeFlow(intentFlow: Flow<TestIntent>): Flow<TestPartialChange> = flow {
                attempts++
                throw IllegalStateException("synchronous startup error")
            }
        }

        val states = buildSafeUiStateFlow(
            intentFlow = MutableSharedFlow(),
            initialState = TestState(0),
            partialChangeProducer = producer,
            onPartialChange = {},
            tag = "TestVM",
            maxRapidRetries = 3,
            nanoTimeProvider = { 1_000L }
        ).toList()

        assertEquals(listOf(TestState(0)), states)
        assertEquals(4, attempts)
    }
}
