package com.huanchengfly.tieba.post.ui.page.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.models.ThreadHistoryInfoBean
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.toJson
import com.huanchengfly.tieba.post.utils.HistoryUtil
import com.huanchengfly.tieba.post.utils.StringUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

@Stable
class ThreadReadingProgressState {
    var readingProgress by mutableStateOf<ThreadHistoryInfoBean?>(null)
    var showResumePill by mutableStateOf(false)

    fun dismiss() {
        showResumePill = false
    }
}

@Composable
fun rememberThreadReadingProgress(
    threadId: Long,
    postId: Long,
    currentFloor: Int,
): ThreadReadingProgressState {
    val state = remember(threadId) { ThreadReadingProgressState() }

    LaunchedEffect(threadId, postId) {
        if (postId == 0L) {
            val progress = withContext(Dispatchers.IO) {
                runCatching { HistoryUtil.getThreadProgress(threadId) }.getOrNull()
            }
            val floor = progress?.floor?.toIntOrNull() ?: 0
            val pid = progress?.pid?.toLongOrNull() ?: 0L
            if (floor > 1 && pid > 0L) {
                state.readingProgress = progress
                state.showResumePill = true
            }
        }
    }

    LaunchedEffect(state.showResumePill) {
        if (state.showResumePill) {
            delay(8000)
            state.showResumePill = false
        }
    }

    LaunchedEffect(currentFloor, state.showResumePill) {
        if (state.showResumePill) {
            val targetFloor = state.readingProgress?.floor?.toIntOrNull() ?: 0
            if (currentFloor > 5 || (targetFloor > 0 && currentFloor >= targetFloor)) {
                state.showResumePill = false
            }
        }
    }

    return state
}

private fun buildThreadHistory(
    threadId: Long,
    threadTitle: String,
    author: ImmutableHolder<User>?,
    forumName: String?,
    currentFloor: Int?,
    lastVisibilityPostId: Long,
    isSeeLz: Boolean,
): History = History(
    title = threadTitle,
    data = threadId.toString(),
    type = HistoryUtil.TYPE_THREAD,
    extras = ThreadHistoryInfoBean(
        isSeeLz = isSeeLz,
        pid = lastVisibilityPostId.toString(),
        forumName = forumName,
        floor = currentFloor?.toString()
    ).toJson(),
    avatar = StringUtil.getAvatarUrl(author?.get { portrait }),
    username = author?.get { nameShow }
)

@Composable
fun ThreadReadingHistoryTracker(
    threadId: Long,
    threadTitle: String,
    author: ImmutableHolder<User>?,
    forumName: String?,
    currentFloor: Int?,
    lastVisibilityPostId: Long,
    isSeeLz: Boolean,
) {
    val visitCountClaimed = remember(threadId) { AtomicBoolean(false) }

    val latestThreadTitle by rememberUpdatedState(threadTitle)
    val latestAuthor by rememberUpdatedState(author)
    val latestForumName by rememberUpdatedState(forumName)
    val latestCurrentFloor by rememberUpdatedState(currentFloor)
    val latestPostId by rememberUpdatedState(lastVisibilityPostId)
    val latestIsSeeLz by rememberUpdatedState(isSeeLz)

    LaunchedEffect(threadId, threadTitle, author, forumName, currentFloor, lastVisibilityPostId, isSeeLz) {
        if (threadTitle.isBlank()) return@LaunchedEffect

        if (visitCountClaimed.get()) {
            delay(600)
        }

        val shouldIncrementCount = visitCountClaimed.compareAndSet(false, true)
        withContext(Dispatchers.IO + NonCancellable) {
            val saved = runCatching {
                HistoryUtil.saveHistory(
                    buildThreadHistory(
                        threadId = threadId,
                        threadTitle = threadTitle,
                        author = author,
                        forumName = forumName,
                        currentFloor = currentFloor,
                        lastVisibilityPostId = lastVisibilityPostId,
                        isSeeLz = isSeeLz,
                    ),
                    async = false,
                    incrementCount = shouldIncrementCount
                )
            }.isSuccess
            if (!saved && shouldIncrementCount) {
                visitCountClaimed.set(false)
            }
        }
    }

    DisposableEffect(threadId) {
        onDispose {
            if (latestThreadTitle.isNotBlank()) {
                val shouldIncrementCount = visitCountClaimed.compareAndSet(false, true)
                runCatching {
                    HistoryUtil.saveHistory(
                        buildThreadHistory(
                            threadId = threadId,
                            threadTitle = latestThreadTitle,
                            author = latestAuthor,
                            forumName = latestForumName,
                            currentFloor = latestCurrentFloor,
                            lastVisibilityPostId = latestPostId,
                            isSeeLz = latestIsSeeLz,
                        ),
                        async = true,
                        incrementCount = shouldIncrementCount
                    )
                }
            }
        }
    }
}
