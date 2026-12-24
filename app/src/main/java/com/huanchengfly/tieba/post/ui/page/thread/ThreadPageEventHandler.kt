package com.huanchengfly.tieba.post.ui.page.thread

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.ScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.onEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private suspend fun LazyListState.awaitTotalItemsCount(): Int {
    val currentCount = layoutInfo.totalItemsCount
    if (currentCount > 1) return currentCount
    return withTimeoutOrNull(1500L) {
        snapshotFlow { layoutInfo.totalItemsCount }
            .first { it > 1 }
    } ?: layoutInfo.totalItemsCount
}

/**
 * Handles UI events and global events for ThreadPage.
 */
@Composable
fun ThreadPageEventHandler(
    viewModel: ThreadViewModel,
    lazyListState: LazyListState,
    scaffoldState: ScaffoldState,
    threadId: Long,
    curForumId: Long?,
    curSortType: Int,
    data: List<PostItemData>,
    waitLoadSuccessAndScrollToFirstReply: Boolean,
    onClearWaitLoadSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current

    viewModel.onEvent<ThreadUiEvent.ScrollToFirstReply> {
        if (lazyListState.awaitTotalItemsCount() > 1) {
            lazyListState.animateScrollToItem(1)
        }
    }
    viewModel.onEvent<ThreadUiEvent.ScrollToLatestReply> {
        val totalItems = lazyListState.awaitTotalItemsCount()
        if (totalItems > 0) {
            val targetIndex = if (curSortType != ThreadSortType.SORT_TYPE_DESC) {
                (2 + data.size).coerceIn(0, totalItems - 1)
            } else {
                1.coerceIn(0, totalItems - 1)
            }
            lazyListState.animateScrollToItem(targetIndex)
        }
    }
    viewModel.onEvent<ThreadUiEvent.LoadSuccess> {
        if (it.page > 1 || waitLoadSuccessAndScrollToFirstReply) {
            onClearWaitLoadSuccess()
            if (lazyListState.awaitTotalItemsCount() > 1) {
                lazyListState.animateScrollToItem(1)
            }
        }
    }
    viewModel.onEvent<ThreadUiEvent.AddFavoriteSuccess> {
        scaffoldState.snackbarHostState.showSnackbar(
            resources.getString(R.string.message_add_favorite_success, it.floor)
        )
    }
    viewModel.onEvent<ThreadUiEvent.RemoveFavoriteSuccess> {
        scaffoldState.snackbarHostState.showSnackbar(
            resources.getString(R.string.message_remove_favorite_success)
        )
    }

    onGlobalEvent<GlobalEvent.ReplySuccess>(
        filter = { it.threadId == threadId }
    ) { event ->
        viewModel.send(
            ThreadUiIntent.LoadMyLatestReply(
                threadId = threadId,
                postId = event.newPostId,
                forumId = curForumId,
                isDesc = curSortType == ThreadSortType.SORT_TYPE_DESC,
                curLatestPostFloor = if (curSortType == ThreadSortType.SORT_TYPE_DESC) {
                    data.firstOrNull()?.post?.get { floor } ?: 1
                } else {
                    data.lastOrNull()?.post?.get { floor } ?: 1
                },
                curPostIds = data.map { it.post.get { id } },
            )
        )
    }
}
