package com.huanchengfly.tieba.post.ui.page.main.explore.hot

import android.graphics.Typeface
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.hasAgree
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.ui.common.theme.compose.BebasFontFamily
import com.huanchengfly.tieba.post.ui.common.theme.compose.BadgeHotBackground
import com.huanchengfly.tieba.post.ui.common.theme.compose.BadgeNewBackground
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankGoldDark
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankGoldLight
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankOrangeDark
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankOrangeLight
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankRedDark
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankRedLight
import com.huanchengfly.tieba.post.ui.common.theme.compose.White
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotTopicDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotTopicListPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Container
import com.huanchengfly.tieba.post.ui.widgets.compose.FeedCard
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.ProvideContentColor
import com.huanchengfly.tieba.post.ui.widgets.compose.TiebaPullToRefreshBox
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalGrid
import com.huanchengfly.tieba.post.ui.widgets.compose.items
import com.huanchengfly.tieba.post.ui.widgets.compose.itemsIndexed
import com.huanchengfly.tieba.post.utils.LazyListImagePreloadEffect
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString
import com.huanchengfly.tieba.post.utils.url
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph

@Destination<RootGraph>
@Composable
fun HotPage(
    viewModel: HotViewModel = pageViewModel()
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(HotUiIntent.Load)
        viewModel.initialized = true
    }
    onGlobalEvent<GlobalEvent.Refresh>(
        filter = { it.key == "hot" }
    ) {
        viewModel.send(HotUiIntent.Load)
    }
    val navigator = LocalNavigator.current
    val isLoading by viewModel.uiState.collectPartialAsState(
        prop1 = HotUiState::isRefreshing,
        initial = false
    )
    val topicList by viewModel.uiState.collectPartialAsState(
        prop1 = HotUiState::topicList,
        initial = emptyList()
    )
    val threadList by viewModel.uiState.collectPartialAsState(
        prop1 = HotUiState::threadList,
        initial = emptyList()
    )
    val tabList by viewModel.uiState.collectPartialAsState(
        prop1 = HotUiState::tabList,
        initial = emptyList()
    )
    val currentTabCode by viewModel.uiState.collectPartialAsState(
        prop1 = HotUiState::currentTabCode,
        initial = "all"
    )
    val isLoadingThreadList by viewModel.uiState.collectPartialAsState(
        prop1 = HotUiState::isLoadingThreadList,
        initial = false
    )

    val lazyListState = rememberLazyListState()
    val headerItemCount = remember(topicList.isNotEmpty(), threadList.isNotEmpty(), tabList.isNotEmpty()) {
        (if (topicList.isNotEmpty()) 3 else 0) + (if (threadList.isNotEmpty()) (if (tabList.isNotEmpty()) 1 else 0) + 1 else 0)
    }

    LazyListImagePreloadEffect(
        state = lazyListState,
        items = if (isLoadingThreadList) emptyList() else threadList,
        preloadAhead = 5,
        itemOffset = headerItemCount,
        extractUrls = { it.get { media }.map { m -> m.url } }
    )

    val onClick = remember(navigator) {
        { it: ThreadInfo ->
            navigator.navigate(
                ThreadPageDestination(
                    threadId = it.threadId.takeIf { tid -> tid != 0L } ?: it.id,
                    forumId = it.forumId.takeIf { fid -> fid != 0L }
                        ?: it.forumInfo?.id?.takeIf { fid -> fid != 0L },
                    threadInfo = it
                )
            )
        }
    }
    val onClickReply = remember(navigator) {
        { it: ThreadInfo ->
            navigator.navigate(
                ThreadPageDestination(
                    threadId = it.threadId.takeIf { tid -> tid != 0L } ?: it.id,
                    forumId = it.forumId.takeIf { fid -> fid != 0L }
                        ?: it.forumInfo?.id?.takeIf { fid -> fid != 0L },
                    threadInfo = it,
                    scrollToReply = true
                )
            )
        }
    }
    val onAgree = remember(viewModel) {
        { it: ThreadInfo ->
            viewModel.send(
                HotUiIntent.Agree(
                    threadId = it.threadId,
                    postId = it.firstPostId,
                    hasAgree = it.hasAgree
                )
            )
        }
    }
    val onClickForum = remember(navigator) {
        { it: SimpleForum -> navigator.navigate(ForumPageDestination(it.name)) }
    }
    val onClickUser = remember(navigator) {
        { it: User -> navigator.navigate(UserProfilePageDestination(it.id)) }
    }

    TiebaPullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = { viewModel.send(HotUiIntent.Load) },
    ) {
        MyLazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxWidth(),
        ) {
            if (topicList.isNotEmpty()) {
                item(key = "TopicHeader", contentType = "TopicHeader") {
                    Container {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .padding(horizontal = 16.dp)
                        ) { ChipHeader(text = stringResource(id = R.string.hot_topic_rank)) }
                    }
                }
                item(key = "TopicList", contentType = "TopicList") {
                    Container {
                        VerticalGrid(
                            column = 2,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            itemsIndexed(
                                items = topicList,
                            ) { index, item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            navigator.navigate(
                                                HotTopicDetailPageDestination(
                                                    topicId = item.get { topicId },
                                                    topicName = item.get { topicName },
                                                )
                                            )
                                        }
                                        .padding(vertical = 8.dp)
                                ) {
                                    val isNight = ExtendedTheme.colors.isNightMode
                                    Text(
                                        text = "${index + 1}",
                                        fontWeight = FontWeight.Bold,
                                        color = when (index) {
                                            0 -> if (isNight) RankRedDark else RankRedLight
                                            1 -> if (isNight) RankOrangeDark else RankOrangeLight
                                            2 -> if (isNight) RankGoldDark else RankGoldLight
                                            else -> MaterialTheme.colorScheme.onBackground.copy(
                                                0.74f
                                            )
                                        },
                                        fontFamily = BebasFontFamily,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                    Text(
                                        text = item.get { topicName },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    when (item.get { tag }) {
                                        2 -> Text(
                                            text = stringResource(id = R.string.topic_tag_hot),
                                            fontSize = 10.sp,
                                            color = White,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(BadgeHotBackground)
                                                .padding(vertical = 2.dp, horizontal = 4.dp)
                                        )

                                        1 -> Text(
                                            text = stringResource(id = R.string.topic_tag_new),
                                            fontSize = 10.sp,
                                            color = White,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(BadgeNewBackground)
                                                .padding(vertical = 2.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                            item {
                                ProvideContentColor(color = ExtendedTheme.colors.primary) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                navigator.navigate(HotTopicListPageDestination)
                                            }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.tip_more_topic),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "TopicDivider", contentType = "Divider") {
                    Container {
                        VerticalDivider(
                            modifier = Modifier
                                .padding(top = 16.dp, bottom = 8.dp)
                                .padding(horizontal = 16.dp),
                            thickness = 2.dp
                        )
                    }
                }
            }
            if (threadList.isNotEmpty()) {
                if (tabList.isNotEmpty()) {
                    item(key = "ThreadTabs", contentType = "ThreadTabs") {
                        Container {
                            VerticalGrid(
                                column = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ExtendedTheme.colors.background)
                                    .padding(vertical = 8.dp)
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                item {
                                    ThreadListTab(
                                        text = stringResource(id = R.string.tab_all_hot_thread),
                                        selected = currentTabCode == "all",
                                        onSelected = {
                                            viewModel.send(
                                                HotUiIntent.RefreshThreadList(
                                                    "all"
                                                )
                                            )
                                        }
                                    )
                                }
                                items(tabList) {
                                    ThreadListTab(
                                        text = it.get { tabName },
                                        selected = currentTabCode == it.get { tabCode },
                                        onSelected = {
                                            viewModel.send(
                                                HotUiIntent.RefreshThreadList(
                                                    it.get { tabCode })
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "ThreadListTip", contentType = "ThreadListTip") {
                    Container(
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.hot_thread_rank_rule),
                            color = ExtendedTheme.colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                        )
                    }
                }
                if (isLoadingThreadList) {
                    items(
                        count = 10,
                        key = { "HotThreadPlaceholder_$it" },
                        contentType = { "HotThreadPlaceholder" }
                    ) { ThreadListItemPlaceholder() }
                } else {
                    itemsIndexed(
                        items = threadList,
                        key = { index, item ->
                            val normalizedId = item.get { threadId.takeIf { it != 0L } ?: id }
                            if (normalizedId != 0L) "Thread_$normalizedId" else "Thread_0_$index"
                        },
                        contentType = { _, item ->
                            when {
                                item.get { videoInfo } != null -> "HotThreadVideo"
                                item.get { media.size } == 1 -> "HotThreadSingleMedia"
                                item.get { media.size } > 1 -> "HotThreadMultiMedia"
                                else -> "HotThreadPlainText"
                            }
                        }
                    ) { index, item ->
                        Container {
                            FeedCard(
                                item = item,
                                onClick = onClick,
                                onClickReply = onClickReply,
                                onAgree = onAgree,
                                onClickForum = onClickForum,
                                onClickUser = onClickUser,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val isNight = ExtendedTheme.colors.isNightMode
                                    val color = when (index) {
                                        0 -> if (isNight) RankRedDark else RankRedLight
                                        1 -> if (isNight) RankOrangeDark else RankOrangeLight
                                        2 -> if (isNight) RankGoldDark else RankGoldLight
                                        else -> MaterialTheme.colorScheme.onBackground.copy(
                                            0.74f
                                        )
                                    }
                                    Text(
                                        text = "${index + 1}",
                                        color = color,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    Text(
                                        text = stringResource(
                                            id = R.string.hot_num,
                                            item.get { hotNum }.getShortNumString()
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = color
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadListItemPlaceholder() {
    Row(modifier = Modifier.padding(all = 16.dp)) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "1",
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = ExtendedTheme.colors.background,
                modifier = Modifier
                    .padding(top = 3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .wrapContentSize()
                    .placeholder(visible = true)
                    .padding(vertical = 1.dp, horizontal = 4.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "",
                    modifier = Modifier
                        .fillMaxWidth()
                        .placeholder(visible = true)
                )
                Text(
                    text = stringResource(id = R.string.hot_num, "666"),
                    style = MaterialTheme.typography.bodySmall,
                    color = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier.placeholder(visible = true)
                )
            }
        }
    }
}

@Composable
private fun ThreadListTab(
    text: String,
    selected: Boolean,
    onSelected: () -> Unit
) {
    val textColor by animateColorAsState(targetValue = if (selected) ExtendedTheme.colors.onAccent else ExtendedTheme.colors.onChip)
    val backgroundColor by animateColorAsState(targetValue = if (selected) ExtendedTheme.colors.primary else ExtendedTheme.colors.chip)
    Text(
        text = text,
        textAlign = TextAlign.Center,
        color = textColor,
        maxLines = 1,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(100))
            .background(backgroundColor)
            .clickable(onClick = onSelected)
            .padding(vertical = 4.dp),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
    )
}


@Composable
private fun ChipHeader(
    text: String,
    invert: Boolean = false,
    modifier: Modifier = Modifier
) {
    Text(
        color = if (invert) MaterialTheme.colorScheme.onSecondary else ExtendedTheme.colors.onChip,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(100))
            .then(modifier)
            .background(color = if (invert) MaterialTheme.colorScheme.secondary else ExtendedTheme.colors.chip)
            .padding(horizontal = 16.dp, vertical = 4.dp)
    )
}