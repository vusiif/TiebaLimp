package com.huanchengfly.tieba.post.utils

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.util.Log
import com.github.panpf.sketch.SingletonSketch
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.AppThemeDelegate
import com.huanchengfly.tieba.post.api.retrofit.TiebaDns
import com.huanchengfly.tieba.post.components.ThreadInfoSerializer
import com.huanchengfly.tieba.post.repository.FrsPageRepository
import com.huanchengfly.tieba.post.ui.common.theme.compose.clearThemeColorsCache
import com.huanchengfly.tieba.post.ui.page.thread.ThreadScrollAnchorRegistry
import com.huanchengfly.tieba.post.ui.page.webview.WebResourceInterceptor
import com.huanchengfly.tieba.post.ui.widgets.VoicePlayerView
import com.huanchengfly.tieba.post.ui.widgets.compose.video.MediaPlaybackCoordinator

/**
 * Centralized memory coordinator and OOM defense manager for TiebaLimp.
 * Executes tiered cache eviction upon system onTrimMemory/onLowMemory signals
 * and provides live memory diagnostics.
 */
object AppMemoryManager {
    private const val TAG = "AppMemoryManager"

    const val PRESSURE_NORMAL = 0
    const val PRESSURE_MODERATE = 1
    const val PRESSURE_CRITICAL = 2

    @Volatile
    var memoryPressureLevel: Int = PRESSURE_NORMAL
        private set

    data class MemorySnapshot(
        val usedHeapBytes: Long,
        val totalHeapBytes: Long,
        val maxHeapBytes: Long,
        val heapUsagePercentage: Double,
        val availSystemMemBytes: Long,
        val totalSystemMemBytes: Long,
        val isSystemLowMemory: Boolean
    )

    internal enum class TrimAction {
        COMPLETE,
        SEVERE,
        BACKGROUND,
        RUNNING_LOW
    }

    @Suppress("DEPRECATION")
    internal fun classifyTrimLevel(level: Int): TrimAction = when {
        level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> TrimAction.COMPLETE
        level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> TrimAction.SEVERE
        level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> TrimAction.BACKGROUND
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> TrimAction.SEVERE
        else -> TrimAction.RUNNING_LOW
    }

