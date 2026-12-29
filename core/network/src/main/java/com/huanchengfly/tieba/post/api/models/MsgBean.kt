package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.models.BaseBean
import com.huanchengfly.tieba.post.models.ErrorBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class MsgBean(
    val message: MessageBean? = null,
) : ErrorBean() {
    @Serializable
    class MessageBean(
        @SerialName("replyme")
        val replyMe: String? = null,
        @SerialName("atme")
        val atMe: String? = null,
        val fans: String? = null,
    ) : BaseBean()
}
