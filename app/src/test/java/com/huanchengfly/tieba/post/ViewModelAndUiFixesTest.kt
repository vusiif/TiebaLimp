package com.huanchengfly.tieba.post

import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.api.models.SearchThreadBean
import com.huanchengfly.tieba.post.api.models.ThreadStoreBean
import com.huanchengfly.tieba.post.api.models.protos.Agree
import com.huanchengfly.tieba.post.api.models.protos.Anti
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import com.huanchengfly.tieba.post.api.models.protos.topicList.NewTopicList
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.ui.page.forum.ForumPartialChange
import com.huanchengfly.tieba.post.ui.page.forum.ForumUiState
import com.huanchengfly.tieba.post.ui.page.history.list.HistoryListPartialChange
import com.huanchengfly.tieba.post.ui.page.history.list.HistoryListUiState
import com.huanchengfly.tieba.post.ui.page.hottopic.list.HotTopicListPartialChange
import com.huanchengfly.tieba.post.ui.page.hottopic.list.HotTopicListUiState
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewItem
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewPartialChange
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewUiState
import com.huanchengfly.tieba.post.ui.page.search.thread.SearchThreadPartialChange
import com.huanchengfly.tieba.post.ui.page.search.thread.SearchThreadUiState
import com.huanchengfly.tieba.post.ui.page.subposts.SubPostItemData
import com.huanchengfly.tieba.post.ui.page.subposts.SubPostsPartialChange
import com.huanchengfly.tieba.post.ui.page.subposts.SubPostsUiState
import com.huanchengfly.tieba.post.ui.page.thread.PostItemData
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPartialChange
import com.huanchengfly.tieba.post.ui.page.thread.ThreadSortType
import com.huanchengfly.tieba.post.ui.page.thread.ThreadUiState
import com.huanchengfly.tieba.post.ui.page.thread.computeThreadListBaseOffset
import com.huanchengfly.tieba.post.ui.page.threadstore.ThreadStorePartialChange
import com.huanchengfly.tieba.post.ui.page.threadstore.ThreadStoreUiState
import com.huanchengfly.tieba.post.ui.page.user.edit.EditProfileEvent
import com.huanchengfly.tieba.post.ui.page.user.edit.EditProfileIntent
import com.huanchengfly.tieba.post.ui.page.user.edit.EditProfilePartialChange
import com.huanchengfly.tieba.post.ui.page.user.edit.EditProfileState
import com.huanchengfly.tieba.post.ui.page.user.edit.EditProfileViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelAndUiFixesTest {

    private fun postItem(
        id: Long,
        floor: Int,
        agreeNum: Long = 10L,
        hasAgree: Int = 0,
    ): PostItemData = PostItemData(
        post = Post(
            id = id,
            floor = floor,
            agree = Agree(
                agreeNum = agreeNum,
                diffAgreeNum = agreeNum,
                hasAgree = hasAgree,
            ),
        ).wrapImmutable(),
        blocked = false,
        contentRenders = persistentListOf(),
        subPosts = persistentListOf(),
    )

    private fun subPostItem(id: Long): SubPostItemData = SubPostItemData(
        subPost = SubPostList(id = id).wrapImmutable(),
        subPostContentRenders = persistentListOf(),
        blocked = false,
    )

    private fun historyWithId(id: Long, title: String, timestamp: Long = 1_000L): History =
        History(title = title, data = "data_$id", type = 1, timestamp = timestamp).apply {
            val field = History::class.java.getDeclaredField("id")
            field.isAccessible = true
            field.setLong(this, id)
        }

    private fun threadStoreInfo(threadId: String, title: String = "title_$threadId") =
        ThreadStoreBean.ThreadStoreInfo(
            threadId = threadId,
            title = title,
            forumName = "test_forum",
            author = ThreadStoreBean.AuthorInfo(lzUid = "1", name = "author"),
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

    private fun searchThreadInfo(tid: String) = SearchThreadBean.ThreadInfoBean(
        tid = tid,
        pid = "pid_$tid",
        title = "title_$tid",
        content = "content_$tid",
        time = "1700000000",
        modifiedTime = 1700000000L,
        postNum = "10",
        likeNum = "5",
        shareNum = "1",
        forumId = "100",
        forumName = "test_forum",
        user = SearchThreadBean.UserInfoBean(
            userName = "user",
            showNickname = "User",
            userId = "1",
            portrait = null,
        ),
        type = 0,
        forumInfo = SearchThreadBean.ForumInfo(
            forumName = "test_forum",
            avatar = "",
        ),
    )

    // --- 1. ThreadJumpController base offset ---

    @Test
    fun computeThreadListBaseOffset_handlesAscAndDescModes() {
        assertEquals(2, computeThreadListBaseOffset(false, ThreadSortType.SORT_TYPE_ASC, 0))
        assertEquals(3, computeThreadListBaseOffset(true, ThreadSortType.SORT_TYPE_ASC, 3))
        assertEquals(2, computeThreadListBaseOffset(false, ThreadSortType.SORT_TYPE_DESC, 0))
        assertEquals(3, computeThreadListBaseOffset(true, ThreadSortType.SORT_TYPE_DESC, 0))
        assertEquals(7, computeThreadListBaseOffset(false, ThreadSortType.SORT_TYPE_DESC, 4))
        assertEquals(8, computeThreadListBaseOffset(true, ThreadSortType.SORT_TYPE_DESC, 4))
        assertEquals(3, computeThreadListBaseOffset(true, ThreadSortType.SORT_TYPE_HOT, 2))
    }

    // --- 2. ThreadPartialChange DeletePost & AgreePost consistency ---

    @Test
    fun threadPartialChange_deleteAndAgreeUpdateDataAndLatestPostsConsistently() {
        val initial = ThreadUiState(
            data = persistentListOf(postItem(id = 1L, floor = 2), postItem(id = 2L, floor = 3)),
            latestPosts = persistentListOf(postItem(id = 2L, floor = 3), postItem(id = 3L, floor = 4)),
        )

        val afterAgree = ThreadPartialChange.AgreePost.Start(postId = 2L, hasAgree = true).reduce(initial)
        assertEquals(1, afterAgree.data.first { it.id == 2L }.post.item.agree?.hasAgree)
        assertEquals(11L, afterAgree.data.first { it.id == 2L }.post.item.agree?.agreeNum)
        assertEquals(1, afterAgree.latestPosts.first { it.id == 2L }.post.item.agree?.hasAgree)
        assertEquals(11L, afterAgree.latestPosts.first { it.id == 2L }.post.item.agree?.agreeNum)
        assertEquals(0, afterAgree.data.first { it.id == 1L }.post.item.agree?.hasAgree)

        val afterAgreeRollback = ThreadPartialChange.AgreePost.Failure(
            postId = 2L,
            hasAgree = false,
            errorCode = -1,
            errorMessage = "failed",
        ).reduce(afterAgree)
        assertEquals(0, afterAgreeRollback.data.first { it.id == 2L }.post.item.agree?.hasAgree)
        assertEquals(10L, afterAgreeRollback.data.first { it.id == 2L }.post.item.agree?.agreeNum)
        assertEquals(0, afterAgreeRollback.latestPosts.first { it.id == 2L }.post.item.agree?.hasAgree)
        assertEquals(10L, afterAgreeRollback.latestPosts.first { it.id == 2L }.post.item.agree?.agreeNum)

        val afterDelete = ThreadPartialChange.DeletePost.Success(postId = 2L).reduce(afterAgreeRollback)
        assertEquals(listOf(1L), afterDelete.data.map { it.id })
        assertEquals(listOf(3L), afterDelete.latestPosts.map { it.id })

        val afterMissingDelete = ThreadPartialChange.DeletePost.Success(postId = 999L).reduce(afterDelete)
        assertEquals(listOf(1L), afterMissingDelete.data.map { it.id })
        assertEquals(listOf(3L), afterMissingDelete.latestPosts.map { it.id })
    }

    // --- 3. SubPostsPartialChange anti preservation & deduplication ---

    @Test
    fun subPostsPartialChange_loadPreservesAntiAndLoadMoreDeduplicates() {
        val loaded = SubPostsPartialChange.Load.Success(
            anti = Anti(tbs = "tbs_token_abc").wrapImmutable(),
            forum = SimpleForum(id = 10L, name = "forum").wrapImmutable(),
            thread = ThreadInfo(id = 20L).wrapImmutable(),
            post = Post(id = 30L).wrapImmutable(),
            postContentRenders = persistentListOf(),
            subPosts = persistentListOf(subPostItem(1L), subPostItem(2L), subPostItem(1L)),
            hasMore = true,
            currentPage = 1,
            totalPage = 2,
            totalCount = 3,
        ).reduce(SubPostsUiState())

        assertNotNull(loaded.anti)
        assertEquals("tbs_token_abc", loaded.anti?.item?.tbs)
        assertEquals(listOf(1L, 2L), loaded.subPosts.map { it.id })

        val afterLoadMore = SubPostsPartialChange.LoadMore.Success(
            subPosts = persistentListOf(subPostItem(2L), subPostItem(3L), subPostItem(3L)),
            hasMore = false,
            currentPage = 2,
            totalPage = 2,
            totalCount = 3,
        ).reduce(loaded)

        assertEquals(listOf(1L, 2L, 3L), afterLoadMore.subPosts.map { it.id })
        assertEquals("tbs_token_abc", afterLoadMore.anti?.item?.tbs)
        assertFalse(afterLoadMore.hasMore)
    }

    // --- 4. HistoryListPartialChange cross-section deduplication ---

    @Test
    fun historyListPartialChange_loadMoreDeduplicatesAcrossTodayAndBeforeAndReturnsImmutableList() {
        val initial = HistoryListUiState(
            todayHistoryData = persistentListOf(historyWithId(1L, "today_1")),
            beforeHistoryData = persistentListOf(historyWithId(2L, "before_2")),
        )

        val updated = HistoryListPartialChange.LoadMore.Success(
            todayHistoryData = listOf(
                historyWithId(1L, "today_1_dup"),
                historyWithId(3L, "today_3"),
            ),
            beforeHistoryData = listOf(
                historyWithId(2L, "before_2_dup"),
                historyWithId(3L, "before_3_cross_dup"),
                historyWithId(4L, "before_4"),
            ),
            hasMore = false,
            currentPage = 1,
        ).reduce(initial)

        assertTrue(updated.todayHistoryData is ImmutableList)
        assertTrue(updated.beforeHistoryData is ImmutableList)
        assertEquals(listOf(1L, 3L), updated.todayHistoryData.map { it.id })
        assertEquals(listOf(2L, 4L), updated.beforeHistoryData.map { it.id })
    }

    // --- 5. EditProfilePartialChange & dispatchEvent ---

    @Test
    fun editProfilePartialChange_initPreservesBirthdayShowStatusAndSubmittingPreservesNickName() {
        val stateTrue = EditProfilePartialChange.Init.Success(
            Account(
                uid = "100",
                name = "alice",
                nameShow = "Alice",
                sex = "2",
                birthdayShowStatus = "1",
                birthdayTime = "1700000000",
                tbAge = "3",
                intro = "hello",
            )
        ).reduce(EditProfileState())
        assertTrue(stateTrue.birthdayShowStatus)
        assertEquals(1700000000L * 1000L, stateTrue.birthdayTime)
        assertEquals("Alice", stateTrue.nickName)
        assertEquals(2, stateTrue.sex)
        assertFalse(stateTrue.isLoading)

        val stateBoolTrue = EditProfilePartialChange.Init.Success(
            Account(uid = "100", name = "alice", birthdayShowStatus = "true")
        ).reduce(EditProfileState())
        assertTrue(stateBoolTrue.birthdayShowStatus)

        val stateFalse = EditProfilePartialChange.Init.Success(
            Account(uid = "100", name = "alice", birthdayShowStatus = "0")
        ).reduce(EditProfileState())
        assertFalse(stateFalse.birthdayShowStatus)

        val submitting = EditProfilePartialChange.Submit.Submitting(
            sex = 1,
            birthdayTime = 1600000000_000L,
            birthdayShowStatus = false,
            intro = "new intro",
            nickName = "NewNick",
        ).reduce(stateTrue)
        assertTrue(submitting.isSubmitting)
        assertEquals("NewNick", submitting.nickName)
        assertEquals("new intro", submitting.intro)
        assertFalse(submitting.birthdayShowStatus)
    }

    @Test
    fun editProfileDispatchEvent_setsChangedFlagCorrectlyForSuccessAndNoChange() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val vm = EditProfileViewModel()
        try {
            val dispatch = EditProfileViewModel::class.java.getDeclaredMethod(
                "dispatchEvent",
                EditProfilePartialChange::class.java,
            ).apply { isAccessible = true }

            val successEvent = dispatch.invoke(
                vm,
                EditProfilePartialChange.Submit.Success,
            ) as EditProfileEvent.Submit.Result
            assertTrue(successEvent.success)
            assertTrue(successEvent.changed)

            val noChangeDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                vm.uiEventFlow.filterIsInstance<EditProfileEvent.Submit.Result>().first()
            }
            vm.send(EditProfileIntent.SubmitWithoutChange)
            val noChangeEvent = withTimeout(5_000L) { noChangeDeferred.await() }
            assertTrue(noChangeEvent.success)
            assertFalse(noChangeEvent.changed)
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    // --- 6. ForumPartialChange Unlike hierarchy & reduction ---

    @Test
    fun forumPartialChange_unlikeVariantsAreUnlikeNotLike() {
        val success: ForumPartialChange = ForumPartialChange.Unlike.Success
        val failure: ForumPartialChange = ForumPartialChange.Unlike.Failure(IOException("err"))

        assertTrue(success is ForumPartialChange.Unlike)
        assertFalse(success is ForumPartialChange.Like)
        assertTrue(failure is ForumPartialChange.Unlike)
        assertFalse(failure is ForumPartialChange.Like)

        val initial = ForumUiState(
            forum = ForumInfo(name = "tieba", is_like = 1).wrapImmutable(),
        )
        assertEquals(0, success.reduce(initial).forum?.item?.is_like)
        assertEquals(1, failure.reduce(initial).forum?.item?.is_like)
    }

    // --- 7. PhotoViewPartialChange LoadPrev fallback index & composite dedup ---

    @Test
    fun photoViewPartialChange_loadPrevHandlesMissingPicIdAndDedupsByPicAndPostId() {
        val initial = PhotoViewUiState(
            data = persistentListOf(
                PhotoViewItem(picId = "p1", originUrl = "u1", url = null, overallIndex = 3, postId = 100L),
                PhotoViewItem(picId = "p2", originUrl = "u2", url = null, overallIndex = 4, postId = 101L),
            ),
            hasPrev = true,
        )

        val missingCurrent = PhotoViewPartialChange.LoadPrev.Success(
            items = listOf(
                // Exact duplicate (p1, 100L) must be dropped
                PhotoViewItem(picId = "p1", originUrl = "u1_dup", url = null, overallIndex = 1, postId = 100L),
                // Same picId with distinct postId (p1, 99L) must be retained
                PhotoViewItem(picId = "p1", originUrl = "u1_other_post", url = null, overallIndex = 2, postId = 99L),
            ),
            currentPicId = "missing_id",
            hasPrev = false,
        ).reduce(initial)

        assertEquals(0, missingCurrent.initialIndex)
        assertFalse(missingCurrent.hasPrev)
        assertEquals(
            listOf("p1" to 99L, "p1" to 100L, "p2" to 101L),
            missingCurrent.data.map { it.picId to it.postId },
        )

        val foundCurrent = PhotoViewPartialChange.LoadPrev.Success(
            items = listOf(
                PhotoViewItem(picId = "p0", originUrl = "u0", url = null, overallIndex = 0, postId = 98L),
            ),
            currentPicId = "p2",
            hasPrev = false,
        ).reduce(missingCurrent)
        assertEquals(3, foundCurrent.initialIndex)
    }

    // --- 8. ThreadStore, HotTopicList & SearchThread ---

    @Test
    fun threadStoreHotTopicAndSearchThread_dedupAndPreserveErrorState() {
        val storeInitial = ThreadStoreUiState(
            data = persistentListOf(threadStoreInfo("t1"), threadStoreInfo("t2")),
        )
        val storeUpdated = ThreadStorePartialChange.LoadMore.Success(
            data = listOf(threadStoreInfo("t2", "dup"), threadStoreInfo("t3")),
            hasMore = false,
            currentPage = 2,
        ).reduce(storeInitial)
        assertEquals(listOf("t1", "t2", "t3"), storeUpdated.data.map { it.threadId })
        assertEquals("title_t2", storeUpdated.data[1].title)

        val topicUpdated = HotTopicListPartialChange.Load.Success(
            topicList = listOf(
                NewTopicList(topic_id = 10L),
                NewTopicList(topic_id = 20L),
                NewTopicList(topic_id = 10L),
            )
        ).reduce(HotTopicListUiState())
        assertEquals(listOf(10L, 20L), topicUpdated.topicList.map { it.topic_id })
        assertFalse(topicUpdated.isRefreshing)

        val populatedSearch = SearchThreadUiState(
            isRefreshing = false,
            isLoadingMore = true,
            isLoadMoreError = false,
            error = null,
            data = persistentListOf(searchThreadInfo("s1"), searchThreadInfo("s2")),
        )
        val searchAfterFail = SearchThreadPartialChange.LoadMore.Failure(
            IOException("timeout")
        ).reduce(populatedSearch)
        assertFalse(searchAfterFail.isLoadingMore)
        assertTrue(searchAfterFail.isLoadMoreError)
        assertNull(searchAfterFail.error)
        assertEquals(listOf("s1", "s2"), searchAfterFail.data.map { it.tid })
    }
}
