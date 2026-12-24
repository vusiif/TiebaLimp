package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.annotation.concurrent.Immutable

@Serializable
data class ThreadStoreBean(
    @SerialName("error_code")
    val errorCode: String? = null,
    val error: ErrorInfo? = null,
    @SerialName("store_thread")
    val storeThread: List<ThreadStoreInfo>? = null
) : BaseBean() {
    @Immutable
    @Serializable
    data class ThreadStoreInfo(
        @SerialName("thread_id")
        val threadId: String = "",
        val title: String = "",
        @SerialName("forum_name")
        val forumName: String = "",
        val author: AuthorInfo = AuthorInfo(),
        val media: List<MediaInfo> = emptyList(),
        @SerialName("is_deleted")
        val isDeleted: String = "",
        @SerialName("last_time")
        val lastTime: String = "",
        val type: String = "",
        val status: String = "",
        @SerialName("max_pid")
        val maxPid: String = "",
        @SerialName("min_pid")
        val minPid: String = "",
        @SerialName("mark_pid")
        val markPid: String = "",
        @SerialName("mark_status")
        val markStatus: String = "",
        @SerialName("post_no")
        val postNo: String = "",
        @SerialName("post_no_msg")
        val postNoMsg: String = "",
        val count: String = ""
    ) : BaseBean()

    @Serializable
    data class MediaInfo(
        val type: String? = null,
        @SerialName("small_Pic")
        val smallPic: String? = null,
        @SerialName("big_pic")
        val bigPic: String? = null,
        val width: String? = null,
        val height: String? = null
    ) : BaseBean()

    @Serializable
    data class AuthorInfo(
        @SerialName("lz_uid")
        val lzUid: String? = null,
        val name: String? = null,
        @SerialName("name_show")
        val nameShow: String? = null,
        @SerialName("user_portrait")
        val userPortrait: String? = null
    ) : BaseBean()

    @Serializable
    data class ErrorInfo(
        @SerialName("errno")
        val errorCode: String? = null,
        @SerialName("errmsg")
        val errorMsg: String? = null
    ) : BaseBean()
}
