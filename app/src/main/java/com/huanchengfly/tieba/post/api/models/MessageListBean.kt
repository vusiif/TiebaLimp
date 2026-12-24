package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.api.adapters.MessageListSerializer
import com.huanchengfly.tieba.post.api.adapters.PortraitSerializer
import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class MessageListBean(
    @SerialName("error_code")
    val errorCode: String? = null,
    val time: Long = 0,
    @Serializable(with = MessageListSerializer::class)
    @SerialName("reply_list")
    val replyList: List<MessageInfoBean>? = null,
    @Serializable(with = MessageListSerializer::class)
    @SerialName("at_list")
    val atList: List<MessageInfoBean>? = null,
    val page: PageInfoBean? = null,
    val message: MessageBean? = null,
) : BaseBean() {

    fun getErrorCode(): Int = Integer.valueOf(errorCode!!)

    @Serializable
    data class UserInfoBean(
        val id: String? = null,
        val name: String? = null,
        @SerialName("name_show")
        val nameShow: String? = null,
        @Serializable(with = PortraitSerializer::class)
        val portrait: String? = null,
    )

    @Serializable
    data class ReplyerInfoBean(
        val id: String? = null,
        val name: String? = null,
        @SerialName("name_show")
        val nameShow: String? = null,
        @Serializable(with = PortraitSerializer::class)
        val portrait: String? = null,
        @SerialName("is_friend")
        val isFriend: String? = null,
        @SerialName("is_fans")
        val isFans: String? = null,
    )

    @Serializable
    data class MessageInfoBean(
        @SerialName("is_floor")
        val isFloor: String? = null,
        val title: String? = null,
        val content: String? = null,
        @SerialName("quote_content")
        val quoteContent: String? = null,
        val replyer: ReplyerInfoBean? = null,
        @SerialName("quote_user")
        val quoteUser: UserInfoBean? = null,
        @SerialName("thread_id")
        val threadId: String? = null,
        @SerialName("post_id")
        val postId: String? = null,
        val time: String? = null,
        @SerialName("fname")
        val forumName: String? = null,
        @SerialName("quote_pid")
        val quotePid: String? = null,
        @SerialName("thread_type")
        val threadType: String? = null,
        val unread: String? = null,
    )

    @Serializable
    class MessageBean(
        @SerialName("replyme")
        val replyMe: String? = null,
        @SerialName("atme")
        val atMe: String? = null,
        val fans: String? = null,
        val recycle: String? = null,
        @SerialName("storethread")
        val storeThread: String? = null,
    )

    @Serializable
    class PageInfoBean(
        @SerialName("current_page")
        val currentPage: String? = null,
        @SerialName("has_more")
        val hasMore: String? = null,
        @SerialName("has_prev")
        val hasPrev: String? = null,
    )
}
