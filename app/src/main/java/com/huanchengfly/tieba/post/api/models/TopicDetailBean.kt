package com.huanchengfly.tieba.post.api.models

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TopicDetailBean(
    @SerialName("no")
    val errorCode: Int = 0,
    @SerialName("error")
    val errorMsg: String = "",
    val data: TopicDetailDataBean? = null,
)

@Serializable
data class TopicDetailDataBean(
    @SerialName("topic_info")
    val topicInfo: TopicInfoBean = TopicInfoBean(),
    val user: UserBean? = null,
    val tbs: String = "",
    @SerialName("relate_forum")
    val relateForum: List<RelateForumBean> = emptyList(),
    @SerialName("special_topic")
    val specialTopic: List<SpecialTopicBean> = emptyList(),
    @SerialName("relate_thread")
    val relateThread: RelateThreadBean = RelateThreadBean(),
    @SerialName("has_more")
    val hasMore: Boolean = false,
)

@Serializable
data class RelateThreadBean(
    @SerialName("thread_list")
    val threadList: List<ThreadBean> = emptyList(),
)

@Immutable
@Serializable
data class ThreadBean(
    @SerialName("feed_id")
    val feedId: Long = 0L,
    val source: Int = 0,
    @SerialName("thread_info")
    val threadInfo: ThreadInfoBean = ThreadInfoBean(),
    @SerialName("user_agree")
    val userAgree: Int = 0,
) {
    val effectiveThreadId: Long
        get() = threadInfo.threadId.takeIf { it != 0L } ?: threadInfo.id
}

@Immutable
@Serializable
data class TopicInfoBean(
    @SerialName("topic_id")
    val topicId: String = "",
    @SerialName("topic_name")
    val topicName: String = "",
    val candle: String = "",
    @SerialName("topic_desc")
    val topicDesc: String = "",
    @SerialName("discuss_num")
    val discussNum: String = "0",
    @SerialName("topic_image")
    val topicImage: String = "",
    @SerialName("share_title")
    val shareTitle: String = "",
    @SerialName("share_pic")
    val sharePic: String = "",
    @SerialName("is_video_topic")
    val isVideoTopic: Int = 0,
)

@Serializable
data class UserBean(
    @SerialName("is_login")
    val isLogin: Boolean = false,
    val id: Long = 0L,
    val uid: Long = 0L,
    val name: String = "",
    @SerialName("name_show")
    val nameShow: String = "",
    @SerialName("portrait")
    val portraitUrl: String = "",
)

@Immutable
@Serializable
data class RelateForumBean(
    @SerialName("forum_id")
    val forumId: Long = 0L,
    @SerialName("forum_name")
    val forumName: String = "",
    val avatar: String = "",
    val desc: String = "",
    @SerialName("member_num")
    val memberNum: Long = 0L,
    @SerialName("thread_num")
    val threadNum: Long = 0L,
    @SerialName("post_num")
    val postNum: Long = 0L,
)

@Serializable
data class SpecialTopicBean(
    val title: String = "",
    @SerialName("thread_list")
    val threadList: List<ThreadInfoBean> = emptyList(),
)

@Immutable
@Serializable
data class ThreadInfoBean(
    val id: Long = 0L,
    @SerialName("feed_id")
    val feedId: Long = 0L,
    val title: String = "",
    @SerialName("tid")
    val threadId: Long = 0L,
    @SerialName("forum_id")
    val forumId: Long = 0L,
    @SerialName("forum_name")
    val forumName: String = "",
    @SerialName("create_time")
    val createTime: Long = 0L,
    @SerialName("last_time")
    val lastTime: String = "",
    @SerialName("last_time_int")
    val lastTimeInt: Long = 0L,
    @SerialName("abstract")
    val abstractText: String = "",
    val media: List<MediaBean> = emptyList(),
    @SerialName("media_num")
    val mediaNum: MediaNumBean = MediaNumBean(),
    @SerialName("agree_num")
    val agreeNum: Long = 0L,
    @SerialName("reply_num")
    val replyNum: Long = 0L,
    @SerialName("share_num")
    val shareNum: Long = 0L,
    @SerialName("user_id")
    val userId: Long = 0L,
    @SerialName("first_post_id")
    val firstPostId: Long = 0L,
    @SerialName("user_agree")
    val userAgree: Int = 0,
)

@Immutable
@Serializable
data class MediaNumBean(
    val pic: Int = 0,
)

@Immutable
@Serializable
data class MediaBean(
    val type: String = "",
    val width: String = "",
    val height: String = "",
    @SerialName("small_pic")
    val smallPic: String = "",
    @SerialName("big_pic")
    val bigPic: String = "",
    @SerialName("water_pic")
    val waterPic: String = "",
    @SerialName("is_long_pic")
    val isLongPic: Int = 0,
    @SerialName("bsize")
    val bSize: String = "",
)