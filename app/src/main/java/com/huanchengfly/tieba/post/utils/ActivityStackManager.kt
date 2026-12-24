package com.huanchengfly.tieba.post.utils

import android.app.Activity

internal class ActivityStackStore<T>(
    private val onFinish: (T) -> Unit,
) {
    private val items: MutableList<T> = mutableListOf()

    fun snapshot(): List<T> = synchronized(items) { items.toList() }

    fun add(item: T) {
        synchronized(items) {
            if (!items.contains(item)) {
                items.add(item)
            }
        }
    }

    fun remove(item: T, finish: Boolean = false) {
        val removed = synchronized(items) { items.remove(item) }
        if (removed && finish) {
            runCatching { onFinish(item) }
        }
    }

    fun removeAll() {
        val copy = synchronized(items) {
            val snapshot = items.toList()
            items.clear()
            snapshot
        }
        for (item in copy) {
            runCatching { onFinish(item) }
        }
    }
}

/**
 * Manages the global stack/list of active Activities for lifecycle tracking and batch destruction.
 */
object ActivityStackManager {
    private val store = ActivityStackStore<Activity> { it.finish() }

    val activities: List<Activity>
        get() = store.snapshot()

    fun addActivity(activity: Activity) = store.add(activity)

    @JvmOverloads
    fun removeActivity(activity: Activity, finish: Boolean = false) = store.remove(activity, finish)

    fun removeAllActivity() = store.removeAll()
}
