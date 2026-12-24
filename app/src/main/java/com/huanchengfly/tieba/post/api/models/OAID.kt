package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.App
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OAID(
    @SerialName("v")
    val encodedOAID: String = App.Config.encodedOAID,
    @SerialName("sc")
    val statusCode: Int = App.Config.statusCode,
    @SerialName("sup")
    val support: Int = if (App.Config.isOAIDSupported) 1 else 0,
    val isTrackLimited: Int = if (App.Config.isTrackLimited) 1 else 0
)
