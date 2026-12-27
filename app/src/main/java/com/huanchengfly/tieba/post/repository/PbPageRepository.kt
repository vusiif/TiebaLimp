package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.OriginThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaUnknownException
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageFrom
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

object EmptyDataException : TiebaException("data is empty!") {
    override val code: Int
        get() = -2
}

object PbPageRepository {
    const val ST_TYPE_MENTION = "mention"
    const val ST_TYPE_STORE_THREAD = "store_thread"
    private val ST_TYPES = persistentListOf(ST_TYPE_MENTION, ST_TYPE_STORE_THREAD)

    fun pbPage(
        threadId: Long,
        page: Int = 1,
        postId: Long = 0,
        forumId: Long? = null,
        seeLz: Boolean = false,
        sortType: Int = 0,
        back: Boolean = false,
        from: String = "",
        lastPostId: Long? = null,
    ): Flow<PbPageResponse> =
        TiebaApi.getInstance()
            .pbPageFlow(
                threadId,
                page,
                postId = postId,
                seeLz = seeLz,
                sortType = sortType,
                back = back,
                forumId = forumId,
                stType = from.takeIf { ST_TYPES.contains(it) }.orEmpty(),
                mark = if (from == ThreadPageFrom.FROM_STORE) 1 else 0,
                lastPostId = lastPostId
            )
            .map(::normalizeResponse)

    internal fun normalizeResponse(response: PbPageResponse): PbPageResponse {
        val data = response.data_ ?: throw TiebaUnknownException
        if (data.post_list.isEmpty()) {
            throw EmptyDataException
        }
        val thread = data.thread ?: throw TiebaUnknownException
        if (
            data.page == null
            || data.forum == null
            || data.anti == null
        ) {
            throw TiebaUnknownException
        }
        val userMap = data.user_list.associateBy { it.id }
        val firstFloorAuthor = data.post_list.firstOrNull { it.floor == 1 }?.let { post ->
            post.author ?: userMap[post.author_id]
        } ?: data.first_floor_post?.let { post ->
            post.author ?: userMap[post.author_id]
        }
        val threadAuthor = thread.author
            ?: userMap[thread.authorId]
            ?: firstFloorAuthor
            ?: User(id = thread.authorId)
        val normalizedThread = if (thread.author == null) {
            thread.copy(author = threadAuthor)
        } else {
            thread
        }
        val postList = data.post_list.map { post ->
            val author = post.author ?: userMap[post.author_id]
            post.copy(
                author_id = author?.id ?: post.author_id,
                author = author,
                from_forum = data.forum,
                tid = normalizedThread.id,
                sub_post_list = post.sub_post_list?.let { subPostList ->
                    subPostList.copy(
                        sub_post_list = subPostList.sub_post_list.map { subPost ->
                            subPost.copy(
                                author = subPost.author ?: userMap[subPost.author_id]
                            )
                        }
                    )
                },
                origin_thread_info = OriginThreadInfo(
                    author = threadAuthor
                )
            )
        }
        val firstPost = postList.firstOrNull { it.floor == 1 }
            ?: data.first_floor_post?.let { firstFloor ->
                firstFloor.copy(
                    author_id = threadAuthor.id,
                    author = threadAuthor,
                    from_forum = data.forum,
                    tid = normalizedThread.id,
                    sub_post_list = firstFloor.sub_post_list?.let { subPostList ->
                        subPostList.copy(
                            sub_post_list = subPostList.sub_post_list.map { subPost ->
                                subPost.copy(
                                    author = subPost.author ?: userMap[subPost.author_id]
                                )
                            }
                        )
                    }
                )
            }

        return response.copy(
            data_ = data.copy(
                thread = normalizedThread,
                post_list = postList,
                first_floor_post = firstPost,
            )
        )
    }
}