package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NewCollectDataBean(
    @SerialName("tid")
    val threadId: String = "",
    @SerialName("pid")
    val postId: String = "",
    val status: Int = 0
)
