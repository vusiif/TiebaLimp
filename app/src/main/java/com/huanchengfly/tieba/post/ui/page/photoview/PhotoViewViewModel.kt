package com.huanchengfly.tieba.post.ui.page.photoview

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.PicPageBean
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.models.LoadPicPageData
import com.huanchengfly.tieba.post.models.PhotoViewData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart

class PhotoViewViewModel :
    BaseViewModel<PhotoViewUiIntent, PhotoViewPartialChange, PhotoViewUiState, PhotoViewUiEvent>() {
    override fun createInitialState(): PhotoViewUiState  = PhotoViewUiState()

    override fun createPartialChangeProducer(): PartialChangeProducer<PhotoViewUiIntent, PhotoViewPartialChange, PhotoViewUiState> = PhotoViewPartialChangeProducer

    private object PhotoViewPartialChangeProducer : PartialChangeProducer<PhotoViewUiIntent, PhotoViewPartialChange, PhotoViewUiState> {
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun toPartialChangeFlow(intentFlow: Flow<PhotoViewUiIntent>): Flow<PhotoViewPartialChange> =
            merge(
                intentFlow.filterIsInstance<PhotoViewUiIntent.Init>()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<PhotoViewUiIntent.LoadPrev>()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<PhotoViewUiIntent.LoadMore>()
                    .flatMapConcat { it.producePartialChange() },
            )

        private fun List<PicPageBean.PicBean>.toPhotoViewItems(): List<PhotoViewItem> =
            map {
                PhotoViewItem(
                    picId = it.img.original.id,
                    originUrl = it.img.original.originalSrc,
                    url = if (it.showOriginalBtn) it.img.original.bigCdnSrc else null,
                    overallIndex = it.overAllIndex.toInt(),
                    postId = it.postId?.toLongOrNull()
                )
            }

        private fun PhotoViewUiIntent.LoadPrev.producePartialChange(): Flow<PhotoViewPartialChange.LoadPrev> =
            TiebaApi.getInstance()
                .picPageFlow(
                    forumId = data.forumId.toString(),
                    forumName = data.forumName,
                    threadId = data.threadId.toString(),
                    seeLz = data.seeLz,
                    picId = picId,
                    picIndex = overallIndex.toString(),
                    objType = data.objType,
                    prev = true
                )
                .map<PicPageBean, PhotoViewPartialChange.LoadPrev> { picPageBean ->
                    val items = picPageBean.picList.toPhotoViewItems()
                    val firstIndex = items.firstOrNull()?.overallIndex ?: 1
                    val hasPrev = items.isNotEmpty() && firstIndex > 1
                    PhotoViewPartialChange.LoadPrev.Success(
                        hasPrev = hasPrev,
                        currentPicId = picId,
                        items = items
                    )
                }
                .onStart { emit(PhotoViewPartialChange.LoadPrev.Start) }
                .catch {
                    emit(PhotoViewPartialChange.LoadPrev.Failure(it))
                }

        private fun PhotoViewUiIntent.LoadMore.producePartialChange(): Flow<PhotoViewPartialChange.LoadMore> =
            TiebaApi.getInstance()
                .picPageFlow(
                    forumId = data.forumId.toString(),
                    forumName = data.forumName,
                    threadId = data.threadId.toString(),
                    seeLz = data.seeLz,
                    picId = picId,
                    picIndex = overallIndex.toString(),
                    objType = data.objType,
                    prev = false
                )
                .map<PicPageBean, PhotoViewPartialChange.LoadMore> { picPageBean ->
                    val items = picPageBean.picList.toPhotoViewItems()
                    val picAmount = picPageBean.picAmount.toIntOrNull() ?: 0
                    val lastIndex = items.lastOrNull()?.overallIndex ?: 0
                    val hasNext = items.isNotEmpty() && lastIndex < picAmount
                    PhotoViewPartialChange.LoadMore.Success(
                        hasNext = hasNext,
                        items = items
                    )
                }
                .onStart { emit(PhotoViewPartialChange.LoadMore.Start) }
                .catch {
                    emit(PhotoViewPartialChange.LoadMore.Failure(it))
                }

        private fun PhotoViewUiIntent.Init.producePartialChange(): Flow<PhotoViewPartialChange.Init> {
            val flow = if (data.data == null) {
                flowOf(
                    PhotoViewPartialChange.Init.Success(
                        items = data.picItems.mapIndexed { index, item ->
                            PhotoViewItem(
                                picId = item.picId,
                                originUrl = item.originUrl,
                                url = if (item.showOriginBtn) item.url else null,
                                overallIndex = index + 1,
                                postId = item.postId
                            )
                        },
                        hasNext = false,
                        hasPrev = false,
                        totalAmount = data.picItems.size,
                        initialIndex = data.index,
                        loadPicPageData = null
                    )
                )
            } else {
                TiebaApi.getInstance()
                    .picPageFlow(
                        forumId = data.data.forumId.toString(),
                        forumName = data.data.forumName,
                        threadId = data.data.threadId.toString(),
                        seeLz = data.data.seeLz,
                        picId = data.data.picId,
                        picIndex = data.data.picIndex.toString(),
                        objType = data.data.objType,
                        prev = false
                    )
                    .map<PicPageBean, PhotoViewPartialChange.Init> { picPageBean ->
                        val picAmount = picPageBean.picAmount.toIntOrNull() ?: 0
                        val fetchedItems = picPageBean.picList.toPhotoViewItems()
                        val firstItemIndex = fetchedItems.firstOrNull()?.overallIndex ?: data.data.picIndex
                        val endExclusive = (data.data.picIndex - 1).coerceIn(0, data.picItems.size)
                        val localItems =
                            if (endExclusive == 0) emptyList() else data.picItems.subList(
                                0,
                                endExclusive
                            ).mapIndexed { index, item ->
                                PhotoViewItem(
                                    picId = item.picId,
                                    originUrl = item.originUrl,
                                    url = if (item.showOriginBtn) item.url else null,
                                    overallIndex = firstItemIndex - (endExclusive - index),
                                    postId = item.postId
                                )
                            }
                        val items = localItems + fetchedItems
                        val lastOverallIndex = items.lastOrNull()?.overallIndex ?: 0
                        val firstOverallIndex = items.firstOrNull()?.overallIndex ?: 1
                        val hasNext = items.isNotEmpty() && lastOverallIndex < picAmount
                        val hasPrev = items.isNotEmpty() && firstOverallIndex > 1
                        val initialIndex =
                            items.indexOfFirst { it.picId == data.data.picId }
                                .takeIf { it != -1 }
                                ?: (data.data.picIndex - 1).coerceIn(0, (items.size - 1).coerceAtLeast(0))
                        PhotoViewPartialChange.Init.Success(
                            hasPrev = hasPrev,
                            hasNext = hasNext,
                            totalAmount = picAmount,
                            items = items,
                            initialIndex = initialIndex,
                            loadPicPageData = data.data
                        )
                    }
                    .catch {
                        emit(PhotoViewPartialChange.Init.Failure(data, it))
                    }
            }
            return flow
        }
    }
}

