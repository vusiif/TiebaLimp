package com.huanchengfly.tieba.post.utils

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.request.ImageRequest
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.models.protos.Media
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.ui.widgets.compose.shouldLoadImage
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Collections
import java.util.LinkedHashSet

val Media.url: String
    get() = ImageUtil.getUrl(
        App.INSTANCE,
        true,
        originPic,
        bigPic,
        dynamicPic,
        srcPic,
    )

val ImmutableHolder<Media>.url: String
    get() = get { url }

/**
 * Computes effective image preload depth based on live network quality,
 * Data Saver mode, and current JVM/system memory pressure.
 */
object AdaptivePreloadPolicy {
    fun effectivePreloadAhead(
        requestedAhead: Int,
        isConnected: Boolean,
        isUnmeteredWifi: Boolean,
        isDataSaverEnabled: Boolean,
        memoryPressureLevel: Int,
    ): Int {
        if (requestedAhead <= 0 || !isConnected || isDataSaverEnabled) return 0
        if (memoryPressureLevel >= AppMemoryManager.PRESSURE_CRITICAL) return 0
        if (memoryPressureLevel >= AppMemoryManager.PRESSURE_MODERATE) {
            return requestedAhead.coerceAtMost(1)
        }
        if (!isUnmeteredWifi) {
            return requestedAhead.coerceAtMost(2)
        }
        return requestedAhead
    }
}

object ImagePreloader {
    private const val MAX_PRELOAD_DEDUP_SIZE = 128

    private val preloadedUrls: MutableSet<String> = Collections.synchronizedSet(
        object : LinkedHashSet<String>(MAX_PRELOAD_DEDUP_SIZE, 0.75f) {
            override fun add(element: String): Boolean {
                if (size >= MAX_PRELOAD_DEDUP_SIZE) {
                    val it = iterator()
                    if (it.hasNext()) {
                        it.next()
                        it.remove()
                    }
                }
                return super.add(element)
            }
        }
    )

    fun preload(context: Context, url: String?) {
        if (url.isNullOrBlank()) return
        if (!AppNetworkManager.isConnected || !shouldLoadImage(context, false)) return
        if (!preloadedUrls.add(url)) {
            // Already preloaded recently, avoid redundant network/disk dispatch
            return
        }
        runCatching {
            SingletonSketch.get(context).enqueueDownload(ImageRequest(context, url))
        }
    }

    fun preload(context: Context, urls: Collection<String?>) {
        urls.forEach { preload(context, it) }
    }

    fun isUrlPreloaded(url: String): Boolean = preloadedUrls.contains(url)

    fun getPreloadedCount(): Int = preloadedUrls.size

    fun clearCache() {
        preloadedUrls.clear()
    }
}

private fun <T> preloadRange(
    start: Int,
    end: Int,
    items: List<T>,
    itemOffset: Int,
    extractUrls: (T) -> List<String>,
    context: Context,
) {
    if (start > end) return
    for (i in start..end) {
        val dataIndex = i - itemOffset
        if (dataIndex in items.indices) {
            ImagePreloader.preload(context, extractUrls(items[dataIndex]))
        }
    }
}

/**
 * Automatically preloads image URLs ahead of LazyColumn scrolling to eliminate white image flashes,
 * adapting lookahead depth to network state and memory pressure.
 */
@Composable
fun <T> LazyListImagePreloadEffect(
    state: LazyListState,
    items: List<T>,
    preloadAhead: Int = 4,
    itemOffset: Int = 0,
    extractUrls: (T) -> List<String>,
) {
    val context = LocalContext.current
    // Pause image decoding while this list scrolls (released automatically on dispose).
    ScrollPauseEffect(state)
    // Read the latest parameters without restarting the effect on every data/lambda change.
    val currentItems by rememberUpdatedState(items)
    val currentPreloadAhead by rememberUpdatedState(preloadAhead)
    val currentItemOffset by rememberUpdatedState(itemOffset)
    val currentExtractUrls by rememberUpdatedState(extractUrls)
    LaunchedEffect(state) {
        var lastVisibleIndex = -1
        snapshotFlow {
            val visible = state.layoutInfo.visibleItemsInfo
            // Item count is part of the snapshot so appended pages trigger a fresh preload pass.
            val itemCount = currentItems.size
            if (visible.isEmpty()) Triple(-1, -1, itemCount)
            else Triple(visible.first().index, visible.last().index, itemCount)
        }
            .distinctUntilChanged()
            .collect { (firstIndex, lastIndex, _) ->
                if (firstIndex == -1 || lastIndex == -1) return@collect
                val items = currentItems
                val preloadAhead = currentPreloadAhead
                val itemOffset = currentItemOffset
                val extractUrls = currentExtractUrls
                val totalCount = state.layoutInfo.totalItemsCount
                if (totalCount <= 0 || items.isEmpty()) return@collect

                val isScrollingDown = lastIndex >= lastVisibleIndex
                lastVisibleIndex = lastIndex

                val effectiveAhead = AdaptivePreloadPolicy.effectivePreloadAhead(
                    requestedAhead = preloadAhead,
                    isConnected = AppNetworkManager.isConnected,
                    isUnmeteredWifi = NetworkUtil.isUnmeteredWifi(context),
                    isDataSaverEnabled = NetworkUtil.isDataSaverEnabled(context),
                    memoryPressureLevel = AppMemoryManager.refreshMemoryPressureLevel()
                )
                if (effectiveAhead <= 0) return@collect

                if (isScrollingDown) {
                    val start = (lastIndex + 1).coerceAtMost(totalCount - 1)
                    val end = (lastIndex + effectiveAhead).coerceAtMost(totalCount - 1)
                    preloadRange(start, end, items, itemOffset, extractUrls, context)
                } else {
                    val start = (firstIndex - effectiveAhead).coerceAtLeast(0)
                    val end = (firstIndex - 1).coerceAtLeast(0)
                    preloadRange(start, end, items, itemOffset, extractUrls, context)
                }
            }
    }
}