    /**
     * Executes tiered memory trimming according to ComponentCallbacks2 level.
     */
    @Suppress("DEPRECATION")
    @JvmStatic
    fun trimMemory(context: Context?, level: Int) {
        if (context == null) return
        try {
            when (classifyTrimLevel(level)) {
                TrimAction.COMPLETE -> {
                    // Critical memory pressure: purge all dispensable in-memory caches
                    memoryPressureLevel = PRESSURE_CRITICAL
                    purgeAllCaches(context)
                }
                TrimAction.SEVERE -> {
                    // Severe pressure (TRIM_MEMORY_MODERATE or TRIM_MEMORY_RUNNING_CRITICAL):
                    // trim image caches and clear transient text/date pools
                    memoryPressureLevel = PRESSURE_CRITICAL
                    trimImageCaches(context, level)
                    purgeTransientCaches()
                    runCatching { MediaPlaybackCoordinator.pauseAll() }
                    runCatching { VoicePlayerView.Manager.release() }
                }
                TrimAction.BACKGROUND -> {
                    // UI moved to background (TRIM_MEMORY_UI_HIDDEN or TRIM_MEMORY_BACKGROUND):
                    // evict drawables, transient caches, pause media and asynchronously truncate WAL
                    memoryPressureLevel = PRESSURE_MODERATE
                    trimImageCaches(context, level)
                    purgeTransientCaches()
                    runCatching { MediaPlaybackCoordinator.pauseAll() }
                    runCatching { VoicePlayerView.Manager.release() }
                    runCatching {
                        AppDatabaseManager.scheduleCheckpoint(
                            delayMillis = 0L,
                            mode = AppDatabaseManager.CheckpointMode.TRUNCATE
                        )
                    }
                }
                TrimAction.RUNNING_LOW -> {
                    // Running moderate or running low
                    memoryPressureLevel = PRESSURE_MODERATE
                    trimImageCaches(context, level)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Exception during trimMemory(level=$level)", t)
        }
    }

    /**
     * Manual low-pressure trim helper for user-initiated memory cleanup without exposing deprecated trim constants.
     */
    @Suppress("DEPRECATION")
    @JvmStatic
    fun trimMemoryForLowPressure(context: Context?) {
        trimMemory(context, ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
    }

    /**
     * Maximum eviction invoked during low-memory callbacks.
     */
    @JvmStatic
    fun onLowMemory(context: Context?) {
        if (context == null) return
        try {
            memoryPressureLevel = PRESSURE_CRITICAL
            purgeAllCaches(context)
        } catch (t: Throwable) {
            Log.w(TAG, "Exception during onLowMemory", t)
        }
    }

    @JvmStatic
    fun isHeapPressureHigh(thresholdPercent: Double = 85.0): Boolean {
        val snapshot = getMemorySnapshot(null)
        return snapshot.heapUsagePercentage >= thresholdPercent
    }

    @JvmStatic
    fun refreshMemoryPressureLevel(): Int {
        val snapshot = getMemorySnapshot(null)
        memoryPressureLevel = when {
            snapshot.heapUsagePercentage >= 85.0 -> PRESSURE_CRITICAL
            snapshot.heapUsagePercentage >= 75.0 -> PRESSURE_MODERATE
            else -> PRESSURE_NORMAL
        }
        return memoryPressureLevel
    }

    private fun trimImageCaches(context: Context, level: Int) {
        runCatching {
            val memoryCache = SingletonSketch.get(context).memoryCache
            val targetSize = when (classifyTrimLevel(level)) {
                TrimAction.COMPLETE -> 0L
                TrimAction.SEVERE -> memoryCache.maxSize / 4
                TrimAction.BACKGROUND -> memoryCache.maxSize / 2
                TrimAction.RUNNING_LOW -> (memoryCache.maxSize * 3) / 4
            }
            memoryCache.trim(targetSize)
        }
    }

    private fun purgeTransientCaches() {
        runCatching { EmoticonUtil.clearCache() }
        runCatching { EmoticonManager.clearCache() }
        runCatching { BlockRuleMatcher.clearCache() }
        runCatching { DateTimeUtils.clearCache() }
        runCatching { PollVoteStore.clearCache() }
        runCatching { SwrCacheManager.clearMemoryCache() }
        runCatching { DraftHelper.clearMemoryCache() }
        runCatching { ImagePreloader.clearCache() }
        runCatching { ThreadInfoSerializer.clearCache() }
    }

    private fun purgeAllCaches(context: Context) {
        runCatching { SingletonSketch.get(context).memoryCache.clear() }
        purgeTransientCaches()
        runCatching { MediaPlaybackCoordinator.releaseAll() }
        runCatching { VoicePlayerView.Manager.release() }
        runCatching { AppThemeDelegate.clearCache() }
        runCatching { clearThemeColorsCache() }
        runCatching { App.translucentBackground = null }
        runCatching { FrsPageRepository.clearLastResponse() }
        runCatching { TiebaDns.clear() }
        runCatching {
            AppDatabaseManager.scheduleCheckpoint(
                delayMillis = 0L,
                mode = AppDatabaseManager.CheckpointMode.TRUNCATE
            )
        }
        runCatching { AppNetworkManager.evictIdleConnections() }
        runCatching { WebResourceInterceptor.clearCache() }
        runCatching { ThreadScrollAnchorRegistry.clear() }
    }

    /**
     * Captures current heap and system memory statistics for diagnostics and monitoring.
     */
    @JvmStatic
    fun getMemorySnapshot(context: Context?): MemorySnapshot {
        val runtime = Runtime.getRuntime()
        val totalHeap = runtime.totalMemory()
        val freeHeap = runtime.freeMemory()
        val maxHeap = runtime.maxMemory()
        val usedHeap = (totalHeap - freeHeap).coerceAtLeast(0L)
        val usagePercentage = if (maxHeap > 0L) (usedHeap.toDouble() / maxHeap.toDouble()) * 100.0 else 0.0

        var availSys = 0L
        var totalSys = 0L
        var isLow = false

        if (context != null) {
            runCatching {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                if (am != null) {
                    val memInfo = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(memInfo)
                    availSys = memInfo.availMem
                    totalSys = memInfo.totalMem
                    isLow = memInfo.lowMemory
                }
            }
        }

        return MemorySnapshot(
            usedHeapBytes = usedHeap,
            totalHeapBytes = totalHeap,
            maxHeapBytes = maxHeap,
            heapUsagePercentage = usagePercentage,
            availSystemMemBytes = availSys,
            totalSystemMemBytes = totalSys,
            isSystemLowMemory = isLow
        )
    }
}
