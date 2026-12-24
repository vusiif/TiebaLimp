package com.huanchengfly.tieba.post.ui.page.hottopic.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Card
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.RelateForumBean
import com.huanchengfly.tieba.post.api.models.ThreadBean
import com.huanchengfly.tieba.post.api.models.TopicInfoBean
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.getOrNull
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.Shapes
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.NetworkImage
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@OptIn(ExperimentalMaterialApi::class)
@Destination<RootGraph>
@Composable
fun HotTopicDetailPage(
    topicId: Long,
    topicName: String,
    navigator: DestinationsNavigator,
    viewModel: HotTopicDetailViewModel = pageViewModel(),
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(HotTopicDetailUiIntent.Refresh(topicId, topicName))
        viewModel.initialized = true
    }

    val isRefreshing by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::isRefreshing,
        initial = true
    )
    val isLoadingMore by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::isLoadingMore,
        initial = false
    )
    val isLoadMoreError by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::isLoadMoreError,
        initial = false
    )
    val error by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::error,
        initial = null
    )
    val topicInfo by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::topicInfo,
        initial = null
    )
    val relateForums by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::relateForums,
        initial = persistentListOf()
    )
    val threads by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::threads,
        initial = persistentListOf()
    )
    val currentPage by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::currentPage,
        initial = 1
    )
    val hasMore by viewModel.uiState.collectPartialAsState(
        prop1 = HotTopicDetailUiState::hasMore,
        initial = false
    )

    val effectiveTitle = remember(topicInfo, topicName) {
        topicInfo?.topicName?.takeIf { it.isNotBlank() } ?: topicName
    }

    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = effectiveTitle.ifBlank { stringResource(id = R.string.title_hot_topic_detail) },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.h6,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                }
            )
        }
    ) { contentPadding ->
        val onRefresh = remember(viewModel, topicId, topicName) {
            { viewModel.send(HotTopicDetailUiIntent.Refresh(topicId, topicName)) }
        }
        val onLoadMore = remember(viewModel, topicId, topicName, currentPage, threads.size) {
            {
                viewModel.send(
                    HotTopicDetailUiIntent.LoadMore(
                        topicId = topicId,
                        topicName = topicName,
                        page = currentPage + 1,
                        offset = threads.size,
                    )
                )
            }
        }
        val pullRefreshState = rememberPullRefreshState(
            refreshing = isRefreshing,
            onRefresh = onRefresh
        )
        val lazyListState = rememberLazyListState()

        StateScreen(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            isEmpty = topicInfo == null && threads.isEmpty(),
            isError = error != null && topicInfo == null,
            isLoading = isRefreshing,
            onReload = onRefresh,
            errorScreen = { ErrorScreen(error = error.getOrNull()) }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pullRefresh(pullRefreshState)
            ) {
                LoadMoreLayout(
                    isLoading = isLoadingMore,
                    isError = isLoadMoreError,
                    onLoadMore = onLoadMore,
                    onRetry = onLoadMore,
                    loadEnd = !hasMore,
                    lazyListState = lazyListState,
                    isEmpty = threads.isEmpty(),
                ) {
                    MyLazyColumn(
                        state = lazyListState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "TopicHeader") {
                            TopicHeaderCard(
                                topicInfo = topicInfo,
                                fallbackTopicName = topicName,
                            )
                        }

                        if (relateForums.isNotEmpty()) {
                            item(key = "RelateForumsHeader") {
                                Text(
                                    text = stringResource(id = R.string.title_topic_relate_forums),
                                    style = MaterialTheme.typography.subtitle1,
                                    fontWeight = FontWeight.Bold,
                                    color = ExtendedTheme.colors.text,
                                )
                            }
                            item(key = "RelateForums") {
                                RelateForumsRow(
                                    forums = relateForums,
                                    onForumClick = { forum ->
                                        if (forum.forumName.isNotBlank()) {
                                            navigator.navigate(ForumPageDestination(forum.forumName))
                                        }
                                    }
                                )
                            }
                        }

                        item(key = "RelateThreadsHeader") {
                            Text(
                                text = stringResource(id = R.string.title_topic_relate_threads),
                                style = MaterialTheme.typography.subtitle1,
                                fontWeight = FontWeight.Bold,
                                color = ExtendedTheme.colors.text,
                            )
                        }

                        if (threads.isEmpty()) {
                            item(key = "EmptyThreads") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.tip_empty_topic_threads),
                                        style = MaterialTheme.typography.body2,
                                        color = ExtendedTheme.colors.textSecondary,
                                    )
                                }
                            }
                        } else {
                            items(
                                items = threads,
                                key = { item ->
                                    val tid = item.effectiveThreadId
                                    if (tid != 0L) "Thread_$tid" else "Feed_${item.feedId}"
                                }
                            ) { thread ->
                                TopicThreadCard(
                                    item = thread,
                                    onClick = {
                                        val tid = thread.effectiveThreadId
                                        if (tid != 0L) {
                                            navigator.navigate(
                                                ThreadPageDestination(
                                                    threadId = tid,
                                                    forumId = thread.threadInfo.forumId.takeIf { it > 0L }
                                                )
                                            )
                                        }
                                    },
                                    onForumClick = {
                                        if (thread.threadInfo.forumName.isNotBlank()) {
                                            navigator.navigate(ForumPageDestination(thread.threadInfo.forumName))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                PullRefreshIndicator(
                    refreshing = isRefreshing,
                    state = pullRefreshState,
                    modifier = Modifier.align(Alignment.TopCenter),
                    backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
                    contentColor = ExtendedTheme.colors.primary,
                )
            }
        }
    }
}

@Composable
private fun TopicHeaderCard(
    topicInfo: TopicInfoBean?,
    fallbackTopicName: String,
    modifier: Modifier = Modifier,
) {
    val displayName = topicInfo?.topicName?.takeIf { it.isNotBlank() } ?: fallbackTopicName
    val discussCount = remember(topicInfo?.discussNum) {
        topicInfo?.discussNum?.toLongOrNull()?.getShortNumString()
            ?: topicInfo?.discussNum.orEmpty().ifBlank { "0" }
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        backgroundColor = ExtendedTheme.colors.card,
        shape = RoundedCornerShape(12.dp),
        elevation = 0.dp,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            val imageUrl = topicInfo?.topicImage.orEmpty()
            if (imageUrl.isNotBlank()) {
                NetworkImage(
                    imageUri = imageUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2.39f)
                        .clip(Shapes.medium)
                )
            }
            if (displayName.isNotBlank()) {
                Text(
                    text = "#$displayName#",
                    style = MaterialTheme.typography.h6,
                    fontWeight = FontWeight.Bold,
                    color = ExtendedTheme.colors.text,
                )
            }
            Text(
                text = stringResource(id = R.string.hot_num, discussCount),
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.primary,
                fontWeight = FontWeight.Medium,
            )
            val desc = topicInfo?.topicDesc.orEmpty()
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.body2,
                    color = ExtendedTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun RelateForumsRow(
    forums: ImmutableList<RelateForumBean>,
    onForumClick: (RelateForumBean) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(
            items = forums,
            key = { forum -> forum.forumId.takeIf { it != 0L } ?: forum.forumName }
        ) { forum ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ExtendedTheme.colors.card)
                    .clickable { onForumClick(forum) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                if (forum.avatar.isNotBlank()) {
                    Avatar(
                        data = forum.avatar,
                        size = Sizes.Tiny,
                        contentDescription = forum.forumName,
                    )
                }
                Text(
                    text = stringResource(id = R.string.title_forum, forum.forumName),
                    style = MaterialTheme.typography.body2,
                    fontWeight = FontWeight.Medium,
                    color = ExtendedTheme.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TopicThreadCard(
    item: ThreadBean,
    onClick: () -> Unit,
    onForumClick: () -> Unit,
) {
    val info = item.threadInfo
    val previewUrl = remember(info.media) {
        val firstMedia = info.media.firstOrNull()
        firstMedia?.smallPic?.takeIf { it.isNotBlank() }
            ?: firstMedia?.bigPic?.takeIf { it.isNotBlank() }
    }
    val statsText = stringResource(
        id = R.string.text_topic_thread_stats,
        info.replyNum.getShortNumString(),
        info.agreeNum.getShortNumString()
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        backgroundColor = ExtendedTheme.colors.card,
        shape = RoundedCornerShape(10.dp),
        elevation = 0.dp,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            if (info.forumName.isNotBlank()) {
                Chip(
                    text = stringResource(id = R.string.title_forum, info.forumName),
                    onClick = onForumClick,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (info.title.isNotBlank()) {
                        Text(
                            text = info.title,
                            style = MaterialTheme.typography.subtitle1,
                            fontWeight = FontWeight.Bold,
                            color = ExtendedTheme.colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (info.abstractText.isNotBlank()) {
                        Text(
                            text = info.abstractText,
                            style = MaterialTheme.typography.body2,
                            color = ExtendedTheme.colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (previewUrl != null) {
                    NetworkImage(
                        imageUri = previewUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(Shapes.small)
                    )
                }
            }
            Text(
                text = statsText,
                fontSize = 12.sp,
                color = ExtendedTheme.colors.textSecondary,
            )
        }
    }
}
