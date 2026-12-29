package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FollowBean(
    @SerialName("error_code")
    val errorCode: Int = 0,
    @SerialName("error_msg")
    val errorMsg: String = "",
    val status: String = "",
    val info: Info = Info()
) {
    @Serializable
    data class Info(
        @SerialName("toast_text")
        val toastText: String = "",
        @SerialName("is_toast")
        val isToast: String = ""
    )
}
