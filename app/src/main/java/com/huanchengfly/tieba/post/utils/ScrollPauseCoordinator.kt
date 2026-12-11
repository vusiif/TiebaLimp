package com.huanchengfly.tieba.post.utils

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import com.github.panpf.sketch.request.PauseLoadWhenScrollingDrawableDecodeInterceptor
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.IdentityHashMap

/**
 * Thread-safe, reference-counted bridge between list scroll state and the global
 * [PauseLoadWhenScrollingDrawableDecodeInterceptor.scrolling] flag.
 *
 * Every scrolling list registers itself under its own owner token. The global flag is `true`
 * while at least one owner is scrolling, and is guaranteed to fall back to `false` once every
 * owner has stopped or been released, so image decoding can never stay paused forever.
 */
object ScrollPauseCoordinator {
    private val lock = Any()
    private val activeOwners = IdentityHashMap<Any, Unit>()

    @Volatile
    private var sink: (Boolean) -> Unit = { scrolling ->
        PauseLoadWhenScrollingDrawableDecodeInterceptor.scrolling = scrolling
    }

    /** Number of owners that currently report an in-progress scroll. */
    val activeScrollingCount: Int
        get() = synchronized(lock) { activeOwners.size }

    val isScrolling: Boolean
        get() = activeScrollingCount > 0

    /**
     * Marks [owner] as scrolling or idle. Calls are idempotent per owner, so a duplicated
     * `true`/`false` never skews the count.
     */
    fun setScrolling(owner: Any, scrolling: Boolean) {
        synchronized(lock) {
            val changed = if (scrolling) {
                activeOwners.put(owner, Unit) == null
            } else {
                activeOwners.remove(owner) != null
            }
            if (changed) {
                sink(activeOwners.isNotEmpty())
            }
        }
    }

    /** Releases [owner]; equivalent to `setScrolling(owner, false)`. */
    fun release(owner: Any) = setScrolling(owner, false)

    /** Redirects the aggregated flag, intended for unit tests. Pass `null` to restore the default. */
    internal fun setSinkForTesting(newSink: ((Boolean) -> Unit)?) {
        synchronized(lock) {
            activeOwners.clear()
            sink = newSink ?: { scrolling ->
                PauseLoadWhenScrollingDrawableDecodeInterceptor.scrolling = scrolling
            }
        }
    }
}

/**
 * Binds [state]'s `isScrollInProgress` to [ScrollPauseCoordinator] for the lifetime of the
 * composition. The contribution is always withdrawn on dispose.
 */
@Composable
fun ScrollPauseEffect(state: LazyListState) {
    val owner = remember(state) { Any() }
    DisposableEffect(owner) {
        onDispose { ScrollPauseCoordinator.release(owner) }
    }
    LaunchedEffect(owner, state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling -> ScrollPauseCoordinator.setScrolling(owner, scrolling) }
    }
}
