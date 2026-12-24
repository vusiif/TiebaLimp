package com.huanchengfly.tieba.post.ui.page.hottopic.detail

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.RelateForumBean
import com.huanchengfly.tieba.post.api.models.ThreadBean
import com.huanchengfly.tieba.post.api.models.TopicDetailBean
import com.huanchengfly.tieba.post.api.models.TopicInfoBean
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.arch.wrapImmutable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TOPIC_DETAIL_PAGE_SIZE = 10

private fun List<ThreadBean>.distinctByEffectiveThreadId(): ImmutableList<ThreadBean> =
    distinctBy { it.effectiveThreadId.takeIf { id -> id != 0L } ?: it.feedId }.toImmutableList()

@Stable
@HiltViewModel
class HotTopicDetailViewModel @Inject constructor() :
    BaseViewModel<HotTopicDetailUiIntent, HotTopicDetailPartialChange, HotTopicDetailUiState, UiEvent>() {
    override fun createInitialState(): HotTopicDetailUiState = HotTopicDetailUiState()

    override fun createPartialChangeProducer(): PartialChangeProducer<HotTopicDetailUiIntent, HotTopicDetailPartialChange, HotTopicDetailUiState> =
        HotTopicDetailPartialChangeProducer()

    private class HotTopicDetailPartialChangeProducer :
        PartialChangeProducer<HotTopicDetailUiIntent, HotTopicDetailPartialChange, HotTopicDetailUiState> {
        private val paginationEpoch = MutableStateFlow(0L)

        private fun <T> Flow<T>.cancelWhenEpochChanges(
            epochFlow: StateFlow<Long>,
            expectedEpoch: Long,
        ): Flow<T> = channelFlow {
            if (epochFlow.value != expectedEpoch) return@channelFlow
            val collectorJob = launch {
                collect { value ->
                    if (epochFlow.value == expectedEpoch) {
                        send(value)
                    }
                }
            }
            val watcherJob = launch {
                epochFlow.first { it != expectedEpoch }
                collectorJob.cancel()
            }
            collectorJob.join()
            watcherJob.cancel()
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun toPartialChangeFlow(intentFlow: Flow<HotTopicDetailUiIntent>): Flow<HotTopicDetailPartialChange> =
            merge(
                intentFlow.filterIsInstance<HotTopicDetailUiIntent.Refresh>()
                    .flatMapLatest { intent ->
                        val epoch = paginationEpoch.updateAndGet { it + 1 }
                        intent.producePartialChange().cancelWhenEpochChanges(paginationEpoch, epoch)
                    },
                intentFlow.filterIsInstance<HotTopicDetailUiIntent.LoadMore>()
                    .flatMapLatest { intent ->
                        val epoch = paginationEpoch.value
                        intent.producePartialChange().cancelWhenEpochChanges(paginationEpoch, epoch)
                    }
            )

        private fun TopicDetailBean.requireValidData() = run {
            if (errorCode != 0) {
                throw TiebaApiException(CommonResponse(errorCode = errorCode, errorMsg = errorMsg))
            }
            data ?: throw IllegalStateException(errorMsg.ifBlank { "topicDetail data is null" })
        }

        private fun HotTopicDetailUiIntent.Refresh.producePartialChange(): Flow<HotTopicDetailPartialChange.Refresh> =
            TiebaApi.getInstance()
                .topicDetailFlow(
                    topicId = topicId,
                    topicName = topicName,
                    page = 1,
                    pageSize = TOPIC_DETAIL_PAGE_SIZE,
                    offset = 0,
                )
                .map<TopicDetailBean, HotTopicDetailPartialChange.Refresh> { bean ->
                    val detail = bean.requireValidData()
                    HotTopicDetailPartialChange.Refresh.Success(
                        topicInfo = detail.topicInfo,
                        relateForums = detail.relateForum,
                        threads = detail.relateThread.threadList,
                        hasMore = detail.hasMore,
                    )
                }
                .onStart { emit(HotTopicDetailPartialChange.Refresh.Start) }
                .catch { emit(HotTopicDetailPartialChange.Refresh.Failure(it)) }

        private fun HotTopicDetailUiIntent.LoadMore.producePartialChange(): Flow<HotTopicDetailPartialChange.LoadMore> =
            TiebaApi.getInstance()
                .topicDetailFlow(
                    topicId = topicId,
                    topicName = topicName,
                    page = page,
                    pageSize = TOPIC_DETAIL_PAGE_SIZE,
                    offset = offset,
                )
                .map<TopicDetailBean, HotTopicDetailPartialChange.LoadMore> { bean ->
                    val detail = bean.requireValidData()
                    HotTopicDetailPartialChange.LoadMore.Success(
                        threads = detail.relateThread.threadList,
                        hasMore = detail.hasMore,
                        page = page,
                    )
                }
                .onStart { emit(HotTopicDetailPartialChange.LoadMore.Start) }
                .catch { emit(HotTopicDetailPartialChange.LoadMore.Failure(it)) }
    }
}

sealed interface HotTopicDetailUiIntent : UiIntent {
    data class Refresh(
        val topicId: Long,
        val topicName: String,
    ) : HotTopicDetailUiIntent

    data class LoadMore(
        val topicId: Long,
        val topicName: String,
        val page: Int,
        val offset: Int,
    ) : HotTopicDetailUiIntent
}

sealed interface HotTopicDetailPartialChange : PartialChange<HotTopicDetailUiState> {
    sealed class Refresh : HotTopicDetailPartialChange {
        override fun reduce(oldState: HotTopicDetailUiState): HotTopicDetailUiState = when (this) {
            Start -> oldState.copy(
                isRefreshing = true,
                isLoadingMore = false,
                isLoadMoreError = false,
                error = null,
            )

            is Success -> oldState.copy(
                isRefreshing = false,
                isLoadingMore = false,
                isLoadMoreError = false,
                error = null,
                topicInfo = topicInfo,
                relateForums = relateForums.distinctBy { it.forumId }.toImmutableList(),
                threads = threads.distinctByEffectiveThreadId(),
                hasMore = hasMore,
                currentPage = 1,
            )

            is Failure -> oldState.copy(
                isRefreshing = false,
                isLoadingMore = false,
                error = error.wrapImmutable(),
            )
        }

        data object Start : Refresh()

        data class Success(
            val topicInfo: TopicInfoBean,
            val relateForums: List<RelateForumBean>,
            val threads: List<ThreadBean>,
            val hasMore: Boolean,
        ) : Refresh()

        data class Failure(
            val error: Throwable,
        ) : Refresh()
    }

    sealed class LoadMore : HotTopicDetailPartialChange {
        override fun reduce(oldState: HotTopicDetailUiState): HotTopicDetailUiState = when (this) {
            Start -> oldState.copy(
                isLoadingMore = true,
                isLoadMoreError = false,
            )

            is Success -> oldState.copy(
                isLoadingMore = false,
                isLoadMoreError = false,
                threads = (oldState.threads + threads).distinctByEffectiveThreadId(),
                hasMore = hasMore,
                currentPage = page,
            )

            is Failure -> oldState.copy(
                isLoadingMore = false,
                isLoadMoreError = true,
            )
        }

        data object Start : LoadMore()

        data class Success(
            val threads: List<ThreadBean>,
            val hasMore: Boolean,
            val page: Int,
        ) : LoadMore()

        data class Failure(
            val error: Throwable,
        ) : LoadMore()
    }
}

@Immutable
data class HotTopicDetailUiState(
    val isRefreshing: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isLoadMoreError: Boolean = false,
    val error: ImmutableHolder<Throwable>? = null,
    val topicInfo: TopicInfoBean? = null,
    val relateForums: ImmutableList<RelateForumBean> = persistentListOf(),
    val threads: ImmutableList<ThreadBean> = persistentListOf(),
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
) : UiState
