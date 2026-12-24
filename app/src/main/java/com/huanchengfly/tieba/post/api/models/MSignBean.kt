package com.huanchengfly.tieba.post.api.models

import androidx.annotation.Keep
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Keep
@Serializable
data class MSignBean(
    val ctime: Int = 0,
    val error: Error = Error(),
    @SerialName("error_code")
    val errorCode: String = "",
    val info: List<Info> = emptyList(),
    @SerialName("is_timeout")
    val isTimeout: String = "",
    val logid: Long = 0L,
    @SerialName("server_time")
    val serverTime: String = "",
    @SerialName("show_dialog")
    val showDialog: String = "",
    @SerialName("sign_notice")
    val signNotice: String = "",
    val time: Int = 0,
    @SerialName("timeout_notice")
    val timeoutNotice: String = ""
) {
    @Keep
    @Serializable
    data class Error(
        val errmsg: String = "",
        val errno: String = "",
        val usermsg: String = ""
    )

    @Keep
    @Serializable
    data class Info(
        @SerialName("cur_score")
        val curScore: String = "",
        val error: Error = Error(),
        @SerialName("forum_id")
        val forumId: String = "",
        @SerialName("forum_name")
        val forumName: String = "",
        @SerialName("is_filter")
        val isFilter: String = "",
        @SerialName("is_on")
        val isOn: String = "",
        @SerialName("sign_day_count")
        val signDayCount: String = "",
        val signed: String = ""
    ) {
        @Keep
        @Serializable
        data class Error(
            @SerialName("err_no")
            val errNo: String = "",
            val errmsg: String = "",
            val usermsg: String = ""
        )
    }
}
