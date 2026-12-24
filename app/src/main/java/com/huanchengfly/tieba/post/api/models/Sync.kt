package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Sync(
    val client: Client = Client(),
    @SerialName("wl_config")
    val wlConfig: WlConfig = WlConfig()
) {
    @Serializable
    data class Client(
        @SerialName("client_id")
        val clientId: String = ""
    )

    @Serializable
    data class WlConfig(
        @SerialName("sample_id")
        val sampleId: String = ""
    )
}
