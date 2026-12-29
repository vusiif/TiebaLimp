package com.huanchengfly.tieba.post.api.models

import androidx.annotation.Keep
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Keep
@Serializable
data class LoginBean(
    val anti: Anti = Anti(),
    val ctime: Int = 0,
    @SerialName("error_code")
    val errorCode: String = "",
    val logid: Long = 0L,
    @SerialName("server_time")
    val serverTime: String = "",
    val time: Long = 0L,
    val user: User = User()
) {
    @Keep
    @Serializable
    data class Anti(
        val tbs: String = ""
    )

    @Keep
    @Serializable
    data class User(
        val id: String = "",
        val name: String = "",
        val portrait: String = ""
    )
}
