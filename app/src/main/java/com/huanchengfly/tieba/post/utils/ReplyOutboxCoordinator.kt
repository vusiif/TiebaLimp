package com.huanchengfly.tieba.post.utils

import android.util.Log
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.repository.AddPostRepository
import com.huanchengfly.tieba.post.toMD5
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.encodeToString
import java.io.IOException

@Serializable
data class PendingReplyItem(
    @SerialName("id")
    val id: String = "",
    @SerialName("account_uid")
    val accountUid: String? = null,
    @SerialName("content")
    val content: String = "",
    @SerialName("forum_id")
    val forumId: Long = 0L,
    @SerialName("forum_name")
    val forumName: String = "",
    @SerialName("thread_id")
    val threadId: Long = 0L,
    @Transient
    val tbs: String? = null,
    @SerialName("post_id")
    val postId: Long? = null,
    @SerialName("sub_post_id")
    val subPostId: Long? = null,
    @SerialName("reply_user_id")
    val replyUserId: Long? = null,
    @SerialName("created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @SerialName("retry_count")
    val retryCount: Int = 0,
    @SerialName("last_error")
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

    suspend fun getAllSuspend(): List<PendingReplyItem> = getAll()
    suspend fun putSuspend(item: PendingReplyItem) = put(item)
    suspend fun removeSuspend(id: String) = remove(id)
}

class RoomDraftOutboxStore : OutboxStore {
    private fun dao() = TiebaDatabase.getOrNull()?.draftDao()

    private fun getAllLocked(): List<PendingReplyItem> {
        val draftDao = dao() ?: return emptyList()
        val rows = draftDao.findByPrefix("${DraftHelper.OUTBOX_HASH_PREFIX}%")
        val items = mutableListOf<PendingReplyItem>()
        for (row in rows) {
            val parsed = runCatching {
                AppJson.decodeFromString<PendingReplyItem>(row.content)
            }.getOrNull()
            if (parsed != null && parsed.id.isNotBlank()) {
                items.add(parsed)
            } else {
                // Purge corrupted outbox rows so they do not linger permanently
                runCatching {
                    draftDao.deleteByHash(row.hash)
                }
            }
        }
        return items
    }

    private fun putLocked(item: PendingReplyItem) {
        val hash = "${DraftHelper.OUTBOX_HASH_PREFIX}${item.id}"
        val sanitized = if (item.tbs != null) item.copy(tbs = null) else item
        dao()?.upsertByHash(hash, AppJson.encodeToString(sanitized))
    }

    private fun removeLocked(id: String) {
        val hash = "${DraftHelper.OUTBOX_HASH_PREFIX}${id}"
        dao()?.deleteByHash(hash)
    }

    override fun getAll(): List<PendingReplyItem> = runBlocking(Dispatchers.IO) {
        getAllSuspend()
    }

    override fun put(item: PendingReplyItem) = runBlocking(Dispatchers.IO) {
        putSuspend(item)
    }

    override fun remove(id: String) = runBlocking(Dispatchers.IO) {
        removeSuspend(id)
    }

    override suspend fun getAllSuspend(): List<PendingReplyItem> = withContext(Dispatchers.IO) {
        DraftHelper.draftMutex.withLock {
            getAllLocked()
        }
    }

    override suspend fun putSuspend(item: PendingReplyItem) = withContext(Dispatchers.IO) {
        DraftHelper.draftMutex.withLock {
            putLocked(item)
        }
    }

    override suspend fun removeSuspend(id: String) = withContext(Dispatchers.IO) {
        DraftHelper.draftMutex.withLock {
            removeLocked(id)
        }
    }
}

internal class AccountMismatchDeferredException(message: String) : IllegalStateException(message)

/**
 * Transaction-safe outbox queue for replies that fail due to transient network errors.
 * Automatically retries queued replies when connectivity recovers and clears matching drafts.
 */
class ReplyOutboxManager(
    private val store: OutboxStore = RoomDraftOutboxStore(),
    private val sender: suspend (PendingReplyItem) -> Unit = defaultSender,
    private val onDelivered: suspend (PendingReplyItem) -> Unit = { item ->
        DraftHelper.clearDraft(item.accountUid, item.threadId, item.postId, item.subPostId)
    },
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val activeAccountUidProvider: (() -> String?)? = null,
) {
    private val mutex = Mutex()
    private val inFlightIds = mutableSetOf<String>()

    private fun isEligibleForActiveAccount(item: PendingReplyItem): Boolean {
        val provider = activeAccountUidProvider
            ?: if (sender === defaultSender) ({ AccountUtil.getUid() }) else return true
        return isMatchingAccountUid(item.accountUid, provider())
    }

    private suspend fun handleDeliveryOutcomeLocked(
        item: PendingReplyItem,
        delivered: Boolean,
        failure: Throwable?,
    ) {
        if (delivered) {
            store.removeSuspend(item.id)
        } else if (failure != null) {
            if (failure is AccountMismatchDeferredException) {
                // Active account changed or is unavailable; defer cleanly without consuming retries
                return
            }
            if (isTransientNetworkError(failure)) {
                val nextRetry = item.retryCount + 1
                if (nextRetry >= MAX_RETRIES) {
                    store.removeSuspend(item.id)
                } else if (store.getAllSuspend().any { it.id == item.id }) {
                    store.putSuspend(
                        item.copy(
                            retryCount = nextRetry,
                            lastError = failure.message
                        )
                    )
                }
            } else {
                // Non-transient business/auth error: drop from retry queue so user draft stays untouched
                store.removeSuspend(item.id)
            }
        }
    }

    suspend fun enqueue(item: PendingReplyItem): Boolean = mutex.withLock {
        if (item.content.isBlank()) return@withLock false
        val existing = store.getAllSuspend()
        val duplicate = existing.firstOrNull {
            it.targetKey() == item.targetKey() && it.content == item.content
        }
        if (duplicate != null) {
            return@withLock false
        }
        store.putSuspend(item)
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
        store.getAllSuspend().filter { it.targetKey() == key }.forEach { store.removeSuspend(it.id) }
    }

    suspend fun pendingCount(): Int = mutex.withLock {
        store.getAllSuspend().size
    }

    suspend fun getPendingItems(): List<PendingReplyItem> = mutex.withLock {
        store.getAllSuspend().sortedByDescending { it.createdAt }
    }

    suspend fun removeById(id: String): Boolean = mutex.withLock {
        val exists = store.getAllSuspend().any { it.id == id }
        if (exists) {
            store.removeSuspend(id)
        }
        exists
    }

    suspend fun clearAll() = mutex.withLock {
        store.getAllSuspend().forEach { store.removeSuspend(it.id) }
    }

    suspend fun retryItem(id: String, isNetworkAvailable: Boolean = true): Boolean {
        if (!isNetworkAvailable) return false
        val item = mutex.withLock {
            if (id in inFlightIds) return@withLock null
            val candidate = store.getAllSuspend().firstOrNull { it.id == id } ?: return@withLock null
            if (!isEligibleForActiveAccount(candidate)) return@withLock null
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
                        handleDeliveryOutcomeLocked(item, delivered, failure)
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
            val items = store.getAllSuspend().sortedBy { it.createdAt }
            val ids = mutableListOf<String>()
            for (item in items) {
                if (item.id in inFlightIds) continue
                if (now - item.createdAt > OUTBOX_TTL_MS || item.retryCount >= MAX_RETRIES) {
                    store.removeSuspend(item.id)
                } else if (isEligibleForActiveAccount(item)) {
                    ids.add(item.id)
                }
            }
            ids
        }

        var deliveredCount = 0
        for (id in candidateIds) {
            val item = mutex.withLock {
                if (id in inFlightIds) return@withLock null
                val current = store.getAllSuspend().firstOrNull { it.id == id } ?: return@withLock null
                val now = timeProvider()
                if (now - current.createdAt > OUTBOX_TTL_MS || current.retryCount >= MAX_RETRIES) {
                    store.removeSuspend(current.id)
                    return@withLock null
                }
                if (!isEligibleForActiveAccount(current)) {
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
                            handleDeliveryOutcomeLocked(item, delivered, failure)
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

        internal val defaultSender: suspend (PendingReplyItem) -> Unit = { item ->
            val itemUid = item.accountUid?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw AccountMismatchDeferredException("Pending reply ${item.id} is missing accountUid")
            val activeAccount = AccountUtil.getLoginInfo()
            val activeUid = activeAccount?.uid?.trim()?.takeIf { it.isNotEmpty() }
            if (activeUid == null || itemUid != activeUid) {
                throw AccountMismatchDeferredException(
                    "Deferring pending reply ${item.id}: active account UID does not match queued account"
                )
            }
            val resolvedTbs = activeAccount.tbs.takeIf { it.isNotBlank() }
                ?: item.tbs?.takeIf { it.isNotBlank() }
                ?: throw AccountMismatchDeferredException(
                    "Deferring pending reply ${item.id}: active account has no valid tbs"
                )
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
        }

        fun isMatchingAccountUid(itemAccountUid: String?, activeAccountUid: String?): Boolean {
            val itemUid = itemAccountUid?.trim()
            val activeUid = activeAccountUid?.trim()
            return !itemUid.isNullOrEmpty() && !activeUid.isNullOrEmpty() && itemUid == activeUid
        }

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
    private val manager = ReplyOutboxManager(
        activeAccountUidProvider = { AccountUtil.getUid() }
    )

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
