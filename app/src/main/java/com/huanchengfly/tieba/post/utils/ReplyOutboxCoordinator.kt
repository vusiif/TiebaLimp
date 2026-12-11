package com.huanchengfly.tieba.post.utils

import android.util.Log
import com.google.gson.annotations.SerializedName
import com.huanchengfly.tieba.post.models.database.Draft
import com.huanchengfly.tieba.post.repository.AddPostRepository
import com.huanchengfly.tieba.post.toMD5
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.litepal.LitePal
import java.io.IOException

data class PendingReplyItem(
    @SerializedName("id")
    val id: String,
    @SerializedName("account_uid")
    val accountUid: String?,
    @SerializedName("content")
    val content: String,
    @SerializedName("forum_id")
    val forumId: Long,
    @SerializedName("forum_name")
    val forumName: String,
    @SerializedName("thread_id")
    val threadId: Long,
    @Transient
    val tbs: String? = null,
    @SerializedName("post_id")
    val postId: Long? = null,
    @SerializedName("sub_post_id")
    val subPostId: Long? = null,
    @SerializedName("reply_user_id")
    val replyUserId: Long? = null,
    @SerializedName("created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @SerializedName("retry_count")
    val retryCount: Int = 0,
    @SerializedName("last_error")
    val lastError: String? = null,
) {
    fun targetKey(): String {
        val uid = accountUid?.takeIf { it.isNotBlank() } ?: "0"
        return "${uid}_${threadId}_${postId ?: 0}_${subPostId ?: 0}".toMD5()
    }

    override fun toString(): String {
        return "PendingReplyItem(id=$id, accountUid=$accountUid, contentLength=${content.length}, " +
            "forumId=$forumId, forumName=$forumName, threadId=$threadId, tbs=<redacted>, " +
            "postId=$postId, subPostId=$subPostId, replyUserId=$replyUserId, " +
            "createdAt=$createdAt, retryCount=$retryCount, lastError=$lastError)"
    }
}

interface OutboxStore {
    fun getAll(): List<PendingReplyItem>
    fun put(item: PendingReplyItem)
    fun remove(id: String)
}

class LitePalDraftOutboxStore : OutboxStore {
    override fun getAll(): List<PendingReplyItem> {
        val rows = LitePal.where("hash like ?", "${DraftHelper.OUTBOX_HASH_PREFIX}%")
            .find(Draft::class.java) ?: return emptyList()
        return rows.mapNotNull { row ->
            runCatching {
                GsonUtil.getGson().fromJson(row.content, PendingReplyItem::class.java)
            }.getOrNull()
        }
    }

    override fun put(item: PendingReplyItem) {
        val hash = "${DraftHelper.OUTBOX_HASH_PREFIX}${item.id}"
        val sanitized = if (item.tbs != null) item.copy(tbs = null) else item
        Draft(hash, GsonUtil.getGson().toJson(sanitized)).saveOrUpdate("hash = ?", hash)
    }

    override fun remove(id: String) {
        val hash = "${DraftHelper.OUTBOX_HASH_PREFIX}${id}"
        LitePal.deleteAll(Draft::class.java, "hash = ?", hash)
    }
}

/**
 * Transaction-safe outbox queue for replies that fail due to transient network errors.
 * Automatically retries queued replies when connectivity recovers and clears matching drafts.
 */
class ReplyOutboxManager(
    private val store: OutboxStore = LitePalDraftOutboxStore(),
    private val sender: suspend (PendingReplyItem) -> Unit = { item ->
        val resolvedTbs = item.accountUid
            ?.takeIf { it.isNotBlank() }
            ?.let { AccountUtil.getAccountInfoByUid(it)?.tbs?.takeIf { t -> t.isNotBlank() } }
            ?: AccountUtil.getLoginInfo()?.tbs?.takeIf { it.isNotBlank() }
            ?: item.tbs?.takeIf { it.isNotBlank() }
        AddPostRepository.addPost(
            content = item.content,
            forumId = item.forumId,
            forumName = item.forumName,
            threadId = item.threadId,
            tbs = resolvedTbs,
            postId = item.postId,
            subPostId = item.subPostId,
            replyUserId = item.replyUserId
        ).first()
    },
    private val onDelivered: suspend (PendingReplyItem) -> Unit = { item ->
        DraftHelper.clearDraft(item.accountUid, item.threadId, item.postId, item.subPostId)
    },
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()
    private val inFlightIds = mutableSetOf<String>()

    suspend fun enqueue(item: PendingReplyItem): Boolean = mutex.withLock {
        if (item.content.isBlank()) return@withLock false
        val existing = store.getAll()
        val duplicate = existing.firstOrNull {
            it.targetKey() == item.targetKey() && it.content == item.content
        }
        if (duplicate != null) {
            return@withLock false
        }
        store.put(item)
        true
    }

    suspend fun removeByTarget(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null,
    ) = mutex.withLock {
        val uid = accountUid?.takeIf { it.isNotBlank() } ?: "0"
        val key = "${uid}_${threadId}_${postId ?: 0}_${subPostId ?: 0}".toMD5()
        store.getAll().filter { it.targetKey() == key }.forEach { store.remove(it.id) }
    }

    suspend fun pendingCount(): Int = mutex.withLock {
        store.getAll().size
    }

    suspend fun getPendingItems(): List<PendingReplyItem> = mutex.withLock {
        store.getAll().sortedByDescending { it.createdAt }
    }

    suspend fun removeById(id: String): Boolean = mutex.withLock {
        val exists = store.getAll().any { it.id == id }
        if (exists) {
            store.remove(id)
        }
        exists
    }

    suspend fun clearAll() = mutex.withLock {
        store.getAll().forEach { store.remove(it.id) }
    }

    suspend fun retryItem(id: String, isNetworkAvailable: Boolean = true): Boolean {
        if (!isNetworkAvailable) return false
        val item = mutex.withLock {
            if (id in inFlightIds) return@withLock null
            val candidate = store.getAll().firstOrNull { it.id == id } ?: return@withLock null
            inFlightIds.add(candidate.id)
            candidate
        } ?: return false

        var delivered = false
        var failure: Throwable? = null
        try {
            sender(item)
            delivered = true
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            failure = t
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    try {
                        if (delivered) {
                            store.remove(item.id)
                        } else if (failure != null && isTransientNetworkError(failure)) {
                            if (store.getAll().any { it.id == item.id }) {
                                store.put(
                                    item.copy(
                                        retryCount = (item.retryCount + 1).coerceAtMost(MAX_RETRIES),
                                        lastError = failure.message
                                    )
                                )
                            }
                        }
                    } finally {
                        inFlightIds.remove(item.id)
                    }
                }
            }
        }
        if (delivered) {
            runCatching { onDelivered(item) }
        }
        return delivered
    }

    suspend fun flushPendingReplies(isNetworkAvailable: Boolean = true): Int {
        if (!isNetworkAvailable) return 0
        val candidateIds = mutex.withLock {
            val now = timeProvider()
            val items = store.getAll().sortedBy { it.createdAt }
            val ids = mutableListOf<String>()
            for (item in items) {
                if (item.id in inFlightIds) continue
                if (now - item.createdAt > OUTBOX_TTL_MS || item.retryCount >= MAX_RETRIES) {
                    store.remove(item.id)
                } else {
                    ids.add(item.id)
                }
            }
            ids
        }

        var deliveredCount = 0
        for (id in candidateIds) {
            val item = mutex.withLock {
                if (id in inFlightIds) return@withLock null
                val current = store.getAll().firstOrNull { it.id == id } ?: return@withLock null
                val now = timeProvider()
                if (now - current.createdAt > OUTBOX_TTL_MS || current.retryCount >= MAX_RETRIES) {
                    store.remove(current.id)
                    return@withLock null
                }
                inFlightIds.add(current.id)
                current
            } ?: continue

            var delivered = false
            var failure: Throwable? = null
            try {
                sender(item)
                delivered = true
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                failure = t
            } finally {
                withContext(NonCancellable) {
                    mutex.withLock {
                        try {
                            if (delivered) {
                                store.remove(item.id)
                            } else if (failure != null) {
                                if (isTransientNetworkError(failure)) {
                                    val nextRetry = item.retryCount + 1
                                    if (nextRetry >= MAX_RETRIES) {
                                        store.remove(item.id)
                                    } else if (store.getAll().any { it.id == item.id }) {
                                        store.put(
                                            item.copy(
                                                retryCount = nextRetry,
                                                lastError = failure.message
                                            )
                                        )
                                    }
                                } else {
                                    // Non-transient business/auth error: drop from retry queue so user draft stays untouched
                                    store.remove(item.id)
                                }
                            }
                        } finally {
                            inFlightIds.remove(item.id)
                        }
                    }
                }
            }

            if (delivered) {
                runCatching { onDelivered(item) }
                deliveredCount++
            }
        }
        return deliveredCount
    }

    companion object {
        const val MAX_RETRIES = 3
        const val OUTBOX_TTL_MS = 24L * 60L * 60L * 1000L

        fun isTransientNetworkError(throwable: Throwable): Boolean {
            var cur: Throwable? = throwable
            var depth = 0
            while (cur != null && depth < 6) {
                if (cur is IOException) return true
                cur = cur.cause
                depth++
            }
            return false
        }
    }
}

