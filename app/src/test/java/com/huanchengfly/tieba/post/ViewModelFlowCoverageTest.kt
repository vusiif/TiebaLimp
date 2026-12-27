package com.huanchengfly.tieba.post

import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.api.models.RelateForumBean
import com.huanchengfly.tieba.post.api.models.ThreadBean
import com.huanchengfly.tieba.post.api.models.ThreadInfoBean
import com.huanchengfly.tieba.post.api.models.ThreadStoreBean
import com.huanchengfly.tieba.post.api.models.TopicInfoBean
import com.huanchengfly.tieba.post.api.models.protos.RecommendForumInfo
import com.huanchengfly.tieba.post.arch.CommonUiEvent
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.arch.buildSafeUiStateFlow
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.ui.page.forum.detail.ForumDetailPartialChange
import com.huanchengfly.tieba.post.ui.page.forum.detail.ForumDetailUiState
import com.huanchengfly.tieba.post.ui.page.history.list.HistoryListPartialChange
import com.huanchengfly.tieba.post.ui.page.history.list.HistoryListUiEvent
import com.huanchengfly.tieba.post.ui.page.history.list.HistoryListUiIntent
import com.huanchengfly.tieba.post.ui.page.history.list.HistoryListUiState
import com.huanchengfly.tieba.post.ui.page.history.list.HistoryListViewModel
import com.huanchengfly.tieba.post.ui.page.hottopic.detail.HotTopicDetailPartialChange
import com.huanchengfly.tieba.post.ui.page.hottopic.detail.HotTopicDetailUiState
import com.huanchengfly.tieba.post.ui.page.settings.block.blocklist.BlockListUiEvent
import com.huanchengfly.tieba.post.ui.page.settings.block.blocklist.BlockListUiIntent
import com.huanchengfly.tieba.post.ui.page.settings.block.blocklist.BlockListViewModel
import com.huanchengfly.tieba.post.ui.page.threadstore.ThreadStorePartialChange
import com.huanchengfly.tieba.post.ui.page.threadstore.ThreadStoreUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelFlowCoverageTest {

    private sealed interface FlowIntent : UiIntent {
        data class SetValue(val value: Int) : FlowIntent
        data class Add(val delta: Int) : FlowIntent
    }

    private data class FlowState(val value: Int = 0) : UiState

    private sealed interface FlowPartialChange : PartialChange<FlowState> {
        data class Set(val value: Int) : FlowPartialChange {
            override fun reduce(oldState: FlowState): FlowState = oldState.copy(value = value)
        }

        data class Add(val delta: Int) : FlowPartialChange {
            override fun reduce(oldState: FlowState): FlowState = oldState.copy(value = oldState.value + delta)
        }
    }

    private class TestHistoryListViewModel : HistoryListViewModel() {
        override fun createPartialChangeProducer(): PartialChangeProducer<HistoryListUiIntent, HistoryListPartialChange, HistoryListUiState> =
            object : PartialChangeProducer<HistoryListUiIntent, HistoryListPartialChange, HistoryListUiState> {
                override fun toPartialChangeFlow(intentFlow: Flow<HistoryListUiIntent>): Flow<HistoryListPartialChange> =
                    intentFlow.filterIsInstance<HistoryListUiIntent.Delete>().map { intent ->
                        if (intent.id > 0L) {
                            HistoryListPartialChange.Delete.Success(intent.id)
                        } else {
                            HistoryListPartialChange.Delete.Failure(IllegalStateException("删除失败"))
                        }
                    }
            }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun buildSafeUiStateFlow_coldIntentFlowDeliversAllIntentsToMergedBranchesAndDedupsStates() = runTest {
        val intents = flowOf(
            FlowIntent.SetValue(10),
            FlowIntent.Add(0), // reduces to same FlowState(10) -> must be deduplicated
            FlowIntent.SetValue(10), // duplicate -> must be deduplicated
            FlowIntent.Add(5),
        )
        val producer = object : PartialChangeProducer<FlowIntent, FlowPartialChange, FlowState> {
            override fun toPartialChangeFlow(intentFlow: Flow<FlowIntent>): Flow<FlowPartialChange> = merge(
                intentFlow.filterIsInstance<FlowIntent.SetValue>().map { FlowPartialChange.Set(it.value) },
                intentFlow.filterIsInstance<FlowIntent.Add>().map { FlowPartialChange.Add(it.delta) },
            )
        }

        val states = buildSafeUiStateFlow(
            intentFlow = intents,
            initialState = FlowState(0),
            partialChangeProducer = producer,
            onPartialChange = {},
            tag = "ColdIntentTest",
        ).take(3).toList()

        assertEquals(listOf(FlowState(0), FlowState(10), FlowState(15)), states)
    }

    @Test
    fun buildSafeUiStateFlow_propagatesCancellationExceptionWithoutRetrying() = runTest {
        var attempts = 0
        val producer = object : PartialChangeProducer<FlowIntent, FlowPartialChange, FlowState> {
            override fun toPartialChangeFlow(intentFlow: Flow<FlowIntent>): Flow<FlowPartialChange> = flow {
                attempts++
                throw CancellationException("caller cancelled")
            }
        }

        var caughtCancellation = false
        try {
            buildSafeUiStateFlow(
                intentFlow = MutableSharedFlow(),
                initialState = FlowState(0),
                partialChangeProducer = producer,
                onPartialChange = {},
                tag = "CancellationTest",
                maxRapidRetries = 5,
            ).toList()
        } catch (_: CancellationException) {
            caughtCancellation = true
        }

        assertTrue(caughtCancellation)
        assertEquals(1, attempts)
    }

    @Test
    fun buildSafeUiStateFlow_resetsRetryBudgetAfterSuccessAndAfterWindowElapses() = runTest {
        var fakeClockNanos = 0L
        var attempt = 0
        val producer = object : PartialChangeProducer<FlowIntent, FlowPartialChange, FlowState> {
            override fun toPartialChangeFlow(intentFlow: Flow<FlowIntent>): Flow<FlowPartialChange> = flow {
                attempt++
                when (attempt) {
                    1 -> throw IOException("rapid failure 1")
                    2 -> {
                        // Success must reset rapid failure counter to 0 before the next failure
                        emit(FlowPartialChange.Add(1))
                        throw IOException("failure after success")
                    }
                    3 -> throw IOException("rapid failure 2 after success")
                    4 -> {
                        // Advance clock past retry window so budget resets across windows
                        fakeClockNanos += 2_000_000_000L
                        throw IOException("failure in new window")
                    }
                    else -> emit(FlowPartialChange.Add(2))
                }
            }
        }

        val states = buildSafeUiStateFlow(
            intentFlow = MutableSharedFlow(),
            initialState = FlowState(0),
            partialChangeProducer = producer,
            onPartialChange = {},
            tag = "RetryWindowTest",
            maxRapidRetries = 2,
            rapidRetryWindowNanos = 1_000_000_000L,
            nanoTimeProvider = { fakeClockNanos },
        ).toList()

        assertEquals(listOf(FlowState(0), FlowState(1), FlowState(3)), states)
        assertEquals(5, attempt)
    }

    @Test
    fun blockListViewModel_orchestratesLoadValidationFailureAndSuccessEvents() = runTest {
        val vm = BlockListViewModel()
        try {
            // 1. Load transitions isLoading from true -> false
            vm.send(BlockListUiIntent.Load)
            val loadedState = withContext(Dispatchers.Default) {
                withTimeout(5_000L) { vm.uiState.first { !it.isLoading } }
            }
            assertFalse(loadedState.isLoading)

            // 2. Add invalid ReDoS regex emits Toast event and keeps state stream alive
            val redosToast = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<CommonUiEvent.Toast>().first()
            }
            vm.send(
                BlockListUiIntent.Add(
                    category = Block.CATEGORY_BLACK_LIST,
                    type = Block.TYPE_REGEX,
                    pattern = "((a)+)+",
                )
            )
            val redosEvent = withContext(Dispatchers.Default) {
                withTimeout(5_000L) { redosToast.await() }
            }
            assertTrue(redosEvent.message.toString().contains("ReDoS"))

            // 3. Add blank keyword rule emits Toast event
            val keywordToast = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<CommonUiEvent.Toast>().first()
            }
            vm.send(
                BlockListUiIntent.Add(
                    category = Block.CATEGORY_BLACK_LIST,
                    type = Block.TYPE_KEYWORD,
                    keywords = listOf("   "),
                )
            )
            val keywordEvent = withContext(Dispatchers.Default) {
                withTimeout(5_000L) { keywordToast.await() }
            }
            assertTrue(keywordEvent.message.toString().contains("关键词"))

            // 4. Add valid rule without initialized database fails gracefully with Toast
            val dbFailToast = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<CommonUiEvent.Toast>().first()
            }
            vm.send(
                BlockListUiIntent.Add(
                    category = Block.CATEGORY_BLACK_LIST,
                    type = Block.TYPE_KEYWORD,
                    keywords = listOf("测试广告"),
                )
            )
            val dbFailEvent = withContext(Dispatchers.Default) {
                withTimeout(5_000L) { dbFailToast.await() }
            }
            assertEquals("保存屏蔽规则失败", dbFailEvent.message.toString())

            // 5. Stream remains healthy after failures: ImportRules, Delete, Clear succeed
            val importDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<BlockListUiEvent.Success.Import>().first()
            }
            vm.send(BlockListUiIntent.ImportRules("[]"))
            val importEvent = withContext(Dispatchers.Default) {
                withTimeout(5_000L) { importDeferred.await() }
            }
            assertEquals(0, importEvent.count)

            val deleteDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<BlockListUiEvent.Success.Delete>().first()
            }
            vm.send(BlockListUiIntent.Delete(id = 42L))
            withContext(Dispatchers.Default) {
                withTimeout(5_000L) { deleteDeferred.await() }
            }

            val clearDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<BlockListUiEvent.Success.Clear>().first()
            }
            vm.send(BlockListUiIntent.Clear(category = null))
            withContext(Dispatchers.Default) {
                withTimeout(5_000L) { clearDeferred.await() }
            }
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun historyListViewModel_dispatchesDeleteSuccessAndFailureEvents() = runTest {
        val vm = TestHistoryListViewModel()
        try {
            val successDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<HistoryListUiEvent.Delete.Success>().first()
            }
            vm.send(HistoryListUiIntent.Delete(id = 10L))
            withContext(Dispatchers.Default) {
                withTimeout(5_000L) { successDeferred.await() }
            }

            val failureDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<HistoryListUiEvent.Delete.Failure>().first()
            }
            vm.send(HistoryListUiIntent.Delete(id = -1L))
            val failureEvent = withContext(Dispatchers.Default) {
                withTimeout(5_000L) { failureDeferred.await() }
            }
            assertEquals("删除失败", failureEvent.errorMsg)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun threadStoreForumDetailAndHotTopicDetail_flowTransitionsRecoverFromErrors() = runTest {
        // ThreadStore: Start -> Failure -> Retry Success -> LoadMore Failure -> Delete
        val item1 = ThreadStoreBean.ThreadStoreInfo(
            threadId = "101",
            title = "Store 1",
            forumName = "kotlin",
            author = ThreadStoreBean.AuthorInfo(lzUid = "1", name = "alice"),
            media = emptyList(),
            isDeleted = "0",
            lastTime = "1700000000",
            type = "0",
            status = "0",
            maxPid = "10",
            minPid = "1",
            markPid = "0",
            markStatus = "0",
            postNo = "1",
            postNoMsg = "",
            count = "0",
        )
        val storeProducer = object :
            PartialChangeProducer<UiIntent, ThreadStorePartialChange, ThreadStoreUiState> {
            override fun toPartialChangeFlow(intentFlow: Flow<UiIntent>): Flow<ThreadStorePartialChange> = flowOf(
                ThreadStorePartialChange.Refresh.Start,
                ThreadStorePartialChange.Refresh.Failure(IOException("offline")),
                ThreadStorePartialChange.Refresh.Success(listOf(item1, item1), hasMore = true),
                ThreadStorePartialChange.LoadMore.Start,
                ThreadStorePartialChange.LoadMore.Failure(IOException("timeout")),
                ThreadStorePartialChange.Delete.Failure(IOException("delete failed")),
                ThreadStorePartialChange.Delete.Success("101"),
            )
        }
        val storeStates = buildSafeUiStateFlow(
            intentFlow = MutableSharedFlow(),
            initialState = ThreadStoreUiState(),
            partialChangeProducer = storeProducer,
            onPartialChange = {},
            tag = "ThreadStoreFlowTest",
        ).toList()

        val finalStore = storeStates.last()
        assertFalse(finalStore.isRefreshing)
        assertFalse(finalStore.isLoadingMore)
        assertNull(finalStore.error)
        assertTrue(finalStore.data.isEmpty())
        assertTrue(storeStates.any { it.error != null })
        assertTrue(storeStates.any { it.data.size == 1 && it.data.first().threadId == "101" })

        // ForumDetail: Start -> Failure -> Retry Success clears error
        val forumInfo = RecommendForumInfo(forum_id = 7L, forum_name = "android", member_count = 42)
        val forumProducer = object :
            PartialChangeProducer<UiIntent, ForumDetailPartialChange, ForumDetailUiState> {
            override fun toPartialChangeFlow(intentFlow: Flow<UiIntent>): Flow<ForumDetailPartialChange> = flowOf(
                ForumDetailPartialChange.Load.Start,
                ForumDetailPartialChange.Load.Failure(IOException("server 500")),
                ForumDetailPartialChange.Load.Start,
                ForumDetailPartialChange.Load.Success(forumInfo),
            )
        }
        val forumStates = buildSafeUiStateFlow(
            intentFlow = MutableSharedFlow(),
            initialState = ForumDetailUiState(),
            partialChangeProducer = forumProducer,
            onPartialChange = {},
            tag = "ForumDetailFlowTest",
        ).toList()

        val failedForum = forumStates.first { it.error != null }
        assertFalse(failedForum.isLoading)
        assertEquals("server 500", failedForum.error?.item?.message)
        val recoveredForum = forumStates.last()
        assertFalse(recoveredForum.isLoading)
        assertNull(recoveredForum.error)
        assertNotNull(recoveredForum.forumInfo)
        assertEquals("android", recoveredForum.forumInfo?.item?.forum_name)

        // HotTopicDetail: LoadMore failure followed by Refresh.Start clears stale errors
        val topicStates = buildSafeUiStateFlow(
            intentFlow = MutableSharedFlow(),
            initialState = HotTopicDetailUiState(),
            partialChangeProducer = object :
                PartialChangeProducer<UiIntent, HotTopicDetailPartialChange, HotTopicDetailUiState> {
                override fun toPartialChangeFlow(intentFlow: Flow<UiIntent>): Flow<HotTopicDetailPartialChange> =
                    flowOf(
                        HotTopicDetailPartialChange.Refresh.Success(
                            topicInfo = TopicInfoBean(topicId = "1", topicName = "Topic"),
                            relateForums = listOf(RelateForumBean(forumId = 1L, forumName = "f1")),
                            threads = listOf(
                                ThreadBean(
                                    feedId = 1L,
                                    threadInfo = ThreadInfoBean(id = 1L, threadId = 11L, title = "t1"),
                                )
                            ),
                            hasMore = true,
                        ),
                        HotTopicDetailPartialChange.LoadMore.Failure(IOException("page 2 failed")),
                        HotTopicDetailPartialChange.Refresh.Start,
                    )
            },
            onPartialChange = {},
            tag = "HotTopicDetailFlowTest",
        ).toList()

        assertTrue(topicStates.any { it.isLoadMoreError })
        val restartedTopic = topicStates.last()
        assertTrue(restartedTopic.isRefreshing)
        assertFalse(restartedTopic.isLoadingMore)
        assertFalse(restartedTopic.isLoadMoreError)
        assertNull(restartedTopic.error)
    }
}
