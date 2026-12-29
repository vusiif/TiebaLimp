package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.loadMoreIndicator
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val LoadDistance = 70.dp
const val DEFAULT_PRELOAD_COUNT = 4
const val LOAD_MORE_THROTTLE_MS = 500L

object LoadMoreHelper {
    const val DEFAULT_PRELOAD_COUNT = 4
    const val DEFAULT_THROTTLE_MS = 500L

    fun shouldTriggerPreload(
        isEmpty: Boolean,
        canLoadMore: Boolean,
        isLoading: Boolean,
        isError: Boolean,
        preloadCount: Int,
        firstVisibleItemIndex: Int,
        visibleItemCount: Int,
        totalItemCount: Int,
    ): Boolean {
        if (isEmpty || !canLoadMore || isLoading || isError || preloadCount <= 0 || totalItemCount <= 0) {
            return false
        }
        val lastVisible = firstVisibleItemIndex + visibleItemCount - 1
        return lastVisible >= (totalItemCount - preloadCount)
    }

    fun canTriggerWithThrottle(
        currentTime: Long,
        lastTriggerTime: Long,
        throttleMs: Long = DEFAULT_THROTTLE_MS,
    ): Boolean {
        return currentTime - lastTriggerTime >= throttleMs
    }
}

@Composable
fun LoadMoreLayout(
    isLoading: Boolean,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    enableLoadMore: Boolean = true,
    loadEnd: Boolean = false,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null,
    indicator: @Composable (Boolean, Boolean, Boolean) -> Unit = { loading, end, willLoad ->
        DefaultIndicator(
            isLoading = loading,
            loadEnd = end,
            willLoad = willLoad,
            isError = isError,
            onRetry = onRetry ?: onLoadMore,
        )
    },
    lazyListState: LazyListState? = null,
    isEmpty: Boolean = lazyListState?.layoutInfo?.totalItemsCount == 0,
    preloadCount: Int = DEFAULT_PRELOAD_COUNT,
    content: @Composable () -> Unit,
) {
    val loadDistance = with(LocalDensity.current) { LoadDistance.toPx() }
    val coroutineScope = rememberCoroutineScope()

    val curOnLoadMore by rememberUpdatedState(newValue = onLoadMore)
    var lastTriggerTime by remember { mutableLongStateOf(0L) }
    var consecutiveStalledLoads by remember { mutableIntStateOf(0) }
    var autoLoadPaused by remember { mutableStateOf(false) }
    var lastItemCountOnTrigger by remember { mutableIntStateOf(-1) }
    var wasLoading by remember { mutableStateOf(false) }

    val canLoadMore = remember(enableLoadMore, loadEnd) { enableLoadMore && !loadEnd }
    val curEnableLoadMore by rememberUpdatedState(newValue = enableLoadMore)
    val curIsEmpty by rememberUpdatedState(newValue = isEmpty)
    val curIsLoading by rememberUpdatedState(newValue = isLoading)
    val curIsError by rememberUpdatedState(newValue = isError)
    val curCanLoadMore by rememberUpdatedState(newValue = canLoadMore)
    val curPreloadCount by rememberUpdatedState(newValue = preloadCount)

    LaunchedEffect(isLoading, isError, lazyListState) {
        val currentCount = lazyListState?.layoutInfo?.totalItemsCount ?: -1
        if (lastItemCountOnTrigger >= 0 && currentCount > lastItemCountOnTrigger) {
            consecutiveStalledLoads = 0
            autoLoadPaused = false
        } else if (wasLoading && !isLoading && !isError && lastItemCountOnTrigger >= 0 && currentCount == lastItemCountOnTrigger) {
            val next = consecutiveStalledLoads + 1
            consecutiveStalledLoads = next
            if (next >= 3) {
                autoLoadPaused = true
            }
        }
        wasLoading = isLoading
    }

    val tryTriggerLoadMore: (Boolean) -> Boolean = { isManual ->
        val curTime = System.currentTimeMillis()
        if (LoadMoreHelper.canTriggerWithThrottle(curTime, lastTriggerTime, LOAD_MORE_THROTTLE_MS) &&
            !curIsLoading && curCanLoadMore && (isManual || (!curIsError && !autoLoadPaused))
        ) {
            if (isManual) {
                consecutiveStalledLoads = 0
                autoLoadPaused = false
            }
            lastItemCountOnTrigger = lazyListState?.layoutInfo?.totalItemsCount ?: -1
            lastTriggerTime = curTime
            curOnLoadMore()
            true
        } else {
            false
        }
    }

    val curLazyListState by rememberUpdatedState(newValue = lazyListState)
    LaunchedEffect(curLazyListState) {
        curLazyListState?.let { state ->
            snapshotFlow {
                LoadMoreHelper.shouldTriggerPreload(
                    isEmpty = curIsEmpty,
                    canLoadMore = curCanLoadMore && !autoLoadPaused,
                    isLoading = curIsLoading,
                    isError = curIsError,
                    preloadCount = curPreloadCount,
                    firstVisibleItemIndex = state.firstVisibleItemIndex,
                    visibleItemCount = state.layoutInfo.visibleItemsInfo.size,
                    totalItemCount = state.layoutInfo.totalItemsCount,
                )
            }
                .distinctUntilChanged()
                .collect { shouldTrigger ->
                    if (shouldTrigger) {
                        tryTriggerLoadMore(false)
                    }
                }
        }
    }

    val offsetY = remember(loadDistance) { Animatable(loadDistance) }
    LaunchedEffect(isLoading, loadDistance) {
        if (!isLoading) {
            offsetY.animateTo(loadDistance)
        }
    }

    val nestedScrollConnection = remember(loadDistance, coroutineScope) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!curEnableLoadMore || source != NestedScrollSource.UserInput) return Offset.Zero
                val delta = available.y
                if (delta > 0f && offsetY.value < loadDistance) {
                    val target = (offsetY.value + delta).coerceIn(-loadDistance, loadDistance)
                    val consumed = target - offsetY.value
                    coroutineScope.launch { offsetY.snapTo(target) }
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!curEnableLoadMore || source != NestedScrollSource.UserInput) return Offset.Zero
                val delta = available.y
                if (delta < 0f && offsetY.value > -loadDistance) {
                    val target = (offsetY.value + delta * 0.5f).coerceIn(-loadDistance, loadDistance)
                    val used = (target - offsetY.value) * 2f
                    coroutineScope.launch { offsetY.snapTo(target) }
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!curEnableLoadMore || offsetY.value >= loadDistance) return Velocity.Zero
                val shouldLoad = offsetY.value <= 0f
                if (shouldLoad && !curIsLoading && curCanLoadMore && tryTriggerLoadMore(true)) {
                    offsetY.animateTo(-loadDistance)
                } else {
                    offsetY.animateTo(loadDistance)
                }
                return available
            }
        }
    }

    Box(
        modifier = Modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize()
            .then(modifier),
    ) {
        content()

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(0, offsetY.value.roundToInt()) },
        ) {
            if (enableLoadMore && offsetY.value < loadDistance - 0.5f) {
                indicator(isLoading, loadEnd, offsetY.value <= 0f)
            }
        }
    }
}

