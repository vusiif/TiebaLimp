package com.huanchengfly.tieba.post.utils

import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Global snapshot coordinator for Preferences DataStore.
 * Eliminates per-property runBlocking disk reads and redundant flow collector subscriptions
 * by maintaining an in-memory cached Preferences snapshot with a single continuous reactive flow.
 */
object PreferenceSnapshotCoordinator {
    private const val ATTACHED_LOAD_JOIN_TIMEOUT_MS = 250L

    private val dataStoreSnapshots = ConcurrentHashMap<DataStore<Preferences>, AtomicReference<Preferences>>()
    private val initialLoads = ConcurrentHashMap<DataStore<Preferences>, CompletableDeferred<Preferences>>()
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

    private fun getOrCreateInitialLoad(dataStore: DataStore<Preferences>): CompletableDeferred<Preferences> {
        initialLoads[dataStore]?.let { return it }
        val created = CompletableDeferred<Preferences>()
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
     * Retrieves the cached snapshot or loads all preferences once, joining an in-flight
     * [attach] warmup load when available to avoid redundant disk reads on the calling thread.
     * Subsequent queries for any key hit the in-memory snapshot with 0ms and zero disk I/O.
     */
    fun getOrLoadSnapshot(
        dataStore: DataStore<Preferences>,
        scope: CoroutineScope? = null
    ): Preferences {
        val existing = dataStoreSnapshots[dataStore]?.get()
        if (existing != null) return existing

        val ref = getOrCreateRef(dataStore)
        ref.get()?.let { return it }

        if (scope != null) {
            attach(dataStore, scope)
            // Re-check immediately in case attach populated the snapshot synchronously
            // or finished racing ahead before we block.
            ref.get()?.let { return it }
        }

        val loaded = runBlocking {
            val inFlight = initialLoads[dataStore]
            val fromAttached = if (inFlight != null && !inFlight.isCancelled) {
                runCatching {
                    withTimeoutOrNull(ATTACHED_LOAD_JOIN_TIMEOUT_MS) { inFlight.await() }
                }.getOrNull()
            } else {
                null
            }
            fromAttached ?: withContext(Dispatchers.IO) {
                dataStore.data.first()
            }
        }
        ref.compareAndSet(null, loaded)
        return ref.get() ?: loaded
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
        initialLoads.values.forEach { it.cancel() }
        initialLoads.clear()
        writeMutexes.clear()
    }
}
