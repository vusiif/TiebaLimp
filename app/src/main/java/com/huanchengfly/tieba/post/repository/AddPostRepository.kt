package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.addPost.AddPostResponse
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.utils.AppCoroutines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

object AddPostRepository {
    private val eventScope = CoroutineScope(Dispatchers.Default + SupervisorJob() + AppCoroutines.exceptionHandler)

    internal fun buildReplySuccessEvent(
        response: AddPostResponse,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null,
    ): GlobalEvent.ReplySuccess? {
        val newPostId = response.data_?.pid?.toLongOrNull() ?: return null
        return if (postId != null) {
            GlobalEvent.ReplySuccess(
                threadId = threadId,
                newPostId = postId,
                postId = postId,
                subPostId = subPostId,
                newSubPostId = newPostId,
            )
        } else {
            GlobalEvent.ReplySuccess(
                threadId = threadId,
                newPostId = newPostId,
            )
        }
    }

    fun addPost(
        content: String,
        forumId: Long,
        forumName: String,
        threadId: Long,
        tbs: String? = null,
        nameShow: String? = null,
        postId: Long? = null,
        subPostId: Long? = null,
        replyUserId: Long? = null
    ): Flow<AddPostResponse> =
        TiebaApi.getInstance()
            .addPostFlow(
                content,
                forumId.toString(),
                forumName,
                threadId.toString(),
                tbs,
                nameShow,
                postId?.toString(),
                subPostId?.toString(),
                replyUserId?.toString()
            )
            .onEach { response ->
                val event = buildReplySuccessEvent(
                    response = response,
                    threadId = threadId,
                    postId = postId,
                    subPostId = subPostId,
                ) ?: return@onEach
                eventScope.launch {
                    emitGlobalEvent(event)
                }
            }
}