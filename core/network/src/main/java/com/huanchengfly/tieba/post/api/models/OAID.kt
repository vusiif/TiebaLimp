package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.api.TiebaNetworkRuntime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OAID(
    @SerialName("v")
    val encodedOAID: String = TiebaNetworkRuntime.config.getOaidInfo().encodedOAID,
    @SerialName("sc")
    val statusCode: Int = TiebaNetworkRuntime.config.getOaidInfo().statusCode,
    @SerialName("sup")
    val support: Int = if (TiebaNetworkRuntime.config.getOaidInfo().isOAIDSupported) 1 else 0,
    val isTrackLimited: Int = if (TiebaNetworkRuntime.config.getOaidInfo().isTrackLimited) 1 else 0,
)
