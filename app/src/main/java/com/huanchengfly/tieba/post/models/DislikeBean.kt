package com.huanchengfly.tieba.post.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DislikeBean(
    @SerialName("tid") var threadId: String = "",
    @SerialName("dislike_ids") var dislikeIds: String = "",
    @SerialName("fid") var forumId: String? = null,
    @SerialName("click_time") var clickTime: Long = 0L,
    var extra: String = ""
) : BaseBean()
