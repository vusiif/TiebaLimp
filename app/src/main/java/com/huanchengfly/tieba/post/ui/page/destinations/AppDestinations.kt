package com.huanchengfly.tieba.post.ui.page.destinations

import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.components.ThreadInfoSerializer
import com.huanchengfly.tieba.post.components.ThreadPageExtraCodec
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageExtra
import kotlinx.serialization.Serializable

interface AppDestination

@Serializable
data object MainPageDestination : AppDestination

@Serializable
data object MonetTestPageDestination : AppDestination

@Serializable
data class CopyTextDialogPageDestination(
    val text: String,
) : AppDestination

@Serializable
data class ForumPageDestination(
    val forumName: String,
) : AppDestination

@Serializable
data class ForumDetailPageDestination(
    val forumId: Long,
) : AppDestination

@Serializable
data class ForumRuleDetailPageDestination(
    val forumId: Long,
) : AppDestination

@Serializable
data class ForumSearchPostPageDestination(
    val forumName: String,
    val forumId: Long,
) : AppDestination

@Serializable
data object HistoryPageDestination : AppDestination

@Serializable
data class HotTopicDetailPageDestination(
    val topicId: Long,
    val topicName: String,
) : AppDestination

@Serializable
data object HotTopicListPageDestination : AppDestination

@Serializable
data object LoginPageDestination : AppDestination

@Serializable
data object HotPageDestination : AppDestination

@Serializable
data class NotificationsPageDestination(
    val initialTab: Int = 0,
) : AppDestination

@Serializable
data class ReplyPageDestination(
    val forumId: Long,
    val forumName: String,
    val threadId: Long,
    val postId: Long? = null,
    val subPostId: Long? = null,
    val replyUserId: Long? = null,
    val replyUserName: String? = null,
    val replyUserPortrait: String? = null,
    val tbs: String? = null,
) : AppDestination

@Serializable
data object SearchPageDestination : AppDestination

@Serializable
data object SettingsPageDestination : AppDestination

@Serializable
data object AboutPageDestination : AppDestination

@Serializable
data object AccountManagePageDestination : AppDestination

@Serializable
data object BlockSettingsPageDestination : AppDestination

@Serializable
data object BlockListPageDestination : AppDestination

@Serializable
data object CustomSettingsPageDestination : AppDestination

@Serializable
data object HabitSettingsPageDestination : AppDestination

@Serializable
data object MoreSettingsPageDestination : AppDestination

@Serializable
data object OKSignSettingsPageDestination : AppDestination

@Serializable
data object AppThemePageDestination : AppDestination

@Serializable
data class SubPostsPageDestination(
    val threadId: Long,
    val forumId: Long = 0L,
    val postId: Long = 0L,
    val subPostId: Long = 0L,
    val loadFromSubPost: Boolean = false,
) : AppDestination

@Serializable
data class SubPostsSheetPageDestination(
    val threadId: Long,
    val forumId: Long = 0L,
    val postId: Long = 0L,
    val subPostId: Long = 0L,
    val loadFromSubPost: Boolean = false,
) : AppDestination

@Serializable
data class ThreadPageDestination(
    val threadId: Long,
    val forumId: Long? = null,
    val postId: Long = 0,
    val seeLz: Boolean = false,
    val sortType: Int = 0,
    val from: String = "",
    val extraJson: String? = null,
    val threadInfoKey: String? = null,
    val scrollToReply: Boolean = false,
) : AppDestination {
    fun resolveExtra(): ThreadPageExtra? =
        extraJson?.let { ThreadPageExtraCodec.decode(it) }

    fun resolveThreadInfo(): ThreadInfo? =
        threadInfoKey?.let { ThreadInfoSerializer().fromRouteString(it) }

    companion object {
        operator fun invoke(
            threadId: Long,
            forumId: Long? = null,
            postId: Long = 0,
            seeLz: Boolean = false,
            sortType: Int = 0,
            from: String = "",
            extra: ThreadPageExtra? = null,
            threadInfo: ThreadInfo? = null,
            scrollToReply: Boolean = false,
        ): ThreadPageDestination = ThreadPageDestination(
            threadId = threadId,
            forumId = forumId,
            postId = postId,
            seeLz = seeLz,
            sortType = sortType,
            from = from,
            extraJson = extra?.let { ThreadPageExtraCodec.encode(it) },
            threadInfoKey = threadInfo?.let { ThreadInfoSerializer().toRouteString(it) },
            scrollToReply = scrollToReply,
        )
    }
}

@Serializable
data class ThreadSnapshotPageDestination(
    val threadId: Long,
) : AppDestination

@Serializable
data object ThreadStorePageDestination : AppDestination

@Serializable
data class UserProfilePageDestination(
    val uid: Long,
) : AppDestination

@Serializable
data class WebViewPageDestination(
    val initialUrl: String,
) : AppDestination
