package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class ForumRecommend(
    @SerialName("error_code")
    var errorCode: String = "",
    @SerialName("error_msg")
    var errorMsg: String = "",
    @SerialName("like_forum")
    var likeForum: List<LikeForum> = emptyList()
) : BaseBean() {
    @Serializable
    data class LikeForum(
        @SerialName("forum_id")
        var forumId: String = "",
        @SerialName("forum_name")
        var forumName: String = "",
        @SerialName("level_id")
        var levelId: String = "",
        @SerialName("is_sign")
        var isSign: String = "",
        var avatar: String = "",
        @Transient
        var isFake: Boolean = false
    )
}
