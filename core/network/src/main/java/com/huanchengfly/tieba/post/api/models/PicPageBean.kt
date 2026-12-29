package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.api.adapters.StringToBooleanSerializer
import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PicPageBean(
    @SerialName("error_code")
    val errorCode: String = "",
    val forum: ForumBean = ForumBean(),
    @SerialName("pic_amount")
    val picAmount: String = "0",
    @SerialName("pic_list")
    val picList: List<PicBean> = emptyList(),
) : BaseBean() {
    @Serializable
    data class ForumBean(
        val name: String = "",
        val id: String = ""
    )

    @Serializable
    data class PicBean(
        @SerialName("overall_index")
        val overAllIndex: String = "",
        @SerialName("is_long_pic")
        @Serializable(with = StringToBooleanSerializer::class)
        val isLongPic: Boolean = false,
        @SerialName("show_original_btn")
        @Serializable(with = StringToBooleanSerializer::class)
        val showOriginalBtn: Boolean = false,
        @SerialName("is_blocked_pic")
        @Serializable(with = StringToBooleanSerializer::class)
        val isBlockedPic: Boolean = false,
        val img: ImgBean = ImgBean(),
        @SerialName("post_id")
        val postId: String? = null,
        @SerialName("user_id")
        val userId: String? = null,
        @SerialName("user_name")
        val userName: String? = null,
    )

    @Serializable
    data class ImgBean(
        val original: ImgInfoBean = ImgInfoBean(),
        val medium: ImgInfoBean? = null,
        val screen: ImgInfoBean? = null,
    )

    @Serializable
    data class ImgInfoBean(
        val id: String = "",
        val width: String? = null,
        val height: String? = null,
        val size: String = "",
        val format: String = "",
        @SerialName("waterurl")
        val waterUrl: String = "",
        @SerialName("big_cdn_src")
        val bigCdnSrc: String = "",
        val url: String = "",
        @SerialName("original_src")
        val originalSrc: String = "",
    )
}
