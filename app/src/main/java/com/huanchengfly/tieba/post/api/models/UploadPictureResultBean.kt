package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UploadPictureResultBean(
    @SerialName("error_code")
    val errorCode: String = "",
    @SerialName("error_msg")
    val errorMsg: String = "",
    val resourceId: String = "",
    val chunkNo: String = "",
    val picId: String = "",
    val picInfo: PicInfo = PicInfo()
)

@Serializable
data class PicInfo(
    val originPic: PicInfoItem = PicInfoItem(),
    val bigPic: PicInfoItem = PicInfoItem(),
    val smallPic: PicInfoItem = PicInfoItem(),
)

@Serializable
data class PicInfoItem(
    val width: String = "",
    val height: String = "",
    val type: String = "",
    val picUrl: String = ""
)
