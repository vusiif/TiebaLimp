package com.huanchengfly.tieba.post.api.models

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class SearchThreadBean(
    @SerialName("no")
    val errorCode: Int = 0,
    @SerialName("error")
    val errorMsg: String = "",
    val data: DataBean = DataBean(),
) {
    @Immutable
    @Serializable
    data class DataBean(
        @SerialName("has_more")
        val hasMore: Int = 0,
        @SerialName("current_page")
        val currentPage: Int = 1,
        @SerialName("post_list")
        val postList: List<ThreadInfoBean> = emptyList(),
    )

    @Immutable
    @Serializable
    data class ThreadInfoBean(
        val tid: String = "",
        val pid: String = "",
        val cid: String = "0",
        val title: String = "",
        val content: String = "",
        val time: String = "",
        @SerialName("modified_time")
        val modifiedTime: Long = 0L,
        @SerialName("post_num")
        val postNum: String = "0",
        @SerialName("like_num")
        val likeNum: String = "0",
        @SerialName("share_num")
        val shareNum: String = "0",
        @SerialName("forum_id")
        val forumId: String = "",
        @SerialName("forum_name")
        val forumName: String = "",
        val user: UserInfoBean = UserInfoBean(),
        val type: Int = 0,
        @SerialName("forum_info")
        val forumInfo: ForumInfo = ForumInfo(),
        val media: List<MediaInfo> = emptyList(),
        @SerialName("main_post")
        val mainPost: MainPost? = null,
        @SerialName("post_info")
        val postInfo: PostInfo? = null,
    )

    @Immutable
    @Serializable
    data class MediaInfo(
        val type: String = "",
        val size: String? = null,
        val width: String = "",
        val height: String = "",
        @SerialName("water_pic")
        val waterPic: String? = null,
        @SerialName("small_pic")
        val smallPic: String? = null,
        @SerialName("big_pic")
        val bigPic: String? = null,
        val src: String? = null,
        val vsrc: String? = null,
        val vhsrc: String? = null,
        val vpic: String? = null,
    )

    @Immutable
    @Serializable
    data class MainPost(
        val title: String = "",
        val content: String = "",
        val tid: Long = 0L,
        val user: UserInfoBean = UserInfoBean(),
        @SerialName("like_num")
        val likeNum: String = "0",
        @SerialName("share_num")
        val shareNum: String = "0",
        @SerialName("post_num")
        val postNum: String = "0",
    )

    @Immutable
    @Serializable
    data class PostInfo(
        val tid: Long = 0L,
        val pid: Long = 0L,
        val title: String = "",
        val content: String = "",
        val user: UserInfoBean = UserInfoBean(),
    )

    @Immutable
    @Serializable
    data class ForumInfo(
        @SerialName("forum_name")
        val forumName: String = "",
        val avatar: String = "",
    )

    @Immutable
    @Serializable
    data class UserInfoBean(
        @SerialName("user_name")
        val userName: String? = null,
        @SerialName("show_nickname")
        val showNickname: String? = null,
        @SerialName("user_id")
        val userId: String = "",
        val portrait: String? = null,
    )
}