@Composable
fun DefaultIndicator(
    isLoading: Boolean,
    loadEnd: Boolean,
    willLoad: Boolean,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null,
    loadingText: String = stringResource(id = R.string.text_loading),
    loadEndText: String = stringResource(id = R.string.no_more),
    pullToLoadText: String = stringResource(id = R.string.pull_to_load),
    releaseToLoadText: String = stringResource(id = R.string.release_to_load),
    errorText: String = "${stringResource(id = R.string.text_load_failed)}，${stringResource(id = R.string.button_retry)}",
) {
    Surface(
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(100),
        color = ExtendedTheme.colors.loadMoreIndicator,
        contentColor = ExtendedTheme.colors.text,
        modifier = if (isError && onRetry != null) Modifier.clickable(onClick = onRetry) else Modifier,
    ) {
        Row(
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .padding(10.dp)
                .animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 3.dp,
                    color = ExtendedTheme.colors.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = loadingText, modifier = Modifier.padding(horizontal = 8.dp))
            } else if (isError) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = errorText,
                    modifier = Modifier.size(18.dp),
                    tint = ExtendedTheme.colors.primary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = errorText, modifier = Modifier.padding(horizontal = 6.dp))
            } else if (loadEnd) {
                Text(text = loadEndText, modifier = Modifier.padding(horizontal = 8.dp))
            } else {
                Text(
                    text = if (willLoad) releaseToLoadText else pullToLoadText,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}
