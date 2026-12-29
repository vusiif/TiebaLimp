package com.huanchengfly.tieba.post.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
open class ErrorBean(
    @SerialName("error_code")
    open var errorCode: String? = null,
    @SerialName("error_msg")
    open var errorMsg: String? = null,
) : BaseBean()
