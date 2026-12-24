package com.huanchengfly.tieba.post.api.models

import androidx.annotation.Keep
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Keep
@Serializable
data class InitNickNameBean(
    val ctime: Int = 0,
    @SerialName("error_code")
    val errorCode: String = "",
    val logid: Long = 0L,
    @SerialName("server_time")
    val serverTime: String = "",
    val switch: List<Switch> = emptyList(),
    val time: Long = 0L,
    @SerialName("user_info")
    val userInfo: UserInfo = UserInfo()
) {
    @Keep
    @Serializable
    data class Switch(
        val name: String = "",
        val type: String = ""
    )

    @Keep
    @Serializable
    data class UserInfo(
        @SerialName("name_show")
        val nameShow: String = "",
        @SerialName("tieba_uid")
        val tiebaUid: String = "",
        @SerialName("user_name")
        val userName: String = "",
        @SerialName("user_nickname")
        val userNickname: String = ""
    )
}
