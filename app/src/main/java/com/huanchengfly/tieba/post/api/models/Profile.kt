package com.huanchengfly.tieba.post.api.models

import androidx.annotation.Keep
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Keep
@Serializable
data class Profile(
    val anti: Anti? = null,
    @SerialName("anti_stat")
    val antiStat: AntiStat = AntiStat(),
    @SerialName("block_info")
    val blockInfo: BlockInfo = BlockInfo(),
    @SerialName("error_code")
    val errorCode: String = "",
    @SerialName("nickname_info")
    val nicknameInfo: NicknameInfo = NicknameInfo(),
    val user: User = User(),
    @SerialName("user_agree_info")
    val userAgreeInfo: UserAgreeInfo = UserAgreeInfo()
) {
    @Keep
    @Serializable
    data class Anti(
        val tbs: String? = null
    )

    @Keep
    @Serializable
    data class AntiStat(
        @SerialName("block_stat")
        val blockStat: String = "",
        @SerialName("days_tofree")
        val daysTofree: String = "",
        @SerialName("has_chance")
        val hasChance: String = "",
        @SerialName("hide_stat")
        val hideStat: String = "",
        @SerialName("vcode_stat")
        val vcodeStat: String = ""
    )

    @Keep
    @Serializable
    data class BlockInfo(
        @SerialName("is_auto_pay")
        val isAutoPay: String = "",
        @SerialName("is_ban")
        val isBan: String = "",
        @SerialName("is_permanent_ban")
        val isPermanentBan: String = ""
    )

    @Keep
    @Serializable
    data class NicknameInfo(
        @SerialName("left_days")
        val leftDays: String = ""
    )

    @Keep
    @Serializable
    data class UrlMap(
        val id: String = "",
        val name: String = "",
        val url: String = ""
    )

    @Keep
    @Serializable
    data class User(
        @SerialName("bg_pic")
        val bgPic: String = "",
        @SerialName("birthday_info")
        val birthdayInfo: BirthdayInfo? = null,
        @SerialName("bookmark_count")
        val bookmarkCount: String = "",
        @SerialName("bookmark_new_count")
        val bookmarkNewCount: String = "",
        @SerialName("can_modify_avatar")
        val canModifyAvatar: String = "",
        @SerialName("concern_num")
        val concernNum: String = "",
        @SerialName("display_auth_type")
        val displayAuthType: String = "",
        @SerialName("each_other_friend")
        val eachOtherFriend: String = "",
        @SerialName("editing_nickname")
        val editingNickname: String = "",
        @SerialName("fans_num")
        val fansNum: String = "",
        @SerialName("favorite_num")
        val favoriteNum: String = "",
        @SerialName("friend_num")
        val friendNum: String = "",
        @SerialName("gift_num")
        val giftNum: String = "",
        @SerialName("has_concerned")
        val hasConcerned: String = "",
        val id: String = "",
        var intro: String? = null,
        @SerialName("ip_address")
        val ipAddress: String? = null,
        @SerialName("is_default_avatar")
        val isDefaultAvatar: String = "",
        @SerialName("is_fans")
        val isFans: String = "",
        @SerialName("is_invited")
        val isInvited: String = "",
        @SerialName("is_mask")
        val isMask: String = "",
        @SerialName("is_mem")
        val isMem: String = "",
        @SerialName("is_nickname_editing")
        val isNicknameEditing: String = "",
        val likeForum: List<LikeForum> = emptyList(),
        @SerialName("like_forum_num")
        val likeForumNum: String = "",
        @SerialName("modify_avatar_desc")
        val modifyAvatarDesc: String = "",
        @SerialName("my_like_num")
        val myLikeNum: String = "",
        val name: String = "",
        @SerialName("name_show")
        val nameShow: String = "",
        val portrait: String = "",
        val portraith: String = "",
        @SerialName("post_num")
        val postNum: String = "",
        @SerialName("priv_sets")
        val privSets: PrivSets = PrivSets(),
        @SerialName("repost_num")
        val repostNum: String = "",
        @SerialName("seal_prefix")
        val sealPrefix: String = "",
        val sex: String = "",
        @SerialName("tb_age")
        val tbAge: String = "",
        @SerialName("thread_num")
        val threadNum: String = "",
        @SerialName("total_agree_num")
        val totalAgreeNum: String = "",
        @SerialName("total_visitor_num")
        val totalVisitorNum: String = "",
        @SerialName("user_growth")
        val userGrowth: UserGrowth = UserGrowth(),
        @SerialName("user_pics")
        val userPics: List<UserPic> = emptyList(),
        @SerialName("visitor_num")
        val visitorNum: String = "",
    ) {
        @Keep
        @Serializable
        data class BirthdayInfo(
            val age: String = "",
            @SerialName("birthday_show_status")
            val birthdayShowStatus: String = "",
            @SerialName("birthday_time")
            val birthdayTime: String = "",
            val constellation: String = ""
        )

        @Keep
        @Serializable
        data class CreationData(
            @SerialName("agree_count")
            val agreeCount: String = "",
            @SerialName("agree_count_trend")
            val agreeCountTrend: String = "",
            @SerialName("comment_count")
            val commentCount: String = "",
            @SerialName("comment_count_trend")
            val commentCountTrend: String = "",
            @SerialName("view_count")
            val viewCount: String = "",
            @SerialName("view_count_trend")
            val viewCountTrend: String = ""
        )

        @Keep
        @Serializable
        data class LikeForum(
            @SerialName("forum_id")
            val forumId: String = "",
            @SerialName("forum_name")
            val forumName: String = ""
        )

        @Keep
        @Serializable
        data class PrivSets(
            @SerialName("bazhu_show_inside")
            val bazhuShowInside: String = "",
            @SerialName("bazhu_show_outside")
            val bazhuShowOutside: String = "",
            val friend: String = "",
            val group: String = "",
            val like: String = "",
            val live: String = "",
            val location: String = "",
            val post: String = "",
            val reply: String = ""
        )

        @Keep
        @Serializable
        data class UserGrowth(
            @SerialName("level_id")
            val levelId: String = "",
            val score: String = "",
            @SerialName("target_score")
            val targetScore: String = "",
            val tmoney: String = ""
        )

        @Keep
        @Serializable
        data class UserPic(
            val big: String = "",
            val small: String = ""
        )
    }

    @Keep
    @Serializable
    data class UserAgreeInfo(
        @SerialName("total_agree_num")
        val totalAgreeNum: String = ""
    )
}
