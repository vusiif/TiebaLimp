package com.huanchengfly.tieba.post.utils

import android.os.Looper
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.fromJson
import com.huanchengfly.tieba.post.models.ThreadHistoryInfoBean
import com.huanchengfly.tieba.post.models.database.History
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

object HistoryUtil {
    const val PAGE_SIZE = 100
    const val TYPE_FORUM = 1
    const val TYPE_THREAD = 2

    @VisibleForTesting
    internal var mainThreadChecker: () -> Boolean = {
        runCatching {
            val mainLooper = Looper.getMainLooper()
            mainLooper != null && Looper.myLooper() === mainLooper
        }.getOrDefault(false)
    }

    private fun dao() = TiebaDatabase.getOrNull()?.historyDao()

    fun deleteAll() {
        if (mainThreadChecker()) {
            scope.launch { runCatching { dao()?.deleteAll() } }
        } else {
            runCatching { dao()?.deleteAll() }
        }
    }

    @JvmOverloads
    fun saveHistory(history: History, async: Boolean = true, incrementCount: Boolean = true) {
        if (async || mainThreadChecker()) {
            saveOrUpdateAsync(history, incrementCount)
        } else {
            saveOrUpdate(history, incrementCount)
        }
    }

    val all: List<History>
        get() {
            if (mainThreadChecker()) return emptyList()
            return runCatching { dao()?.getTopAll(100) }.getOrNull() ?: emptyList()
        }

    @WorkerThread
    fun getAll(type: Int): List<History> {
        if (mainThreadChecker()) return emptyList()
        return runCatching { dao()?.getByType(type, PAGE_SIZE, 0) }.getOrNull() ?: emptyList()
    }

    fun getFlow(
        type: Int,
        page: Int
    ): Flow<List<History>> = flow {
        emit(dao()?.getByType(type, PAGE_SIZE, page * PAGE_SIZE) ?: emptyList())
    }.flowOn(Dispatchers.IO)

    @WorkerThread
    fun getHistory(data: String, type: Int = TYPE_THREAD): History? {
        if (mainThreadChecker()) return null
        return runCatching { dao()?.findByDataAndType(data, type) }.getOrNull()
    }

    @WorkerThread
    fun getThreadProgress(threadId: Long): ThreadHistoryInfoBean? {
        val history = getHistory(threadId.toString(), TYPE_THREAD) ?: return null
        return history.extras?.fromJson<ThreadHistoryInfoBean>()
    }

    @WorkerThread
    fun updateThreadProgress(threadId: Long, extras: String): Boolean {
        if (mainThreadChecker()) {
            scope.launch {
                runCatching { updateThreadProgressInternal(threadId, extras) }
            }
            return true
        }
        return updateThreadProgressInternal(threadId, extras)
    }

    @Synchronized
    private fun updateThreadProgressInternal(threadId: Long, extras: String): Boolean {
        val historyDao = dao() ?: return false
        val historyBean = historyDao.findByDataAndType(threadId.toString(), TYPE_THREAD)
        return if (historyBean != null) {
            historyDao.update(
                historyBean.copy(
                    timestamp = System.currentTimeMillis(),
                    extras = extras
                )
            ) > 0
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
        val historyDao = dao() ?: return false
        val historyBean = historyDao.findByDataAndType(history.data, history.type)
        if (historyBean != null) {
            val preserveExtras = history.type == TYPE_THREAD && shouldPreserveExistingProgress(
                existingTimestamp = historyBean.timestamp,
                incomingTimestamp = requestedTimestamp,
                existingExtras = historyBean.extras,
                incomingExtras = history.extras,
            )
            val effectiveTimestamp = maxOf(historyBean.timestamp, requestedTimestamp)
            val effectiveExtras = if (preserveExtras) historyBean.extras else (history.extras ?: historyBean.extras)
            val rows = historyDao.update(
                historyBean.copy(
                    timestamp = effectiveTimestamp,
                    title = history.title.ifBlank { historyBean.title },
                    extras = effectiveExtras,
                    avatar = history.avatar ?: historyBean.avatar,
                    username = history.username ?: historyBean.username,
                    count = if (incrementCount) historyBean.count + 1 else historyBean.count
                )
            )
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
        val saveHistory = history.copy(id = 0L, count = 1, timestamp = requestedTimestamp)
        runCatching { dao()?.insert(saveHistory) }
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
                    runCatching {
                        (dao()?.insert(history.copy(id = 0L, count = 1, timestamp = requestedTimestamp)) ?: -1L) > 0L
                    }.getOrDefault(false)
                }
            }
            callback?.invoke(success)
        }
    }
}
