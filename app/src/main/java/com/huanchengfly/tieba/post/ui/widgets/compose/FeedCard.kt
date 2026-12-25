package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.OriginThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.PostInfoList
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.bawuType
import com.huanchengfly.tieba.post.api.models.protos.abstractText
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.thread.UserNameText
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.EmoticonUtil.emoticonString
import com.huanchengfly.tieba.post.utils.PollVoteStore
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.TiebaUtil
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val RoundedCornerShape4 = RoundedCornerShape(4.dp)
private val RoundedCornerShape6 = RoundedCornerShape(6.dp)

@Composable
private fun UserHeader(
    user: ImmutableHolder<User>,
    time: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val contentColor = LocalContentColor.current
    val avatarUrl = remember(user) { user.get { StringUtil.getAvatarUrl(portrait) } }
    val userName = remember(user, context, contentColor) {
        user.get {
            StringUtil.getUsernameAnnotatedString(
                context = context,
                username = name,
                nickname = nameShow,
                color = contentColor
            )
        }
    }
    val userLevel = remember(user) { user.get { level_id } }
    val bawuType = remember(user) { user.get { bawuType } }
    val ipAddress = remember(user) { user.get { ip_address } }
    val descText = remember(time, ipAddress, context) {
        val relativeTime = DateTimeUtils.getRelativeTimeString(
            context,
            time.toLong()
        )
        if (ipAddress.isNotBlank()) {
            "$relativeTime  ${resources.getString(R.string.text_ip_location, ipAddress)}"
        } else {
            relativeTime
        }
    }
    UserHeader(
        avatar = {
            Avatar(
                data = avatarUrl,
                size = Sizes.Small,
                contentDescription = null
            )
        },
        name = {
            UserNameText(
                userName = userName,
                userLevel = userLevel,
                bawuType = bawuType
            )
        },
        onClick = onClick,
        desc = {
            Text(text = descText)
        },
        content = content,
        modifier = modifier
    )
}

@Composable
fun UserHeader(
    name: String,
    nameShow: String,
    portrait: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    time: Int? = null,
    ip: String? = null,
    content: @Composable RowScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val contentColor = LocalContentColor.current
    val avatarUrl = remember(portrait) { StringUtil.getAvatarUrl(portrait) }
    val userName = remember(name, nameShow, context, contentColor) {
        StringUtil.getUsernameAnnotatedString(
            context = context,
            username = name,
            nickname = nameShow,
            color = contentColor
        )
    }
    val descText = remember(time, ip, context) {
        val relativeTime = time?.let {
            DateTimeUtils.getRelativeTimeString(
                context,
                it.toString()
            )
        }.orEmpty()
        val ipStr = ip.orEmpty()
        if (ipStr.isNotBlank()) {
            if (relativeTime.isNotEmpty()) "$relativeTime  ${resources.getString(R.string.text_ip_location, ipStr)}"
            else resources.getString(R.string.text_ip_location, ipStr)
        } else {
            relativeTime
        }
    }
    UserHeader(
        avatar = {
            Avatar(
                data = avatarUrl,
                size = Sizes.Small,
                contentDescription = null
            )
        },
        name = {
            Text(
                text = userName,
                color = ExtendedTheme.colors.text
            )
        },
        onClick = onClick,
        desc = (@Composable {
            Text(text = descText)
        }).takeIf { time != null || !ip.isNullOrBlank() },
        content = content,
        modifier = modifier
    )
}

@Composable
fun UserHeader(
    nameProvider: () -> String,
    nameShowProvider: () -> String,
    portraitProvider: () -> String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    timeProvider: (() -> Int)? = null,
    ipProvider: (() -> String)? = null,
    content: @Composable RowScope.() -> Unit = {},
) {
    UserHeader(
        name = nameProvider(),
        nameShow = nameShowProvider(),
        portrait = portraitProvider(),
        onClick = onClick,
        modifier = modifier,
        time = timeProvider?.invoke(),
        ip = ipProvider?.invoke(),
        content = content
    )
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    header: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
    action: @Composable (ColumnScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val baseModifier = remember(onClick != null, action != null, contentPadding) {
        (if (onClick != null) Modifier.clickable { currentOnClick?.invoke() } else Modifier)
            .then(if (action != null) Modifier.padding(top = 16.dp) else Modifier.padding(vertical = 16.dp))
            .padding(contentPadding)
    }

    Column(
        modifier = Modifier.graphicsLayer().then(baseModifier).then(modifier)
    ) {
        header()
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            content()
        }
        action?.invoke(this)
    }
}

