package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.api.adapters.ErrorMsgSerializer
import com.huanchengfly.tieba.post.api.adapters.LenientIntSerializer
import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CommonResponse(
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("error_code")
    @JsonNames("errno", "no")
    val errorCode: Int = 0,
    @Serializable(with = ErrorMsgSerializer::class)
    @SerialName("error_msg")
    @JsonNames("errmsg", "error")
    val errorMsg: String = ""
) : BaseBean()
