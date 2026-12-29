package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class AgreeBean(
    @SerialName("error_code")
    val errorCode: String? = null,
    @SerialName("error_msg")
    val errorMsg: String? = null,
    val data: AgreeDataBean? = null,
) : BaseBean() {
    @Serializable
    class AgreeDataBean(
        val agree: AgreeInfoBean? = null,
    )

    @Serializable
    class AgreeInfoBean(
        val score: String? = null,
    )
}