@Composable
fun ThreadContent(
    modifier: Modifier = Modifier,
    title: String = "",
    abstractText: String = "",
    tabName: String = "",
    showTitle: Boolean = true,
    showAbstract: Boolean = true,
    isGood: Boolean = false,
    maxLines: Int = 5,
    highlightKeywords: ImmutableList<String> = persistentListOf(),
) {
    val accentColor = ExtendedTheme.colors.accent
    val goodTip = stringResource(id = R.string.tip_good)
    val content = remember(title, abstractText, tabName, showTitle, showAbstract, isGood, accentColor, goodTip) {
        buildAnnotatedString {
            if (showTitle) {
                withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                    if (isGood) {
                        withStyle(style = SpanStyle(color = accentColor)) {
                            append(goodTip)
                        }
                        append(" ")
                    }

                    if (tabName.isNotBlank()) {
                        append(tabName)
                        append(" | ")
                    }

                    append(title)
                }
            }
            if (showTitle && showAbstract) {
                append('\n')
            }
            if (showAbstract) {
                append(abstractText.emoticonString)
            }
        }
    }

    HighlightText(
        text = content,
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier),
        fontSize = 15.sp,
        lineSpacing = 0.8.sp,
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
        style = MaterialTheme.typography.bodyLarge,
        highlightKeywords = highlightKeywords
    )
}

