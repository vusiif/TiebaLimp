package com.huanchengfly.tieba.post.ui.page.thread

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.ui.common.PbContentRender
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.MyBackHandler
import com.huanchengfly.tieba.post.ui.widgets.compose.PredictiveBackBox
import com.huanchengfly.tieba.post.ui.widgets.compose.extractGalleryImages
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.ramcosta.composedestinations.annotation.parameters.DeepLink
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Destination<RootGraph>(
    deepLinks = [
        DeepLink(uriPattern = "tblite://thread/{threadId}"),
    ]
)
@Composable
fun ThreadPage(
    threadId: Long,
    navigator: DestinationsNavigator,
    forumId: Long? = null,
    postId: Long = 0,
    seeLz: Boolean = false,
    sortType: Int = 0,
    from: String = "",
    extra: ThreadPageExtra? = null,
    threadInfo: ThreadInfo? = null,
    scrollToReply: Boolean = false,
    viewModel: ThreadViewModel = pageViewModel(),
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(
            ThreadUiIntent.Init(
                threadId,
                forumId,
                postId,
                threadInfo,
                seeLz,
                sortType
            )
        )
        viewModel.send(
            ThreadUiIntent.Load(
                threadId,
                page = 0,
                postId = postId,
                forumId = forumId,
                seeLz = seeLz,
                sortType = sortType,
                from = from
            )
        )
        viewModel.initialized = true
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val data by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::data,
        initial = persistentListOf()
    )
    val author by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::author,
        initial = null
    )
    val thread by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::threadInfo,
        initial = null
    )
    val firstPost by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::firstPost,
        initial = null
    )
    val forum by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::forum,
        initial = null
    )
    val user by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::user,
        initial = wrapImmutable(User())
    )
    val anti by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::anti,
        initial = null
    )
    val firstPostContentRenders by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::firstPostContentRenders,
        initial = persistentListOf()
    )
    val isRefreshing by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::isRefreshing,
        initial = false
    )
    val isLoadingMore by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::isLoadingMore,
        initial = false
    )
    val isLoadMoreError by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::isLoadMoreError,
        initial = false
    )
    val isError by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::isError,
        initial = false
    )
    val error by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::error,
        initial = null
    )
    val hasMore by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::hasMore,
        initial = true
    )
    val nextPagePostId by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::nextPagePostId,
        initial = 0L
    )
    val hasPrevious by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::hasPrevious,
        initial = true
    )
    val currentPageMin by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::currentPageMin,
        initial = 0
    )
    val currentPageMax by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::currentPageMax,
        initial = 0
    )
    val totalPage by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::totalPage,
        initial = 0
    )
    val isSeeLz by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::seeLz,
        initial = seeLz
    )
    val curSortType by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::sortType,
        initial = sortType
    )
    val isImmersiveMode by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::isImmersiveMode,
        initial = false
    )
    val latestPosts by viewModel.uiState.collectPartialAsState(
        prop1 = ThreadUiState::latestPosts,
        initial = persistentListOf()
    )

    var isGalleryMode by rememberSaveable { mutableStateOf(false) }
    val isEmpty by remember {
        derivedStateOf { data.isEmpty() && firstPost == null }
    }
    val enablePullRefresh by remember(isGalleryMode, hasPrevious, curSortType) {
        derivedStateOf {
            !isGalleryMode && (hasPrevious || curSortType == ThreadSortType.SORT_TYPE_DESC)
        }
    }
    val loadMoreEnd by remember {
        derivedStateOf {
            !hasMore && curSortType == ThreadSortType.SORT_TYPE_DESC
        }
    }
    val loadMorePreloadCount by remember {
        derivedStateOf {
            if (hasMore) {
                4
            } else {
                0
            }
        }
    }
    val isCollected = remember(thread) {
        thread?.get { collectStatus != 0 } == true
    }
    val hasThreadAgreed = remember(thread) {
        thread?.get { agree?.hasAgree == 1 } == true
    }
    val threadAgreeNum = remember(thread) {
        thread?.get { agree?.diffAgreeNum } ?: 0L
    }
    val threadTitle = remember(thread) {
        thread?.get { title } ?: ""
    }
    val curForumId = remember(forumId, forum) {
        forumId?.takeIf { it != 0L } ?: forum?.get { id }
    }
    val curForumName = remember(forum) { forum?.get { name } }
    val curTbs = remember(anti) { anti?.get { tbs } }
    var waitLoadSuccessAndScrollToFirstReply by remember { mutableStateOf(scrollToReply) }

    val lazyListState = rememberLazyListState()
    var showMenuSheet by remember { mutableStateOf(false) }
    val lastVisibilityPostItem by remember {
        derivedStateOf {
            val lastVisibleId = lazyListState.layoutInfo.visibleItemsInfo
                .lastOrNull { info -> info.key is Long }
                ?.key as? Long
            if (lastVisibleId != null) {
                data.firstOrNull { it.id == lastVisibleId }
            } else {
                null
            }
        }
    }
    val lastVisibilityPost by remember {
        derivedStateOf { lastVisibilityPostItem?.post ?: firstPost }
    }
    val lastVisibilityPostId by remember {
        derivedStateOf { lastVisibilityPostItem?.id ?: firstPost?.get { id } ?: 0L }
    }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    val lastVisibilityFloor by remember {
        derivedStateOf { lastVisibilityPostItem?.floor ?: firstPost?.get { floor } ?: 0 }
    }

    ThreadScrollAnchorEffect(
        lazyListState = lazyListState,
        data = data,
        hasPrevious = hasPrevious,
        threadId = threadId,
        isSeeLz = isSeeLz,
        sortType = curSortType,
        disableAutoRestore = postId != 0L || scrollToReply,
        isRefreshing = isRefreshing,
        latestPostsCount = latestPosts.size,
    )
    val readingProgressState = rememberThreadReadingProgress(
        threadId = threadId,
        postId = postId,
        currentFloor = lastVisibilityFloor
    )
    val galleryImages by remember(firstPost, firstPostContentRenders, data) {
        derivedStateOf {
            extractGalleryImages(
                firstPost = firstPost?.get { this },
                firstPostContentRenders = firstPostContentRenders,
                posts = data
            )
        }
    }

    val jumpController = rememberThreadJumpController(
        lazyListState = lazyListState,
        data = data,
        hasPrevious = hasPrevious,
        threadId = threadId,
        curForumId = curForumId,
        isSeeLz = isSeeLz,
        curSortType = curSortType,
        viewModel = viewModel,
        readingProgressState = readingProgressState,
        latestPostsCount = latestPosts.size,
    )

    val openBottomSheet: () -> Unit = {
        showMenuSheet = true
    }
    val closeBottomSheet: () -> Unit = {
        showMenuSheet = false
    }

    MyBackHandler(
        enabled = showMenuSheet,
        currentScreen = ThreadPageDestination
    ) {
        closeBottomSheet()
    }

    ThreadPageEventHandler(
        viewModel = viewModel,
        lazyListState = lazyListState,
        snackbarHostState = snackbarHostState,
        threadId = threadId,
        curForumId = curForumId,
        curSortType = curSortType,
        data = data,
        waitLoadSuccessAndScrollToFirstReply = waitLoadSuccessAndScrollToFirstReply,
        onClearWaitLoadSuccess = { waitLoadSuccessAndScrollToFirstReply = false }
    )

    val dialogController = rememberThreadDialogController(
        threadId = threadId,
        curForumId = curForumId,
        curForumName = curForumName,
        curTbs = curTbs,
        author = author,
        user = user,
        viewModel = viewModel,
        navigator = navigator,
        jumpController = jumpController,
        coroutineScope = coroutineScope,
    )

    val totalFloorCount = thread?.get { replyNum } ?: (data.lastOrNull()?.floor ?: 1)

    ThreadPageDialogContainer(
        dialogController = dialogController,
        lastVisibilityPostId = lastVisibilityPostId,
        threadTitle = threadTitle,
        totalFloors = totalFloorCount,
        currentPage = currentPageMax,
        totalPage = totalPage,
        firstPost = firstPost?.get(),
        loadedPosts = data,
        forumId = forum?.get { id } ?: forumId,
        isSeeLz = isSeeLz,
        curSortType = curSortType,
    )

    LaunchedEffect(Unit) {
        if (from == ThreadPageFrom.FROM_STORE && extra is ThreadPageFromStoreExtra && extra.maxPid != postId) {
            val result = snackbarHostState.showSnackbar(
                message = resources.getString(R.string.message_store_thread_update, extra.maxFloor),
                actionLabel = resources.getString(R.string.button_load_new),
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.send(
                    ThreadUiIntent.Load(
                        threadId,
                        page = 0,
                        postId = extra.maxPid,
                        forumId = forumId,
                        seeLz = seeLz,
                        sortType = sortType
                    )
                )
            }
        }
    }

    ThreadReadingHistoryTracker(
        threadId = threadId,
        threadTitle = threadTitle,
        author = author,
        forumName = forum?.get { name },
        currentFloor = lastVisibilityFloor,
        lastVisibilityPostId = lastVisibilityPostId,
        isSeeLz = isSeeLz,
    )

    val onPullRefresh: () -> Unit = {
        viewModel.send(
            ThreadUiIntent.LoadFirstPage(
                threadId,
                forumId,
                isSeeLz,
                curSortType
            )
        )
    }

    val handleBack: () -> Unit = {
        if (isGalleryMode) {
            isGalleryMode = false
        } else if (isCollected) {
            val floor = lastVisibilityPost?.get { floor } ?: 0
            if (floor != 0) {
                dialogController.openCollectMarkDialog(floor)
            } else {
                navigator.navigateUp()
            }
        } else {
            navigator.navigateUp()
        }
    }

    ProvideNavigator(navigator = navigator) {
        PredictiveBackBox(
            enabled = !showMenuSheet && !isGalleryMode,
            currentScreen = ThreadPageDestination,
            onBackConfirm = { reset ->
                if (isCollected) {
                    val floor = lastVisibilityPost?.get { floor } ?: 0
                    if (floor != 0) {
                        reset()
                        dialogController.openCollectMarkDialog(floor)
                    } else {
                        navigator.navigateUp()
                    }
                } else {
                    navigator.navigateUp()
                }
            }
        ) {
            MyBackHandler(enabled = isGalleryMode) {
                isGalleryMode = false
            }
            StateScreen(
            modifier = Modifier.fillMaxSize(),
            isEmpty = isEmpty,
            isError = isError,
            isLoading = isRefreshing,
            errorScreen = {
                error?.let {
                    val (e) = it
                    ErrorScreen(error = e)
                }
            },
            onReload = {
                viewModel.send(
                    ThreadUiIntent.Load(
                        threadId,
                        page = 0,
                        postId = postId,
                        forumId = forumId,
                        seeLz = seeLz,
                        sortType = sortType
                    )
                )
            }
        ) {
            ThreadScaffold(
                snackbarHostState = snackbarHostState,
                forum = forum,
                onBack = handleBack,
                navigator = navigator,
                isGalleryMode = isGalleryMode,
                onToggleGalleryMode = { isGalleryMode = !isGalleryMode },
                onSearchClick = dialogController::openSearchJumpDialog,
                user = user,
                curForumId = curForumId,
                threadId = threadId,
                thread = thread,
                firstPost = firstPost,
                hasThreadAgreed = hasThreadAgreed,
                threadAgreeNum = threadAgreeNum,
                isBottomSheetVisible = showMenuSheet,
                openBottomSheet = openBottomSheet,
                closeBottomSheet = closeBottomSheet,
                viewModel = viewModel,
            ) { paddingValues ->
                ThreadPageMenuSheetContainer(
                    showSheet = showMenuSheet,
                    onDismissSheet = closeBottomSheet,
                    viewModel = viewModel,
                    navigator = navigator,
                    threadId = threadId,
                    forumId = forumId,
                    forum = forum,
                    threadTitle = threadTitle,
                    isSeeLz = isSeeLz,
                    isCollected = isCollected,
                    isImmersiveMode = isImmersiveMode,
                    curSortType = curSortType,
                    isGalleryMode = isGalleryMode,
                    onToggleGalleryMode = { isGalleryMode = !isGalleryMode },
                    canDelete = author?.get { id } == user.get { id },
                    antiTbs = curTbs,
                    lastVisibilityPost = lastVisibilityPost?.get(),
                    threadFirstPostId = thread?.get { firstPostId } ?: 0L,
                    firstPost = firstPost,
                    author = author,
                    firstPostContentRenders = firstPostContentRenders,
                    data = data,
                    onJumpPageClick = dialogController::openSearchJumpDialog,
                    onBookmarksClick = dialogController::openBookmarks,
                    onDeleteClick = dialogController::openDeleteThread,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                    ThreadReadingLayout(
                        lazyListState = lazyListState,
                        isGalleryMode = isGalleryMode,
                        galleryImages = galleryImages,
                        hasMore = hasMore,
                        isLoadingMore = isLoadingMore,
                        isLoadMoreError = isLoadMoreError,
                        isRefreshing = isRefreshing,
                        hasPrevious = hasPrevious,
                        loadMoreEnd = loadMoreEnd,
                        loadMorePreloadCount = loadMorePreloadCount,
                        data = data,
                        threadId = threadId,
                        forumId = forumId,
                        curForumId = curForumId,
                        curSortType = curSortType,
                        currentPageMin = currentPageMin,
                        currentPageMax = currentPageMax,
                        totalPage = totalPage,
                        nextPagePostId = nextPagePostId,
                        isSeeLz = isSeeLz,
                        isImmersiveMode = isImmersiveMode,
                        highlightedFloor = jumpController.highlightedFloor,
                        thread = thread,
                        firstPost = firstPost,
                        firstPostContentRenders = firstPostContentRenders,
                        author = author,
                        user = user,
                        forum = forum,
                        latestPosts = latestPosts,
                        onReload = if (canReload) { { reload() } } else null,
                        antiTbs = curTbs,
                        viewModel = viewModel,
                        navigator = navigator,
                        onPullRefresh = onPullRefresh,
                        enablePullRefresh = enablePullRefresh,
                        readingProgressState = readingProgressState,
                        activeSearchKeyword = jumpController.activeSearchKeyword,
                        activeSearchHits = jumpController.activeSearchHits,
                        currentHitIndex = jumpController.currentHitIndex,
                        onHitIndexChange = { jumpController.currentHitIndex = it },
                        onJumpToHit = jumpController::onJumpToHit,
                        onCloseSearch = jumpController::closeSearch,
                        onJumpToResume = jumpController::onJumpToResume,
                        onOpenBookmarkEdit = dialogController::openBookmarkEdit,
                        onDeletePost = dialogController::openDeletePost,
                        onExitGalleryMode = { isGalleryMode = false },
                        onPendingScrollToPost = { jumpController.pendingScrollToPostId = it },
                        snackbarHostState = snackbarHostState,
                    )
                }
            }
        }
        }
    }
}
