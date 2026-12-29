package com.huanchengfly.tieba.post.api.models

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.adapters.UserExactMatchSerializer
import com.huanchengfly.tieba.post.api.adapters.UserFuzzyMatchSerializer
import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SearchUserBean(
    @SerialName("no")
    val errorCode: Int? = null,
    @SerialName("error")
    val errorMsg: String? = null,
    val data: SearchUserDataBean? = null,
) : BaseBean() {
    @Serializable
    data class SearchUserDataBean(
        @SerialName("pn")
        val pageNum: Int? = null,
        @SerialName("has_more")
        val hasMore: Int = 0,
        @Serializable(with = UserExactMatchSerializer::class)
        val exactMatch: UserBean? = null,
        @Serializable(with = UserFuzzyMatchSerializer::class)
        val fuzzyMatch: List<UserBean>? = null,
    )

    @Immutable
    @Serializable
    data class UserBean(
        val id: String? = null,
        val intro: String? = null,
        @SerialName("user_nickname")
        val userNickname: String? = null,
        @SerialName("show_nickname")
        val showNickname: String? = null,
        val name: String? = null,
        val portrait: String? = null,
        @SerialName("fans_num")
        val fansNum: String? = null,
        @SerialName("has_concerned")
        val hasConcerned: Int = 0,
    )
}
