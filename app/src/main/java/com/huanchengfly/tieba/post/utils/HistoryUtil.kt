package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.fromJson
import com.huanchengfly.tieba.post.models.ThreadHistoryInfoBean
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.utils.extension.findFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.litepal.LitePal
import org.litepal.crud.async.FindMultiExecutor
import org.litepal.extension.deleteAll
import org.litepal.extension.find
import org.litepal.extension.findAsync
import org.litepal.extension.findFirstAsync

object HistoryUtil {
    const val PAGE_SIZE = 100
    const val TYPE_FORUM = 1
    const val TYPE_THREAD = 2
    fun deleteAll() {
        LitePal.deleteAll<History>()
    }

    @JvmOverloads
    fun saveHistory(history: History, async: Boolean = true, incrementCount: Boolean = true) {
        if (async) {
            saveOrUpdateAsync(history, incrementCount)
        } else {
            saveOrUpdate(history, incrementCount)
        }
    }

    val all: List<History>
        get() = LitePal.order("timestamp desc, count desc").limit(100).find<History>()

    fun getAll(type: Int): List<History> {
        return LitePal.order("timestamp desc, count desc").where("type = ?", type.toString())
            .limit(PAGE_SIZE)
            .find<History>()
    }

    fun getAllAsync(type: Int): FindMultiExecutor<History> {
        return LitePal.order("timestamp desc, count desc").where("type = ?", type.toString())
            .limit(PAGE_SIZE)
            .findAsync<History>()
    }

    fun getFlow(
        type: Int,
        page: Int
    ): Flow<List<History>> {
        return LitePal.where("type = ?", "$type")
            .order("timestamp desc, count desc")
            .limit(PAGE_SIZE)
            .offset(page * 100)
            .findFlow()
    }

    fun getHistory(data: String, type: Int = TYPE_THREAD): History? {
        return LitePal.where("data = ? and type = ?", data, type.toString()).findFirst(History::class.java)
    }

    fun getThreadProgress(threadId: Long): ThreadHistoryInfoBean? {
        val history = getHistory(threadId.toString(), TYPE_THREAD) ?: return null
        return history.extras?.fromJson<ThreadHistoryInfoBean>()
    }

    fun updateThreadProgress(threadId: Long, extras: String): Boolean = synchronized(this) {
        val historyBean = LitePal.where("data = ? and type = ?", threadId.toString(), TYPE_THREAD.toString())
            .findFirst(History::class.java)
        if (historyBean != null) {
            historyBean.copy(
                timestamp = System.currentTimeMillis(),
                extras = extras
            ).update(historyBean.id) > 0
        } else {
            false
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = AppCoroutines.createSupervisedScope(Dispatchers.IO.limitedParallelism(1))

    internal fun shouldPreserveExistingProgress(
        existingTimestamp: Long,
        incomingTimestamp: Long,
        existingExtras: String?,
        incomingExtras: String?,
    ): Boolean {
        if (incomingTimestamp < existingTimestamp) return true
        if (incomingExtras.isNullOrBlank() || existingExtras.isNullOrBlank()) return false
        val existingBean = runCatching { existingExtras.fromJson<ThreadHistoryInfoBean>() }.getOrNull()
            ?: return false
        val incomingBean = runCatching { incomingExtras.fromJson<ThreadHistoryInfoBean>() }.getOrNull()
            ?: return false
        val existingPid = existingBean.pid?.toLongOrNull() ?: 0L
        val incomingPid = incomingBean.pid?.toLongOrNull() ?: 0L
        // Prevent a blank/unloaded placeholder (pid == 0) from clobbering saved floor progress
        return existingPid > 0L && incomingPid == 0L
    }

    private fun update(
        history: History,
        incrementCount: Boolean = true,
        requestedTimestamp: Long = System.currentTimeMillis(),
    ): Boolean {
        val historyBean = LitePal.where("data = ? and type = ?", history.data, history.type.toString()).findFirst(
            History::class.java
        )
        if (historyBean != null) {
            val preserveExtras = history.type == TYPE_THREAD && shouldPreserveExistingProgress(
                existingTimestamp = historyBean.timestamp,
                incomingTimestamp = requestedTimestamp,
                existingExtras = historyBean.extras,
                incomingExtras = history.extras,
            )
            val effectiveTimestamp = maxOf(historyBean.timestamp, requestedTimestamp)
            val effectiveExtras = if (preserveExtras) historyBean.extras else (history.extras ?: historyBean.extras)
            val rows = historyBean.copy(
                timestamp = effectiveTimestamp,
                title = history.title.ifBlank { historyBean.title },
                extras = effectiveExtras,
                avatar = history.avatar ?: historyBean.avatar,
                username = history.username ?: historyBean.username,
                count = if (incrementCount) historyBean.count + 1 else historyBean.count
            ).update(historyBean.id)
            return rows > 0
        }
        return false
    }

    @Synchronized
    private fun saveOrUpdate(history: History, incrementCount: Boolean = true) {
        val requestedTimestamp = System.currentTimeMillis()
        if (update(history, incrementCount, requestedTimestamp)) {
            return
        }
        val saveHistory = history.copy(count = 1, timestamp = requestedTimestamp)
        saveHistory.save()
    }

    private fun saveOrUpdateAsync(
        history: History,
        incrementCount: Boolean = true,
        callback: ((Boolean) -> Unit)? = null
    ) {
        val requestedTimestamp = System.currentTimeMillis()
        scope.launch {
            val success = synchronized(HistoryUtil) {
                if (update(history, incrementCount, requestedTimestamp)) {
                    true
                } else {
                    history.copy(count = 1, timestamp = requestedTimestamp).save()
                }
            }
            callback?.invoke(success)
        }
    }
}