@Composable
fun FeedCardPlaceholder() {
    Card(
        header = { UserHeaderPlaceholder(avatarSize = Sizes.Small) },
        content = {
            Text(
                text = "TitlePlaceholder",
                style = MaterialTheme.typography.titleMedium,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .placeholder(
                        visible = true,
                        highlight = PlaceholderHighlight.fade(),
                    )
            )

            Text(
                text = "Text",
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .placeholder(
                        visible = true,
                        highlight = PlaceholderHighlight.fade(),
                    )
            )
        },
        action = {
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(3) {
                    ActionBtnPlaceholder(
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    )
}

@Composable
fun ForumInfoChip(
    imageUriProvider: () -> String?,
    nameProvider: () -> String,
    onClick: () -> Unit,
) {
    val imageUri = imageUriProvider()
    val name = nameProvider()
    Row(
        modifier = Modifier
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape4)
            .background(color = ExtendedTheme.colors.chip)
            .clickable(onClick = onClick)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        imageUri?.let {
            Avatar(
                data = imageUri,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f),
                shape = RoundedCornerShape4
            )
        }
        Text(
            text = stringResource(id = R.string.title_forum_name, name),
            style = MaterialTheme.typography.bodyMedium,
            color = ExtendedTheme.colors.onChip,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun ThreadForumInfo(
    item: ImmutableHolder<ThreadInfo>,
    onClick: (SimpleForum) -> Unit,
) {
    val hasForumInfo = remember(item) { item.isNotNull { forumInfo } }
    if (hasForumInfo) {
        val forumInfo = remember(item) { item.getImmutable { forumInfo!! } }
        ThreadForumInfo(
            forumName = forumInfo.get { name },
            forumAvatar = forumInfo.get { avatar },
            onClick = { onClick(forumInfo.get()) }
        )
    }
}

@Composable
private fun ThreadForumInfo(
    forumName: String,
    forumAvatar: String?,
    onClick: () -> Unit,
) {
    val hasForum = remember(forumName) { forumName.isNotBlank() }
    if (hasForum) {
        ForumInfoChip(
            imageUriProvider = { forumAvatar },
            nameProvider = { forumName },
            onClick = onClick
        )
    }
}

@Composable
fun FeedCard(
    item: ImmutableHolder<ThreadInfo>,
    onClick: (ThreadInfo) -> Unit,
    onAgree: (ThreadInfo) -> Unit,
    modifier: Modifier = Modifier,
    onClickReply: (ThreadInfo) -> Unit = {},
    onClickUser: (User) -> Unit = {},
    onClickForum: (SimpleForum) -> Unit = {},
    onClickOriginThread: (OriginThreadInfo) -> Unit = {},
    dislikeAction: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnAgree by rememberUpdatedState(onAgree)
    val currentOnClickReply by rememberUpdatedState(onClickReply)
    val currentOnClickUser by rememberUpdatedState(onClickUser)
    val currentOnClickForum by rememberUpdatedState(onClickForum)
    val currentOnClickOriginThread by rememberUpdatedState(onClickOriginThread)

    val onCardClick = remember(item) { { currentOnClick(item.get()) } }
    val onCardReply = remember(item) { { currentOnClickReply(item.get()) } }
    val onCardAgree = remember(item) { { currentOnAgree(item.get()) } }
    val onCardShare = remember(item, context) {
        {
            val threadId = item.get { if (threadId != 0L) threadId else id }
            val title = item.get { title }.ifBlank { null }
            TiebaUtil.shareText(context, "https://tieba.baidu.com/p/$threadId", title)
        }
    }
    val onCardOriginThread = remember(item) {
        { info: OriginThreadInfo -> currentOnClickOriginThread(info) }
    }
    val onCardForum = remember(item) {
        { forum: SimpleForum -> currentOnClickForum(forum) }
    }

    val author = remember(item) { item.getNullableImmutable { author } }
    val onHeaderUserClick = remember(author) {
        author?.let { auth -> { currentOnClickUser(auth.get()) } } ?: {}
    }

    val threadTitle = remember(item) { item.get { title } }
    val threadAbstract = remember(item) { item.get { abstractText } }
    val threadTabName = remember(item) { item.get { tabName } }
    val showTitle = remember(item, threadTitle) { item.get { isNoTitle != 1 } && threadTitle.isNotBlank() }
    val showAbstract = remember(threadAbstract) { threadAbstract.isNotBlank() }
    val isGood = remember(item) { item.get { isGood == 1 } }

    val originThreadInfo = remember(item) {
        if (item.get { is_share_thread } == 1) item.getNullableImmutable { origin_thread_info } else null
    }

    val cardThreadId = remember(item) { item.get { if (threadId != 0L) threadId else id } }
    val forumId = remember(item) { item.get { forumId } }
    val lastTimeInt = remember(item) { item.get { lastTimeInt } }

    val shareNum = remember(item) { item.get { shareNum } }
    val replyNum = remember(item) { item.get { replyNum } }
    val hasAgree = remember(item) { item.get { agree?.hasAgree == 1 } }
    val agreeNum = remember(item) { item.get { agreeNum } }

    var localPollInfo by remember(item) {
        mutableStateOf(PollVoteStore.get(cardThreadId, item.get { poll_info }))
    }

    Card(
        header = {
            author?.let {
                UserHeader(
                    user = it,
                    time = lastTimeInt,
                    onClick = onHeaderUserClick,
                ) { dislikeAction() }
            }
        },
        content = {
            ThreadContent(
                title = threadTitle,
                abstractText = threadAbstract,
                tabName = threadTabName,
                showTitle = showTitle,
                showAbstract = showAbstract,
                isGood = isGood,
            )

            ThreadMedia(
                item = item,
            )

            originThreadInfo?.let {
                val onOriginCardClick = remember(it) {
                    { onCardOriginThread(it.get()) }
                }
                OriginThreadCard(
                    originThreadInfo = it,
                    modifier = Modifier
                        .clip(RoundedCornerShape6)
                        .background(ExtendedTheme.colors.floorCard)
                        .clickable(onClick = onOriginCardClick)
                        .padding(16.dp)
                )
            }

            localPollInfo?.takeIf { it.options.isNotEmpty() }?.let { poll ->
                VoteCard(
                    pollInfo = poll,
                    threadId = cardThreadId,
                    forumId = forumId,
                    onVoteSuccess = { newPoll -> localPollInfo = newPoll },
                )
            }

            ThreadForumInfo(item = item, onClick = onCardForum)
        },
        action = {
            Row(modifier = Modifier.fillMaxWidth()) {
                ThreadShareBtn(
                    shareNum = shareNum,
                    onClick = onCardShare,
                    modifier = Modifier.weight(1f)
                )

                ThreadReplyBtn(
                    replyNum = replyNum,
                    onClick = onCardReply,
                    modifier = Modifier.weight(1f)
                )

                ThreadAgreeBtn(
                    hasAgree = hasAgree,
                    agreeNum = agreeNum,
                    onClick = onCardAgree,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        onClick = onCardClick,
        modifier = modifier,
    )
}

@Composable
fun FeedCard(
    item: ImmutableHolder<PostInfoList>,
    onClick: (PostInfoList) -> Unit,
    onAgree: (PostInfoList) -> Unit,
    modifier: Modifier = Modifier,
    onClickReply: (PostInfoList) -> Unit = {},
    onClickUser: (id: Long) -> Unit = {},
    onClickForum: (name: String) -> Unit = {},
    onClickOriginThread: (OriginThreadInfo) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnAgree by rememberUpdatedState(onAgree)
    val currentOnClickReply by rememberUpdatedState(onClickReply)
    val currentOnClickUser by rememberUpdatedState(onClickUser)
    val currentOnClickForum by rememberUpdatedState(onClickForum)
    val currentOnClickOriginThread by rememberUpdatedState(onClickOriginThread)

    val onCardClick = remember(item) { { currentOnClick(item.get()) } }
    val onCardReply = remember(item) { { currentOnClickReply(item.get()) } }
    val onCardAgree = remember(item) { { currentOnAgree(item.get()) } }
    val onCardUser = remember(item) { { currentOnClickUser(item.get { user_id }) } }
    val onCardForum = remember(item) { { currentOnClickForum(item.get { forum_name }) } }
    val onCardShare = remember(item, context) {
        {
            val threadId = item.get { thread_id }
            val title = item.get { title }.ifBlank { null }
            TiebaUtil.shareText(context, "https://tieba.baidu.com/p/$threadId", title)
        }
    }
    val onCardOriginThread = remember(item) {
        { it: OriginThreadInfo -> currentOnClickOriginThread(it) }
    }

    val userName = remember(item) { item.get { user_name } }
    val nameShow = remember(item) { item.get { name_show } }
    val userPortrait = remember(item) { item.get { user_portrait } }
    val createTime = remember(item) { item.get { create_time } }
    val ip = remember(item) { item.get { ip } }

    val threadTitle = remember(item) { item.get { title } }
    val threadAbstract = remember(item) { item.get { abstractText } }
    val showTitle = remember(item, threadTitle) { item.get { is_ntitle != 1 } && threadTitle.isNotBlank() }
    val showAbstract = remember(threadAbstract) { threadAbstract.isNotBlank() }

    val forumId = remember(item) { item.get { forum_id } }
    val forumName = remember(item) { item.get { forum_name } }
    val pfcThreadId = remember(item) { item.get { thread_id } }
    val medias = remember(item) { item.getImmutableList { media } }
    val videoInfo = remember(item) { item.getNullableImmutable { video_info } }

    val originThreadInfo = remember(item) {
        if (item.get { is_share_thread } == 1) item.getNullableImmutable { origin_thread_info } else null
    }

    val shareNum = remember(item) { item.get { share_num }.toLong() }
    val replyNum = remember(item) { item.get { reply_num } }
    val hasAgree = remember(item) { item.get { agree?.hasAgree == 1 } }
    val agreeNum = remember(item) { item.get { agree_num } }

    var localPollInfo by remember(item) {
        mutableStateOf(PollVoteStore.get(pfcThreadId, item.get { poll_info }))
    }

    Card(
        header = {
            UserHeader(
                name = userName,
                nameShow = nameShow,
                portrait = userPortrait,
                time = createTime,
                ip = ip,
                onClick = onCardUser,
            )
        },
        content = {
            ThreadContent(
                title = threadTitle,
                abstractText = threadAbstract,
                showTitle = showTitle,
                showAbstract = showAbstract,
            )

            ThreadMedia(
                forumId = forumId,
                forumName = forumName,
                threadId = pfcThreadId,
                medias = medias,
                videoInfo = videoInfo
            )

            originThreadInfo?.let {
                val onOriginCardClick = remember(it) {
                    { onCardOriginThread(it.get()) }
                }
                OriginThreadCard(
                    originThreadInfo = it,
                    modifier = Modifier
                        .clip(RoundedCornerShape6)
                        .background(ExtendedTheme.colors.floorCard)
                        .clickable(onClick = onOriginCardClick)
                        .padding(16.dp)
                )
            }

            localPollInfo?.takeIf { it.options.isNotEmpty() }?.let { poll ->
                VoteCard(
                    pollInfo = poll,
                    threadId = pfcThreadId,
                    forumId = forumId,
                    onVoteSuccess = { newPoll -> localPollInfo = newPoll },
                )
            }

            ThreadForumInfo(
                forumName = forumName,
                forumAvatar = null,
                onClick = onCardForum
            )
        },
        action = {
            Row(modifier = Modifier.fillMaxWidth()) {
                ThreadShareBtn(
                    shareNum = shareNum,
                    onClick = onCardShare,
                    modifier = Modifier.weight(1f)
                )

                ThreadReplyBtn(
                    replyNum = replyNum,
                    onClick = onCardReply,
                    modifier = Modifier.weight(1f)
                )

                ThreadAgreeBtn(
                    hasAgree = hasAgree,
                    agreeNum = agreeNum,
                    onClick = onCardAgree,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        onClick = onCardClick,
        modifier = modifier,
    )
}

@Preview("FeedCardPreview")
@Composable
fun FeedCardPreview() {
    FeedCard(
        item = wrapImmutable(
            ThreadInfo(
                title = "预览",
                author = User(),
                lastTimeInt = (System.currentTimeMillis() / 1000).toInt()
            )
        ),
        onClick = {},
        onAgree = {},
        modifier = Modifier.background(ExtendedTheme.colors.card)
    )
}
