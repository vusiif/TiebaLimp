package com.huanchengfly.tieba.post.api.models

import com.huanchengfly.tieba.post.api.adapters.PortraitSerializer
import com.huanchengfly.tieba.post.api.adapters.UserPostContentListSerializer
import com.huanchengfly.tieba.post.models.BaseBean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class UserPostBean(
    @SerialName("error_code")
    val errorCode: String? = null,
    @SerialName("error_msg")
    val errorMsg: String? = null,
    @SerialName("hide_post")
    val hidePost: String? = null,
    @SerialName("post_list")
    val postList: List<PostBean>? = null,
) : BaseBean() {

    @Serializable
    class AgreeBean(
        @SerialName("agree_num")
        val agreeNum: String? = null,
        @SerialName("disagree_num")
        val disagreeNum: String? = null,
        @SerialName("diff_agree_num")
        val diffAgreeNum: String? = null,
        @SerialName("has_agree")
        val hasAgree: String? = null,
    )

    @Serializable
    class PostBean(
        val agree: AgreeBean? = null,
        @SerialName("forum_id")
        val forumId: String? = null,
        @SerialName("thread_id")
        val threadId: String? = null,
        @SerialName("post_id")
        val postId: String? = null,
        @SerialName("is_thread")
        val isThread: String? = null,
        @SerialName("create_time")
        val createTime: String? = null,
        @SerialName("is_ntitle")
        val isNoTitle: String? = null,
        @SerialName("forum_name")
        val forumName: String? = null,
        val title: String? = null,
        @SerialName("user_name")
        val userName: String? = null,
        @SerialName("is_post_deleted")
        val isPostDeleted: String? = null,
        @SerialName("reply_num")
        val replyNum: String? = null,
        @SerialName("freq_num")
        val freqNum: String? = null,
        @SerialName("user_id")
        val userId: String? = null,
        @SerialName("name_show")
        val nameShow: String? = null,
        @Serializable(with = PortraitSerializer::class)
        @SerialName("user_portrait")
        val userPortrait: String? = null,
        @SerialName("post_type")
        val postType: String? = null,
        @Serializable(with = UserPostContentListSerializer::class)
        val content: List<ContentBean>? = null,
        @SerialName("abstract")
        val abstracts: List<PostContentBean>? = null,
    )

    @Serializable
    class ContentBean(
        @SerialName("post_content")
        var postContent: List<PostContentBean>? = null,
        @SerialName("create_time")
        var createTime: String? = null,
        @SerialName("post_id")
        var postId: String? = null,
    ) {
        fun setCreateTime(createTime: String?): ContentBean {
            this.createTime = createTime
            return this
        }

        fun setPostId(postId: String?): ContentBean {
            this.postId = postId
            return this
        }

        fun setPostContent(postContent: List<PostContentBean>?): ContentBean {
            this.postContent = postContent
            return this
        }

        companion object {
            fun createContentBean(content: String?): ContentBean {
                val list: MutableList<PostContentBean> = ArrayList()
                list.add(
                    PostContentBean()
                        .setType("0")
                        .setText(content)
                )
                return ContentBean()
                    .setPostContent(list)
                    .setCreateTime(null)
                    .setPostId(null)
            }
        }
    }

    @Serializable
    class PostContentBean(
        var type: String? = null,
        var text: String? = null,
    ) {
        fun setType(type: String?): PostContentBean {
            this.type = type
            return this
        }

        fun setText(text: String?): PostContentBean {
            this.text = text
            return this
        }
    }
}