sealed interface PhotoViewUiIntent : UiIntent {
    data class Init(val data: PhotoViewData) : PhotoViewUiIntent

    data class LoadMore(
        val picId: String,
        val overallIndex: Int,
        val data: LoadPicPageData
    ) : PhotoViewUiIntent

    data class LoadPrev(
        val picId: String,
        val overallIndex: Int,
        val data: LoadPicPageData
    ) : PhotoViewUiIntent
}

sealed interface PhotoViewPartialChange : PartialChange<PhotoViewUiState> {
    sealed class Init : PhotoViewPartialChange {
        override fun reduce(oldState: PhotoViewUiState): PhotoViewUiState =
            when (this) {
                is Success -> oldState.copy(
                    data = items.toImmutableList(),
                    hasNext = hasNext,
                    hasPrev = hasPrev,
                    totalAmount = totalAmount,
                    initialIndex = initialIndex,
                    loadPicPageData = loadPicPageData,
                    isLoading = false
                )

                is Failure -> {
                    oldState.copy(
                        data = data.picItems.mapIndexed { index, item ->
                            PhotoViewItem(
                                picId = item.picId,
                                originUrl = item.originUrl,
                                url = if (item.showOriginBtn) item.url else null,
                                overallIndex = index + 1
                            )
                        }.toImmutableList(),
                        hasNext = false,
                        hasPrev = false,
                        totalAmount = data.picItems.size,
                        initialIndex = data.index,
                        isLoading = false,
                    )
                }
            }

