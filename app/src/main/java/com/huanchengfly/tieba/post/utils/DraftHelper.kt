package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.models.DraftModel
import com.huanchengfly.tieba.post.models.database.Draft
import com.huanchengfly.tieba.post.toMD5
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.litepal.LitePal
import java.util.concurrent.ConcurrentHashMap

data class SavedDraftItem(
    val hash: String,
    val model: DraftModel,
)

object DraftHelper {

    internal const val OUTBOX_HASH_PREFIX = "outbox_"

    private val draftScope = AppCoroutines.createSupervisedScope(Dispatchers.IO)
    internal val draftMutex = Mutex()
    private val memoryCache = ConcurrentHashMap<String, DraftModel>()

    /**
     * Compute a user-scoped draft hash to isolate drafts across different accounts.
     */
    fun getDraftHash(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): String {
        val uid = accountUid?.takeIf { it.isNotBlank() } ?: "0"
        return "${uid}_${threadId}_${postId ?: 0}_${subPostId ?: 0}".toMD5()
    }

    /**
     * Legacy draft hash computation for backwards compatibility.
     */
    fun getLegacyDraftHash(
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): String {
        return "${threadId}_${postId}_${subPostId}".toMD5()
    }

    /**
     * Asynchronously loads a structured draft model (text + images + settings).
     * Queries L1 memory cache first, then user-scoped draft, falling back to legacy unscoped draft.
     */
    suspend fun loadDraftModel(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): DraftModel? = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val userHash = getDraftHash(accountUid, threadId, postId, subPostId)
            memoryCache[userHash]?.let { cached ->
                if (!cached.isBlank()) return@withLock cached
            }

            val userDraft = LitePal.where("hash = ?", userHash).findFirst(Draft::class.java)
            if (userDraft != null && userDraft.content.isNotBlank()) {
                val model = DraftModel.deserialize(userDraft.content)
                if (!model.isBlank()) {
                    memoryCache[userHash] = model
                    return@withLock model
                }
            }

