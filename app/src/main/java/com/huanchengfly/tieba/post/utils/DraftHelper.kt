package com.huanchengfly.tieba.post.utils

import androidx.compose.runtime.Immutable

import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.models.DraftModel
import com.huanchengfly.tieba.post.toMD5
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class SavedDraftItem(
    val hash: String,
    val model: DraftModel,
)

object DraftHelper {

    internal const val OUTBOX_HASH_PREFIX = "outbox_"

    private val draftScope = AppCoroutines.createSupervisedScope(Dispatchers.IO)
    internal val draftMutex = Mutex()
    private val memoryCache = ConcurrentHashMap<String, DraftModel>()

    private fun draftDao() = TiebaDatabase.getOrNull()?.draftDao()

    fun getDraftHash(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): String {
        val uid = accountUid?.takeIf { it.isNotBlank() } ?: "0"
        return "${uid}_${threadId}_${postId ?: 0}_${subPostId ?: 0}".toMD5()
    }

    fun getLegacyDraftHash(
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): String {
        return "${threadId}_${postId}_${subPostId}".toMD5()
    }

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

            val dao = draftDao() ?: return@withLock null
            val userDraft = dao.findByHash(userHash)
            if (userDraft != null && userDraft.content.isNotBlank()) {
                val model = DraftModel.deserialize(userDraft.content)
                if (!model.isBlank()) {
                    memoryCache[userHash] = model
                    return@withLock model
                }
            }

            val legacyHash = getLegacyDraftHash(threadId, postId, subPostId)
            val legacyDraft = dao.findByHash(legacyHash)
            if (legacyDraft != null && legacyDraft.content.isNotBlank()) {
                val model = DraftModel.deserialize(legacyDraft.content)
                if (!model.isBlank()) {
                    dao.upsertByHash(userHash, model.serialize())
                    dao.deleteByHash(legacyHash)
                    memoryCache[userHash] = model
                    return@withLock model
                }
            }
            null
        }
    }

    suspend fun loadDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): String? = loadDraftModel(accountUid, threadId, postId, subPostId)?.text?.takeIf { it.isNotBlank() }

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
        val dao = draftDao()
        if (!draft.isBlank()) {
            val cached = memoryCache[userHash]
            if (cached != null && cached.hasSameContent(draft)) {
                return
            }
            dao?.upsertByHash(userHash, draft.serialize())
            memoryCache[userHash] = draft
        } else {
            memoryCache.remove(userHash)
            dao?.deleteByHash(userHash)
        }
    }

    suspend fun saveDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null,
        content: String
    ) = saveDraft(accountUid, threadId, postId, subPostId, DraftModel(text = content))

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
            draftDao()?.deleteByHashes(userHash, legacyHash)
        }
    }

    suspend fun hasDraft(
        accountUid: String?,
        threadId: Long,
        postId: Long? = null,
        subPostId: Long? = null
    ): Boolean = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val userHash = getDraftHash(accountUid, threadId, postId, subPostId)
            if (memoryCache[userHash]?.isBlank() == false) return@withLock true
            val dao = draftDao() ?: return@withLock false
            if (dao.countByHash(userHash) > 0) return@withLock true
            val legacyHash = getLegacyDraftHash(threadId, postId, subPostId)
            dao.countByHash(legacyHash) > 0
        }
    }

    suspend fun cleanExpiredDrafts(maxAgeDays: Int = 30): Int = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val dao = draftDao() ?: return@withLock 0
            val cutoff = System.currentTimeMillis() - maxAgeDays * 24L * 60 * 60 * 1000
            val allDrafts = runCatching {
                dao.findExcludingPrefix("$OUTBOX_HASH_PREFIX%")
            }.getOrNull() ?: emptyList()
            var deletedCount = 0
            allDrafts.forEach { draft ->
                if (draft.hash.startsWith(OUTBOX_HASH_PREFIX)) return@forEach
                val model = DraftModel.deserialize(draft.content)
                if (model.isBlank() || (model.updateTimestamp in 1 until cutoff)) {
                    memoryCache.remove(draft.hash)
                    dao.deleteByHash(draft.hash)
                    deletedCount++
                }
            }
            deletedCount
        }
    }

    suspend fun getAllDrafts(): List<SavedDraftItem> = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val dao = draftDao() ?: return@withLock emptyList()
            val rows = runCatching {
                dao.findExcludingPrefix("$OUTBOX_HASH_PREFIX%")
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
            runCatching { (draftDao()?.deleteByHash(hash) ?: 0) > 0 }.getOrDefault(false)
        }
    }

    suspend fun clearAllDrafts() = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            memoryCache.clear()
            runCatching {
                draftDao()?.deleteExcludingPrefix("$OUTBOX_HASH_PREFIX%")
            }
        }
    }

    fun clearMemoryCache() {
        memoryCache.clear()
    }
}
