package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.api.adapters.MediaListSerializer
import com.huanchengfly.tieba.post.api.adapters.PortraitSerializer
import com.huanchengfly.tieba.post.models.BaseBean
import com.huanchengfly.tieba.post.models.ErrorBean
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonNames

@Serializable
class ForumPageBean(
    var forum: ForumBean? = null,
    var anti: AntiBean? = null,
    var user: UserBean? = null,
    var page: PageBean? = null,
    @SerialName("thread_list")
    var threadList: List<ThreadBean>? = null,
    @SerialName("user_list")
    var userList: List<UserBean>? = null,
) : ErrorBean() {

    fun setForum(forum: ForumBean?): ForumPageBean {
        this.forum = forum
        return this
    }

    fun setAnti(anti: AntiBean?): ForumPageBean {
        this.anti = anti
        return this
    }

    @Serializable
    class ZyqDefineBean(
        var name: String? = null,
        var link: String? = null,
    ) : BaseBean()

    @Serializable
    class ManagerBean(
        val id: String? = null,
        val name: String? = null,
    ) : BaseBean()

    @Serializable
    data class ThemeColors(
        var day: ThemeColor = ThemeColor(),
        var dark: ThemeColor = ThemeColor(),
        var night: ThemeColor = ThemeColor()
    ) {
        @Serializable
        data class ThemeColor(
            @SerialName("common_color")
            var commonColor: String = "",
            @SerialName("dark_color")
            var darkColor: String = "",
            @SerialName("font_color")
            var fontColor: String = "",
            @SerialName("light_color")
            var lightColor: String = "",
        )
    }

    @Serializable
    data class ForumBean(
        val id: String? = null,
        val name: String? = null,
        @SerialName("is_like")
        var isLike: String? = null,
        @SerialName("user_level")
        var userLevel: String? = null,
        @SerialName("level_id")
        var levelId: String? = null,
        @SerialName("level_name")
        var levelName: String? = null,
        @SerialName("is_exists")
        var isExists: String? = null,
        @SerialName("cur_score")
        var curScore: String? = null,
        @SerialName("levelup_score")
        var levelUpScore: String? = null,
        @SerialName("member_num")
        var memberNum: String? = null,
        @SerialName("thread_num")
        var threadNum: String? = null,
        @SerialName("theme_color")
        var themeColor: ThemeColors? = null,
        @SerialName("post_num")
        var postNum: String? = null,
        var managers: List<ManagerBean>? = null,
        var zyqTitle: String? = null,
        var zyqDefine: List<ZyqDefineBean>? = null,
        var zyqFriend: List<String>? = null,
        @SerialName("good_classify")
        var goodClassify: List<GoodClassifyBean>? = null,
        var slogan: String? = null,
        var avatar: String? = null,
        var tids: String? = null,
        @SerialName("sign_in_info")
        var signInInfo: SignInInfo? = null
    ) : BaseBean() {
        @Serializable
        data class SignInInfo(
            @SerialName("user_info")
            val userInfo: UserInfo? = null
        ) {
            @Serializable
            data class UserInfo(
                @SerialName("is_sign_in")
                var isSignIn: String? = null
            )
        }
    }

    @Serializable
    data class GoodClassifyBean(
        @SerialName("class_id")
        val classId: String? = null,
        @SerialName("class_name")
        val className: String? = null
    ) : BaseBean()

    @Serializable
    class AntiBean(
        val tbs: String? = null,
        @SerialName("ifpost")
        val ifPost: String? = null,
        @SerialName("forbid_flag")
        val forbidFlag: String? = null,
        @SerialName("forbid_info")
        val forbidInfo: String? = null,
    ) : BaseBean()

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    class UserBean(
        var id: String? = null,
        var name: String? = null,
        @SerialName("name_show")
        @JsonNames("nick")
        var nameShow: String? = null,
        @Serializable(with = PortraitSerializer::class)
        var portrait: String? = null,
    ) : BaseBean()

    @Serializable
    class PageBean(
        @SerialName("page_size")
        var pageSize: String? = null,
        var offset: String? = null,
        @SerialName("current_page")
        var currentPage: String? = null,
        @SerialName("total_count")
        var totalCount: String? = null,
        @SerialName("total_page")
        var totalPage: String? = null,
        @SerialName("has_more")
        var hasMore: String? = null,
        @SerialName("has_prev")
        var hasPrev: String? = null,
        @SerialName("cur_good_id")
        var curGoodId: String? = null,
    ) : BaseBean()

    @Serializable
    class ThreadBean(
        var id: String? = null,
        var tid: String? = null,
        var title: String? = null,
        @SerialName("reply_num")
        var replyNum: String? = null,
        @SerialName("view_num")
        var viewNum: String? = null,
        @SerialName("last_time")
        var lastTime: String? = null,
        @SerialName("last_time_int")
        var lastTimeInt: String? = null,
        @SerialName("create_time")
        var createTime: String? = null,
        @SerialName("agree_num")
        var agreeNum: String? = null,
        @SerialName("is_top")
        var isTop: String? = null,
        @SerialName("is_good")
        var isGood: String? = null,
        @SerialName("is_ntitle")
        var isNoTitle: String? = null,
        @SerialName("author_id")
        var authorId: String? = null,
        @SerialName("video_info")
        var videoInfo: VideoInfoBean? = null,
        @Serializable(with = MediaListSerializer::class)
        var media: List<MediaInfoBean>? = null,
        @SerialName("abstract")
        var abstractBeans: List<AbstractBean?>? = null,
    ) : BaseBean() {
        @Transient
        private var abstractString: String? = null

        fun setCreateTime(createTime: String?): ThreadBean {
            this.createTime = createTime
            return this
        }

        fun setMedia(media: List<MediaInfoBean>?): ThreadBean {
            this.media = media
            return this
        }

        fun setVideoInfo(videoInfo: VideoInfoBean?): ThreadBean {
            this.videoInfo = videoInfo
            return this
        }

        fun setId(id: String?): ThreadBean {
            this.id = id
            return this
        }

        fun setTid(tid: String?): ThreadBean {
            this.tid = tid
            return this
        }

        fun setTitle(title: String?): ThreadBean {
            this.title = title
            return this
        }

        fun setReplyNum(replyNum: String?): ThreadBean {
            this.replyNum = replyNum
            return this
        }

        fun setViewNum(viewNum: String?): ThreadBean {
            this.viewNum = viewNum
            return this
        }

        fun setLastTime(lastTime: String?): ThreadBean {
            this.lastTime = lastTime
            return this
        }

        fun setLastTimeInt(lastTimeInt: String?): ThreadBean {
            this.lastTimeInt = lastTimeInt
            return this
        }

        fun setAgreeNum(agreeNum: String?): ThreadBean {
            this.agreeNum = agreeNum
            return this
        }

        fun setIsTop(isTop: String?): ThreadBean {
            this.isTop = isTop
            return this
        }

        fun setIsGood(isGood: String?): ThreadBean {
            this.isGood = isGood
            return this
        }

        fun setIsNoTitle(isNoTitle: String?): ThreadBean {
            this.isNoTitle = isNoTitle
            return this
        }

        fun setAuthorId(authorId: String?): ThreadBean {
            this.authorId = authorId
            return this
        }

        fun getAbstractString(): String? {
            if (abstractString != null) {
                return abstractString
            }
            if (abstractBeans != null) {
                val stringBuilder = StringBuilder()
                for (abstractBean in abstractBeans ?: emptyList()) {
                    if (abstractBean == null) continue
                    stringBuilder.append(abstractBean.text)
                }
                return stringBuilder.toString()
            }
            return null
        }

        fun setAbstractString(abstractString: String?): ThreadBean {
            this.abstractString = abstractString
            return this
        }

        fun setAbstractBeans(abstractBeans: List<AbstractBean?>?): ThreadBean {
            this.abstractBeans = abstractBeans
            return this
        }
    }

    @Serializable
    class AbstractBean(
        val type: String = "",
        val text: String = "",
    ) : BaseBean()

    @Serializable
    class MediaInfoBean(
        var type: String? = null,
        @SerialName("show_original_btn")
        var showOriginalBtn: String? = null,
        @SerialName("is_long_pic")
        var isLongPic: String? = null,
        @SerialName("is_gif")
        var isGif: String? = null,
        @SerialName("big_pic")
        var bigPic: String? = null,
        @SerialName("dynamic_pic")
        var dynamicPic: String? = null,
        @SerialName("src_pic")
        var srcPic: String? = null,
        @SerialName("post_id")
        var postId: String? = null,
        @SerialName("origin_pic")
        var originPic: String? = null,
    ) : BaseBean() {

        fun setOriginPic(originPic: String?): MediaInfoBean {
            this.originPic = originPic
            return this
        }

        fun setType(type: String?): MediaInfoBean {
            this.type = type
            return this
        }

        fun setShowOriginalBtn(showOriginalBtn: String?): MediaInfoBean {
            this.showOriginalBtn = showOriginalBtn
            return this
        }

        fun setIsLongPic(isLongPic: String?): MediaInfoBean {
            this.isLongPic = isLongPic
            return this
        }

        fun setBigPic(bigPic: String?): MediaInfoBean {
            this.bigPic = bigPic
            return this
        }

        fun setSrcPic(srcPic: String?): MediaInfoBean {
            this.srcPic = srcPic
            return this
        }

        fun setIsGif(isGif: String?): MediaInfoBean {
            this.isGif = isGif
            return this
        }

        fun setPostId(postId: String?): MediaInfoBean {
            this.postId = postId
            return this
        }
    }

    @Serializable
    class VideoInfoBean(
        @SerialName("video_url")
        var videoUrl: String? = null,
        @SerialName("thumbnail_url")
        val thumbnailUrl: String? = null,
        @SerialName("origin_video_url")
        val originVideoUrl: String? = null,
    ) : BaseBean() {
        fun setVideoUrl(videoUrl: String?): VideoInfoBean {
            this.videoUrl = videoUrl
            return this
        }
    }
}
