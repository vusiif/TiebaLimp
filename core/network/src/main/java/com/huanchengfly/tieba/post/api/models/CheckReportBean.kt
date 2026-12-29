package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CheckReportBean(
    @SerialName("errno")
    var errorCode: Int? = null,
    @SerialName("errmsg")
    var errorMsg: String? = null,
    val data: CheckReportDataBean = CheckReportDataBean(),
) {
    @Serializable
    data class CheckReportDataBean(
        val url: String = "",
    )
}
