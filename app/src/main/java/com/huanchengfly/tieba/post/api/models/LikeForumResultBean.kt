package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LikeForumResultBean(
    @SerialName("error_code")
    var errorCode: String = "",
    var error: ErrorInfo = ErrorInfo(),
    var info: Info = Info(),
    var userPerm: UserPermInfo = UserPermInfo()
) : BaseBean() {
    @Serializable
    data class UserPermInfo(
        @SerialName("level_id")
        var levelId: String = "",
        @SerialName("level_name")
        var levelName: String = ""
    )

    @Serializable
    data class Info(
        @SerialName("cur_score")
        var curScore: String = "",
        @SerialName("levelup_score")
        var levelUpScore: String = "",
        @SerialName("level_id")
        var levelId: String = "",
        @SerialName("level_name")
        var levelName: String = "",
        @SerialName("member_sum")
        var memberSum: String = ""
    )

    @Serializable
    data class ErrorInfo(
        var errno: String = "",
        var errmsg: String = "",
        var usermsg: String = ""
    )
}
