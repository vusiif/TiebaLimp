package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.api.adapters.MediaListSerializer
import com.huanchengfly.tieba.post.api.adapters.PortraitSerializer
import com.huanchengfly.tieba.post.api.models.ForumPageBean.AbstractBean
import com.huanchengfly.tieba.post.api.models.ForumPageBean.MediaInfoBean
import com.huanchengfly.tieba.post.api.models.ForumPageBean.VideoInfoBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class PersonalizedBean(
    @SerialName("error_code")
    val errorCode: String? = null,
    @SerialName("error_msg")
    val errorMsg: String? = null,
    @SerialName("thread_list")
    val threadList: List<ThreadBean>? = null,
    @SerialName("thread_personalized")
    val threadPersonalized: List<ThreadPersonalizedBean>? = null,
) {
    @Serializable
    class ThreadPersonalizedBean(
        val tid: String? = null,
        @SerialName("dislike_resource")
        val dislikeResource: List<DislikeResourceBean>? = null,
    )

    @Serializable
    class DislikeResourceBean(
        val extra: String? = null,
        @SerialName("dislike_id")
        val dislikeId: String? = null,
        @SerialName("dislike_reason")
        val dislikeReason: String? = null,
    )

    @Serializable
    class ThreadBean(
        val id: String? = null,
        val tid: String? = null,
        val title: String? = null,
        val author: AuthorBean? = null,
        @SerialName("reply_num")
        val replyNum: String? = null,
        @SerialName("share_num")
        val shareNum: String? = null,
        @SerialName("view_num")
        val viewNum: String? = null,
        @SerialName("last_time")
        val lastTime: String? = null,
        @SerialName("last_time_int")
        val lastTimeInt: String? = null,
        @SerialName("agree_num")
        val agreeNum: String? = null,
        @SerialName("is_top")
        val isTop: String? = null,
        @SerialName("is_good")
        val isGood: String? = null,
        @SerialName("is_ntitle")
        val isNoTitle: String? = null,
        @SerialName("fid")
        val forumId: String? = null,
        @SerialName("fname")
        val forumName: String? = null,
        @SerialName("video_info")
        val videoInfo: VideoInfoBean? = null,
        @Serializable(with = MediaListSerializer::class)
        val media: List<MediaInfoBean>? = null,
        @SerialName("abstract")
        val abstractBeans: List<AbstractBean>? = null,
        var threadPersonalizedBean: ThreadPersonalizedBean? = null,
    )

    @Serializable
    class AuthorBean(
        val id: String? = null,
        val name: String? = null,
        @SerialName("name_show")
        val nameShow: String? = null,
        @Serializable(with = PortraitSerializer::class)
        val portrait: String? = null,
        @SerialName("has_concerned")
        val hasConcerned: String? = null,
    )

    @Serializable
    class MediaNumBean(
        val pic: String? = null,
    )
}
