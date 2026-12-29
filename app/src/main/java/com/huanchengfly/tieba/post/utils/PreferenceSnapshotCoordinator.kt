package com.huanchengfly.tieba.post.utils

import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Global snapshot coordinator for Preferences DataStore.
 * Maintains an in-memory Preferences mirror backed by a single continuous reactive collector,
 * eliminating redundant flow subscriptions and unbounded blocking disk reads on the main thread.
 */
object PreferenceSnapshotCoordinator {
    internal const val COLD_START_AWAIT_TIMEOUT_MS = 300L

    private class InitialLoadHandle {
        val deferred = CompletableDeferred<Preferences>()
        val future = CompletableFuture<Preferences>()

        fun complete(prefs: Preferences) {
            deferred.complete(prefs)
            future.complete(prefs)
        }

        fun cancel(cause: CancellationException) {
            deferred.cancel(cause)
            future.cancel(false)
        }

        fun completeExceptionally(t: Throwable) {
            deferred.completeExceptionally(t)
            future.completeExceptionally(t)
        }
    }

    private val dataStoreSnapshots = ConcurrentHashMap<DataStore<Preferences>, AtomicReference<Preferences>>()
    private val initialLoads = ConcurrentHashMap<DataStore<Preferences>, InitialLoadHandle>()
    private val writeMutexes = ConcurrentHashMap<DataStore<Preferences>, Mutex>()
    private val listeningDataStores = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<DataStore<Preferences>, Boolean>())
    )

    internal fun getWriteMutex(dataStore: DataStore<Preferences>): Mutex {
        writeMutexes[dataStore]?.let { return it }
        val created = Mutex()
        return writeMutexes.putIfAbsent(dataStore, created) ?: created
    }

    private fun getOrCreateRef(dataStore: DataStore<Preferences>): AtomicReference<Preferences> {
        dataStoreSnapshots[dataStore]?.let { return it }
        val created = AtomicReference<Preferences>(null)
        return dataStoreSnapshots.putIfAbsent(dataStore, created) ?: created
    }

    private fun getOrCreateInitialLoad(dataStore: DataStore<Preferences>): InitialLoadHandle {
        initialLoads[dataStore]?.let { return it }
        val created = InitialLoadHandle()
        return initialLoads.putIfAbsent(dataStore, created) ?: created
    }

    /**
     * Attaches a single continuous collector to observe and mirror DataStore changes into memory.
     */
    fun attach(dataStore: DataStore<Preferences>, scope: CoroutineScope) {
        if (listeningDataStores.add(dataStore)) {
            val ref = getOrCreateRef(dataStore)
            val initialLoad = getOrCreateInitialLoad(dataStore)
            scope.launch {
                try {
                    dataStore.data.collect { newPrefs ->
                        ref.set(newPrefs)
                        initialLoad.complete(newPrefs)
                    }
                } catch (e: CancellationException) {
                    initialLoad.cancel(e)
                    initialLoads.remove(dataStore, initialLoad)
                    listeningDataStores.remove(dataStore)
                    throw e
                } catch (t: Throwable) {
                    initialLoad.completeExceptionally(t)
                    initialLoads.remove(dataStore, initialLoad)
                    listeningDataStores.remove(dataStore)
                }
            }
        }
    }

    /**
     * Returns current in-memory cached snapshot if available.
     */
    fun getSnapshot(dataStore: DataStore<Preferences>): Preferences? {
        return dataStoreSnapshots[dataStore]?.get()
    }

    /**
     * Non-blocking suspending counterpart of [getOrLoadSnapshot] for coroutine callers.
     */
    suspend fun awaitSnapshot(
        dataStore: DataStore<Preferences>,
        scope: CoroutineScope = AppCoroutines.ioScope,
    ): Preferences {
        dataStoreSnapshots[dataStore]?.get()?.let { return it }
        attach(dataStore, scope)
        dataStoreSnapshots[dataStore]?.get()?.let { return it }
        val handle = getOrCreateInitialLoad(dataStore)
        return runCatching { handle.deferred.await() }.getOrElse {
            dataStoreSnapshots[dataStore]?.get() ?: emptyPreferences()
        }
    }

    /**
     * Retrieves the cached snapshot or joins the single in-flight [attach] warmup load with a
     * strict upper timeout bound ([timeoutMs]) so slow storage can never stall the main thread
     * into an ANR. Subsequent reads hit the in-memory snapshot with zero I/O.
     */
    fun getOrLoadSnapshot(
        dataStore: DataStore<Preferences>,
        scope: CoroutineScope? = null,
        timeoutMs: Long = COLD_START_AWAIT_TIMEOUT_MS,
    ): Preferences {
        dataStoreSnapshots[dataStore]?.get()?.let { return it }

        val ref = getOrCreateRef(dataStore)
        ref.get()?.let { return it }

        attach(dataStore, scope ?: AppCoroutines.ioScope)
        // Re-check immediately in case attach populated the snapshot synchronously
        // (e.g. Dispatchers.Unconfined in tests or already-warmed collector).
        ref.get()?.let { return it }

        val handle = initialLoads[dataStore]
        val loaded = if (handle != null && !handle.future.isCancelled && timeoutMs > 0L) {
            runCatching {
                handle.future.get(timeoutMs, TimeUnit.MILLISECONDS)
            }.getOrNull()
        } else {
            null
        }
        if (loaded != null) {
            ref.compareAndSet(null, loaded)
            return ref.get() ?: loaded
        }
        // Fallback to emptyPreferences while background attach continues warming the real snapshot.
        return ref.get() ?: emptyPreferences()
    }

    /**
     * Atomically updates the in-memory snapshot ahead of async disk serialization using a
     * lock-free CAS loop so concurrent updates cannot be lost.
     */
    fun updateSnapshot(dataStore: DataStore<Preferences>, update: (MutablePreferences) -> Unit) {
        val ref = dataStoreSnapshots[dataStore] ?: return
        while (true) {
            val current = ref.get() ?: return
            val mutable = current.toMutablePreferences()
            update(mutable)
            val updated = mutable.toPreferences()
            if (ref.compareAndSet(current, updated)) {
                return
            }
        }
    }

    @VisibleForTesting
    fun setSnapshotForTesting(dataStore: DataStore<Preferences>, preferences: Preferences?) {
        val ref = getOrCreateRef(dataStore)
        ref.set(preferences)
        if (preferences != null) {
            initialLoads[dataStore]?.complete(preferences)
        }
    }

    @VisibleForTesting
    fun clear() {
        dataStoreSnapshots.clear()
        listeningDataStores.clear()
        initialLoads.values.forEach { it.cancel(CancellationException("Coordinator cleared")) }
        initialLoads.clear()
        writeMutexes.clear()
    }
}
