package com.huanchengfly.tieba.post.ui.page.history.list

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.onEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.fromJson
import com.huanchengfly.tieba.post.models.ThreadHistoryInfoBean
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageFrom
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.LocalSnackbarHostState
import com.huanchengfly.tieba.post.ui.widgets.compose.LongClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.UserHeader
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberMenuState
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.HistoryUtil
import com.huanchengfly.tieba.post.utils.LazyListImagePreloadEffect
import com.huanchengfly.tieba.post.utils.StringUtil
import kotlinx.collections.immutable.persistentListOf

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryListPage(
    type: Int,
    viewModel: HistoryListViewModel = if (type == HistoryUtil.TYPE_THREAD) pageViewModel<ThreadHistoryListViewModel>() else pageViewModel<ForumHistoryListViewModel>()
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(HistoryListUiIntent.Refresh)
        viewModel.initialized = true
    }
    onGlobalEvent<HistoryListUiEvent.DeleteAll> {
        viewModel.send(HistoryListUiIntent.DeleteAll)
    }
    val isLoadingMore by viewModel.uiState.collectPartialAsState(
        prop1 = HistoryListUiState::isLoadingMore,
        initial = false
    )
    val hasMore by viewModel.uiState.collectPartialAsState(
        prop1 = HistoryListUiState::hasMore,
        initial = true
    )
    val currentPage by viewModel.uiState.collectPartialAsState(
        prop1 = HistoryListUiState::currentPage,
        initial = 0
    )
    val todayHistoryData by viewModel.uiState.collectPartialAsState(
        prop1 = HistoryListUiState::todayHistoryData,
        initial = persistentListOf()
    )
    val beforeHistoryData by viewModel.uiState.collectPartialAsState(
        prop1 = HistoryListUiState::beforeHistoryData,
        initial = persistentListOf()
    )

    val context = LocalContext.current
    val resources = LocalResources.current
    val navigator = LocalNavigator.current
    val snackbarHostState = LocalSnackbarHostState.current
    viewModel.onEvent<HistoryListUiEvent.Delete.Failure> {
        snackbarHostState.showSnackbar(
            resources.getString(
                R.string.delete_history_failure,
                it.errorMsg
            )
        )
    }
    viewModel.onEvent<HistoryListUiEvent.Delete.Success> {
        snackbarHostState.showSnackbar(resources.getString(R.string.delete_history_success))
    }
    val lazyListState = rememberLazyListState()
    val allHistoryData = remember(todayHistoryData, beforeHistoryData) { todayHistoryData + beforeHistoryData }

    LazyListImagePreloadEffect(
        state = lazyListState,
        items = allHistoryData,
        preloadAhead = 5,
        extractUrls = {
            listOfNotNull(StringUtil.getAvatarUrl(it.avatar).takeIf { url -> url.isNotEmpty() })
        }
    )

    val onItemClick = remember(navigator) {
        { it: History ->
            when (it.type) {
                HistoryUtil.TYPE_FORUM -> {
                    navigator.navigate(ForumPageDestination(it.data))
                }

                HistoryUtil.TYPE_THREAD -> {
                    val threadId = it.data.toLongOrNull() ?: return@remember
                    val extra =
                        if (it.extras != null) it.extras.fromJson<ThreadHistoryInfoBean>() else null
                    navigator.navigate(
                        ThreadPageDestination(
                            threadId,
                            postId = extra?.pid?.toLongOrNull() ?: 0L,
                            seeLz = extra?.isSeeLz ?: false,
                            from = ThreadPageFrom.FROM_HISTORY
                        )
                    )
                }
            }
        }
    }
    val onItemDelete = remember(viewModel) {
        { it: History ->
            viewModel.send(HistoryListUiIntent.Delete(it.id))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        LoadMoreLayout(
            isLoading = isLoadingMore,
            onLoadMore = { viewModel.send(HistoryListUiIntent.LoadMore(currentPage + 1)) },
            loadEnd = !hasMore,
            lazyListState = lazyListState,
            isEmpty = todayHistoryData.isEmpty() && beforeHistoryData.isEmpty()
        ) {
            MyLazyColumn(
                modifier = Modifier
                    .fillMaxSize(),
                state = lazyListState
            ) {
                if (todayHistoryData.isNotEmpty()) {
                    stickyHeader(key = "TodayHistoryHeader", contentType = "HistoryHeader") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ExtendedTheme.colors.background)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Chip(
                                text = stringResource(id = R.string.title_history_today),
                                invertColor = true
                            )
                        }
                    }
                    items(
                        items = todayHistoryData,
                        key = { it.id },
                        contentType = { it.type }
                    ) { info ->
                        HistoryItem(
                            info = info,
                            onDelete = onItemDelete,
                            onClick = onItemClick
                        )
                    }
                }
                if (beforeHistoryData.isNotEmpty()) {
                    stickyHeader(key = "BeforeHistoryHeader", contentType = "HistoryHeader") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ExtendedTheme.colors.background)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Chip(text = stringResource(id = R.string.title_history_before))
                        }
                    }
                    items(
                        items = beforeHistoryData,
                        key = { it.id },
                        contentType = { it.type }
                    ) { info ->
                        HistoryItem(
                            info = info,
                            onDelete = onItemDelete,
                            onClick = onItemClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryItem(
    info: History,
    modifier: Modifier = Modifier,
    onClick: (History) -> Unit = {},
    onDelete: (History) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val menuState = rememberMenuState()
    val title = remember(info) {
        (if (info.type == HistoryUtil.TYPE_THREAD) info.username else info.title).orEmpty()
    }
    val relativeTime = remember(info, context) {
        DateTimeUtils.getRelativeTimeString(context, info.timestamp)
    }
    val isThread = remember(info) { info.type == HistoryUtil.TYPE_THREAD }
    val onItemDelete = remember(info, onDelete) { { onDelete(info) } }
    val onItemClick = remember(info, onClick) { { onClick(info) } }

    LongClickMenu(
        menuContent = {
            DropdownMenuItem(text = {
                Text(text = stringResource(id = R.string.title_delete))
            }, onClick = {
                onItemDelete()
                menuState.expanded = false
            })
        },
        menuState = menuState,
        onClick = onItemClick
    ) {
        Column(
            modifier = modifier
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UserHeader(
                avatar = {
                    Avatar(
                        data = StringUtil.getAvatarUrl(info.avatar),
                        size = Sizes.Small,
                        contentDescription = null
                    )
                },
                name = {
                    Text(text = title)
                },
            ) {
                Text(
                    text = relativeTime,
                    fontSize = 15.sp,
                    color = ExtendedTheme.colors.text,
                )
            }
            if (isThread) {
                Text(
                    text = info.title,
                    fontSize = 15.sp,
                    color = ExtendedTheme.colors.text,
                )
            }
        }
    }
}