object ReplyOutboxCoordinator {
    private const val TAG = "ReplyOutboxCoordinator"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val manager = ReplyOutboxManager()

    suspend fun enqueue(item: PendingReplyItem): Boolean =
        runCatching { manager.enqueue(item) }.getOrDefault(false)

    suspend fun removeByTarget(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null,
    ) {
        runCatching {
            manager.removeByTarget(accountUid, threadId, postId, subPostId)
        }
    }

    suspend fun getPendingItems(): List<PendingReplyItem> =
        runCatching { manager.getPendingItems() }.getOrDefault(emptyList())

    suspend fun removeById(id: String): Boolean =
        runCatching { manager.removeById(id) }.getOrDefault(false)

    suspend fun clearAll() {
        runCatching { manager.clearAll() }
    }

    suspend fun retryItem(id: String): Boolean =
        runCatching { manager.retryItem(id, isNetworkAvailable = AppNetworkManager.isConnected) }
            .getOrDefault(false)

    suspend fun flushAll(): Int =
        runCatching { manager.flushPendingReplies(isNetworkAvailable = AppNetworkManager.isConnected) }
            .getOrDefault(0)

    fun flushPendingRepliesAsync() {
        if (!AppNetworkManager.isConnected) return
        scope.launch {
            runCatching {
                val sent = manager.flushPendingReplies(isNetworkAvailable = AppNetworkManager.isConnected)
                if (sent > 0) {
                    Log.i(TAG, "Delivered $sent pending offline reply(s)")
                }
            }
        }
    }
}
