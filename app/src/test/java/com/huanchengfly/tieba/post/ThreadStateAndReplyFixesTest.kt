package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.models.protos.Anti
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.ui.page.forum.ForumPartialChange
import com.huanchengfly.tieba.post.ui.page.forum.ForumUiState
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPartialChange
import com.huanchengfly.tieba.post.ui.page.reply.ReplyUiState
import com.huanchengfly.tieba.post.ui.page.thread.PostItemData
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPartialChange
import com.huanchengfly.tieba.post.ui.page.thread.ThreadUiState
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ThreadStateAndReplyFixesTest {

    private fun postItem(id: Long, floor: Int): PostItemData = PostItemData(
        post = wrapImmutable(Post(id = id, floor = floor)),
        blocked = false,
        contentRenders = persistentListOf(),
        subPosts = persistentListOf(),
    )

    @Test
    fun forumLoadSuccessClearsIsLoadingAndError() {
        val initial = ForumUiState(isLoading = true, isError = true)
        val forum = ForumInfo(id = 42L, name = "kotlin")

        val next = ForumPartialChange.Load.Success(forum = forum, tbs = "tbs_123").reduce(initial)

        assertFalse(next.isLoading)
        assertFalse(next.isError)
        assertEquals(42L, next.forum?.get { id })
        assertEquals("tbs_123", next.tbs)
    }

    @Test
    fun deletePostSuccessWithMissingPostIdDoesNotCrashOrMutateList() {
        val p1 = postItem(id = 101L, floor = 2)
        val p2 = postItem(id = 102L, floor = 3)
        val initial = ThreadUiState(data = persistentListOf(p1, p2))

        val unchanged = ThreadPartialChange.DeletePost.Success(postId = 999L).reduce(initial)
        assertEquals(listOf(101L, 102L), unchanged.data.map { it.id })

        val deleted = ThreadPartialChange.DeletePost.Success(postId = 101L).reduce(initial)
        assertEquals(listOf(102L), deleted.data.map { it.id })
    }

    @Test
    fun loadFirstPageAndLoadDeduplicatePostIdsAndClearLoadingMore() {
        val dupA1 = postItem(id = 201L, floor = 2)
        val dupA2 = postItem(id = 201L, floor = 2)
        val uniqueB = postItem(id = 202L, floor = 3)
        val zeroA = postItem(id = 0L, floor = 4)
        val zeroB = postItem(id = 0L, floor = 5)
        val initial = ThreadUiState(isRefreshing = true, isLoadingMore = true, isLoadMoreError = true)

        val firstPageState = ThreadPartialChange.LoadFirstPage.Success(
            title = "Title",
            author = User(id = 1L),
            data = listOf(dupA1, dupA2, uniqueB, zeroA, zeroB),
            threadInfo = ThreadInfo(id = 10L),
            currentPage = 1,
            totalPage = 2,
            hasMore = true,
            nextPagePostId = 202L,
            hasPrevious = false,
            firstPostContentRenders = emptyList(),
            postId = 0L,
            seeLz = false,
            sortType = 0,
        ).reduce(initial)

        assertEquals(listOf(201L, 202L, 0L), firstPageState.data.map { it.id })
        assertFalse(firstPageState.isRefreshing)
        assertFalse(firstPageState.isLoadingMore)
        assertFalse(firstPageState.isLoadMoreError)

        val loadState = ThreadPartialChange.Load.Success(
            title = "Title",
            author = User(id = 1L),
            user = User(id = 2L),
            firstPost = null,
            data = listOf(dupA1, uniqueB, dupA2),
            threadInfo = ThreadInfo(id = 10L),
            forum = SimpleForum(id = 5L, name = "test"),
            anti = Anti(tbs = "tbs"),
            currentPage = 1,
            totalPage = 2,
            hasMore = true,
            nextPagePostId = 202L,
            hasPrevious = false,
            firstPostContentRenders = null,
        ).reduce(initial)

        assertEquals(listOf(201L, 202L), loadState.data.map { it.id })
        assertFalse(loadState.isLoadingMore)
    }

    @Test
    fun loadPreviousLoadMoreAndLoadLatestPostsDeduplicateAcrossExistingAndIncoming() {
        val existing3 = postItem(id = 303L, floor = 4)
        val existing4 = postItem(id = 304L, floor = 5)
        val initial = ThreadUiState(data = persistentListOf(existing3, existing4))

        val afterPrev = ThreadPartialChange.LoadPrevious.Success(
            author = User(id = 1L),
            data = listOf(
                postItem(id = 301L, floor = 2),
                postItem(id = 301L, floor = 2),
                postItem(id = 302L, floor = 3),
                postItem(id = 303L, floor = 4),
            ),
            threadInfo = ThreadInfo(id = 10L),
            currentPage = 1,
            totalPage = 3,
            hasPrevious = false,
        ).reduce(initial)

        assertEquals(listOf(301L, 302L, 303L, 304L), afterPrev.data.map { it.id })

        val afterMore = ThreadPartialChange.LoadMore.Success(
            author = User(id = 1L),
            data = listOf(
                postItem(id = 304L, floor = 5),
                postItem(id = 305L, floor = 6),
                postItem(id = 305L, floor = 6),
            ),
            threadInfo = ThreadInfo(id = 10L),
            currentPage = 2,
            totalPage = 3,
            hasMore = true,
            nextPagePostId = 305L,
        ).reduce(afterPrev)

        assertEquals(listOf(301L, 302L, 303L, 304L, 305L), afterMore.data.map { it.id })

        val afterLatest = ThreadPartialChange.LoadLatestPosts.Success(
            author = User(id = 1L),
            data = listOf(
                postItem(id = 305L, floor = 6),
                postItem(id = 306L, floor = 7),
                postItem(id = 306L, floor = 7),
            ),
            threadInfo = ThreadInfo(id = 10L),
            currentPage = 3,
            totalPage = 3,
            hasMore = false,
            nextPagePostId = 306L,
        ).reduce(afterMore)

        assertEquals(listOf(301L, 302L, 303L, 304L, 305L, 306L), afterLatest.data.map { it.id })
    }

    @Test
    fun removeImageRemovesExactIndexWithDuplicatesAndIgnoresOutOfBounds() {
        val initial = ReplyUiState(
            selectedImageList = persistentListOf(
                "content://media/1",
                "content://media/2",
                "content://media/1",
            )
        )

        val removedLastDuplicate = ReplyPartialChange.RemoveImage(imageIndex = 2).reduce(initial)
        assertEquals(
            listOf("content://media/1", "content://media/2"),
            removedLastDuplicate.selectedImageList
        )

        val negativeIndex = ReplyPartialChange.RemoveImage(imageIndex = -1).reduce(initial)
        assertEquals(initial.selectedImageList, negativeIndex.selectedImageList)

        val tooLargeIndex = ReplyPartialChange.RemoveImage(imageIndex = 3).reduce(initial)
        assertEquals(initial.selectedImageList, tooLargeIndex.selectedImageList)

        val emptyState = ReplyUiState(selectedImageList = persistentListOf())
        val emptyRemove = ReplyPartialChange.RemoveImage(imageIndex = 0).reduce(emptyState)
        assertEquals(emptyList<String>(), emptyRemove.selectedImageList)
    }
}