            // Fallback to legacy draft
            val legacyHash = getLegacyDraftHash(threadId, postId, subPostId)
            val legacyDraft = LitePal.where("hash = ?", legacyHash).findFirst(Draft::class.java)
            if (legacyDraft != null && legacyDraft.content.isNotBlank()) {
                val model = DraftModel.deserialize(legacyDraft.content)
                if (!model.isBlank()) {
                    Draft(userHash, model.serialize()).saveOrUpdate("hash = ?", userHash)
                    LitePal.deleteAll(Draft::class.java, "hash = ?", legacyHash)
                    memoryCache[userHash] = model
                    return@withLock model
                }
            }
            null
        }
    }

    /**
     * Asynchronously loads draft text: queries user-scoped draft first,
     * falling back to legacy unscoped draft if not found.
     */
    suspend fun loadDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): String? = loadDraftModel(accountUid, threadId, postId, subPostId)?.text?.takeIf { it.isNotBlank() }

    /**
     * Save structured rich draft if content is non-blank, or delete draft entry if content is blank.
     * Serialized via [draftMutex] and deduplicated against L1 cache to avoid redundant SQLite writes.
     */
    suspend fun saveDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null,
        draft: DraftModel
    ) = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            saveDraftLocked(accountUid, threadId, postId, subPostId, draft)
        }
    }

    /**
     * Supervised fire-and-forget variant for Compose DisposableEffect.onDispose.
     * Ordered behind any in-flight clearDraft/saveDraft via [draftMutex].
     */
    fun saveDraftAsync(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null,
        draft: DraftModel
    ) {
        draftScope.launch {
            runCatching {
                draftMutex.withLock {
                    saveDraftLocked(accountUid, threadId, postId, subPostId, draft)
                }
            }
        }
    }

    private fun saveDraftLocked(
        accountUid: String?,
        threadId: Long,
        postId: Long?,
        subPostId: Long?,
        draft: DraftModel
    ) {
        val userHash = getDraftHash(accountUid, threadId, postId, subPostId)
        if (!draft.isBlank()) {
            val cached = memoryCache[userHash]
            if (cached != null && cached.hasSameContent(draft)) {
                return
            }
            Draft(userHash, draft.serialize()).saveOrUpdate("hash = ?", userHash)
            memoryCache[userHash] = draft
        } else {
            memoryCache.remove(userHash)
            LitePal.deleteAll(Draft::class.java, "hash = ?", userHash)
        }
    }

    /**
     * Save plain text draft (backward compatibility wrapper).
     */
    suspend fun saveDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null,
        content: String
    ) = saveDraft(accountUid, threadId, postId, subPostId, DraftModel(text = content))

    /**
     * Delete both user-scoped and legacy drafts upon successful reply.
     */
    suspend fun clearDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ) = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val userHash = getDraftHash(accountUid, threadId, postId, subPostId)
            val legacyHash = getLegacyDraftHash(threadId, postId, subPostId)
            memoryCache.remove(userHash)
            LitePal.deleteAll(Draft::class.java, "hash = ? or hash = ?", userHash, legacyHash)
        }
    }

    /**
     * Check if a draft exists for the given target.
     */
    suspend fun hasDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): Boolean = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val userHash = getDraftHash(accountUid, threadId, postId, subPostId)
            if (memoryCache[userHash]?.isBlank() == false) return@withLock true
            if (LitePal.where("hash = ?", userHash).count(Draft::class.java) > 0) return@withLock true
            val legacyHash = getLegacyDraftHash(threadId, postId, subPostId)
            LitePal.where("hash = ?", legacyHash).count(Draft::class.java) > 0
        }
    }

    /**
     * Purges expired drafts older than [maxAgeDays] to keep SQLite storage clean and compact.
     */
    suspend fun cleanExpiredDrafts(maxAgeDays: Int = 30): Int = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val cutoff = System.currentTimeMillis() - maxAgeDays * 24L * 60 * 60 * 1000
            val allDrafts = runCatching {
                LitePal.where("hash not like ?", "$OUTBOX_HASH_PREFIX%").find(Draft::class.java)
            }.getOrNull() ?: emptyList()
            var deletedCount = 0
            allDrafts.forEach { draft ->
                if (draft.hash.startsWith(OUTBOX_HASH_PREFIX)) return@forEach
                val model = DraftModel.deserialize(draft.content)
                if (model.isBlank() || (model.updateTimestamp in 1 until cutoff)) {
                    memoryCache.remove(draft.hash)
                    LitePal.deleteAll(Draft::class.java, "hash = ?", draft.hash)
                    deletedCount++
                }
            }
            deletedCount
        }
    }

    /**
     * Loads all non-empty user drafts (excluding outbox entries), sorted newest first.
     */
    suspend fun getAllDrafts(): List<SavedDraftItem> = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val rows = runCatching {
                LitePal.where("hash not like ?", "$OUTBOX_HASH_PREFIX%").find(Draft::class.java)
            }.getOrNull() ?: emptyList()
            rows.mapNotNull { row ->
                if (row.hash.startsWith(OUTBOX_HASH_PREFIX)) return@mapNotNull null
                val model = DraftModel.deserialize(row.content)
                if (model.isBlank()) null else SavedDraftItem(row.hash, model)
            }.sortedByDescending { it.model.updateTimestamp }
        }
    }

    suspend fun deleteDraftByHash(hash: String): Boolean = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            memoryCache.remove(hash)
            runCatching { LitePal.deleteAll(Draft::class.java, "hash = ?", hash) > 0 }.getOrDefault(false)
        }
    }

    suspend fun clearAllDrafts() = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            memoryCache.clear()
            runCatching {
                LitePal.deleteAll(Draft::class.java, "hash not like ?", "$OUTBOX_HASH_PREFIX%")
            }
        }
    }

    fun clearMemoryCache() {
        memoryCache.clear()
    }
}