        data class Success(
            val items: List<PhotoViewItem>,
            val hasNext: Boolean,
            val hasPrev: Boolean,
            val totalAmount: Int,
            val initialIndex: Int,
            val loadPicPageData: LoadPicPageData?,
        ) : Init()

        data class Failure(
            val data: PhotoViewData,
            val error: Throwable
        ) : Init()
    }

    sealed class LoadPrev : PhotoViewPartialChange {
        override fun reduce(oldState: PhotoViewUiState): PhotoViewUiState =
            when (this) {
                Start -> oldState.copy(isLoading = true)

                is Success -> {
                    val existingKeys = HashSet<Pair<String, Long?>>(oldState.data.size)
                    for (existing in oldState.data) {
                        existingKeys.add(existing.picId to existing.postId)
                    }
                    val newPrefix = items.filter { existingKeys.add(it.picId to it.postId) }
                    val merged = (newPrefix + oldState.data).toImmutableList()
                    val newIndex = merged.indexOfFirst { it.picId == currentPicId }
                        .takeIf { it >= 0 } ?: 0
                    oldState.copy(
                        data = merged,
                        hasPrev = hasPrev,
                        isLoading = false,
                        initialIndex = newIndex,
                        prependCount = newPrefix.size,
                        prependVersion = if (newPrefix.isNotEmpty()) oldState.prependVersion + 1 else oldState.prependVersion,
                    )
                }

                is Failure -> oldState.copy(isLoading = false)
            }

        data object Start : LoadPrev()

        data class Success(
            val items: List<PhotoViewItem>,
            val currentPicId: String,
            val hasPrev: Boolean,
        ) : LoadPrev()

        data class Failure(
            val error: Throwable
        ) : LoadPrev()
    }

    sealed class LoadMore : PhotoViewPartialChange {
        override fun reduce(oldState: PhotoViewUiState): PhotoViewUiState =
            when (this) {
                Start -> oldState.copy(isLoading = true)

                is Success -> {
                    val existingKeys = HashSet<Pair<String, Long?>>(oldState.data.size)
                    for (existing in oldState.data) {
                        existingKeys.add(existing.picId to existing.postId)
                    }
                    val newSuffix = items.filter { existingKeys.add(it.picId to it.postId) }
                    oldState.copy(
                        data = (oldState.data + newSuffix).toImmutableList(),
                        hasNext = hasNext,
                        isLoading = false
                    )
                }

                is Failure -> oldState.copy(isLoading = false)
            }

        data object Start : LoadMore()

        data class Success(
            val items: List<PhotoViewItem>,
            val hasNext: Boolean,
        ) : LoadMore()

        data class Failure(
            val error: Throwable
        ) : LoadMore()
    }
}

data class PhotoViewUiState(
    val isLoading: Boolean = false,
    val data: ImmutableList<PhotoViewItem> = persistentListOf(),
    val totalAmount: Int = 0,
    val hasNext: Boolean = false,
    val hasPrev: Boolean = false,
    val initialIndex: Int = 0,
    val loadPicPageData: LoadPicPageData? = null,
    val prependCount: Int = 0,
    val prependVersion: Int = 0,
) : UiState

sealed interface PhotoViewUiEvent : UiEvent

data class PhotoViewItem(
    val picId: String,
    val originUrl: String,
    val url: String?,
    val overallIndex: Int,
    val postId: Long? = null,
)