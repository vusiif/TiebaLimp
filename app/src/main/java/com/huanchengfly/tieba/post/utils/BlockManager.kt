package com.huanchengfly.tieba.post.utils

import androidx.compose.runtime.Immutable

import android.os.Looper
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.huanchengfly.tieba.post.api.models.MessageListBean
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.models.database.Block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.concurrent.CopyOnWriteArrayList

object BlockManager {
    @Serializable
    data class BlockRuleDto(
        val category: Int = -1,
        val type: Int = -1,
        val keywords: List<String?>? = null,
        val username: String? = null,
        val uid: String? = null,
        val pattern: String? = null,
        val minLevel: Int? = null,
        val ipRegion: String? = null,
        val forum: String? = null,
    )

    sealed interface FilterResult {
        data object Allowed : FilterResult
        data class Blocked(
            val type: Int,
            val reason: String,
            val ruleId: Long = 0L,
            val matchedTarget: String = "",
        ) : FilterResult
    }

    @Immutable
    data class SimulationResult(
        val isBlocked: Boolean,
        val isWhitelisted: Boolean,
        val hitRule: Block? = null,
        val reason: String = "",
    )

    var rulesVersion by mutableIntStateOf(0)
        private set

    private val lock = Any()
    private val blockList: MutableList<Block> = CopyOnWriteArrayList()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val blockIoScope = AppCoroutines.createSupervisedScope(Dispatchers.IO.limitedParallelism(1))

    @VisibleForTesting
    internal var mainThreadChecker: () -> Boolean = {
        runCatching {
            val mainLooper = Looper.getMainLooper()
            mainLooper != null && Looper.myLooper() === mainLooper
        }.getOrDefault(false)
    }

    val blackList: List<Block>
        get() = blockList.filter { it.category == Block.CATEGORY_BLACK_LIST }

    val whiteList: List<Block>
        get() = blockList.filter { it.category == Block.CATEGORY_WHITE_LIST }

    fun isDangerousRegexPattern(pattern: String?): Boolean =
        BlockFilterUtil.isDangerousRegexPattern(pattern)

    fun normalizeIpAddress(ip: String?): String =
        BlockFilterUtil.normalizeIpAddress(ip)

    fun matchesForumScope(ruleForum: String?, currentForum: String?): Boolean =
        BlockFilterUtil.matchesForumScope(ruleForum, currentForum)

    fun validateAndNormalize(block: Block): Pair<Block, BlockFilterUtil.RuleValidationResult> {
        val normalized = BlockFilterUtil.normalizeBlock(block)
        val validation = BlockFilterUtil.validateBlockRule(normalized)
        return normalized to validation
    }

    fun addBlockValidated(block: Block): Result<Block> = synchronized(lock) {
        val (normalized, validation) = validateAndNormalize(block)
        if (validation is BlockFilterUtil.RuleValidationResult.Invalid) {
            return@synchronized Result.failure(IllegalArgumentException(validation.reason))
        }
        if (BlockRuleJsonHelper.isDuplicateRule(blockList, normalized)) {
            return@synchronized Result.failure(IllegalStateException("已存在相同的屏蔽规则"))
        }
        if (mainThreadChecker()) {
            return@synchronized Result.failure(
                IllegalStateException("Cannot access database on the main thread; use addBlockAsync()")
            )
        }
        val insertedId = runCatching {
            TiebaDatabase.getOrNull()?.blockDao()?.insert(normalized) ?: -1L
        }.getOrDefault(-1L)
        if (insertedId <= 0L) {
            return@synchronized Result.failure(IllegalStateException("保存屏蔽规则失败"))
        }
        val persistedBlock = normalized.copy(id = insertedId)
        blockList.add(persistedBlock)
        val persistedPattern = persistedBlock.pattern
        if (persistedBlock.type == Block.TYPE_REGEX && !persistedPattern.isNullOrBlank()) {
            BlockRuleMatcher.evictPattern(persistedPattern)
        }
        rulesVersion++
        Result.success(persistedBlock)
    }

    fun addBlock(block: Block) {
        if (mainThreadChecker()) {
            addBlockAsync(block)
            return
        }
        addBlockValidated(block).getOrThrow()
    }

    fun addBlockAsync(
        block: Block,
        callback: ((Boolean) -> Unit)? = null,
    ) {
        blockIoScope.launch {
            val result = addBlockValidated(block)
            callback?.invoke(result.isSuccess)
        }
    }

    fun removeBlock(id: Long) {
        synchronized(lock) {
            val removed = blockList.firstOrNull { it.id == id }
            blockList.removeAll { it.id == id }
            val removedPattern = removed?.pattern
            if (removed?.type == Block.TYPE_REGEX && !removedPattern.isNullOrBlank()) {
                BlockRuleMatcher.evictPattern(removedPattern)
            }
            rulesVersion++
        }
        if (mainThreadChecker()) {
            blockIoScope.launch {
                runCatching { TiebaDatabase.getOrNull()?.blockDao()?.deleteById(id) }
            }
        } else {
            runCatching { TiebaDatabase.getOrNull()?.blockDao()?.deleteById(id) }
        }
    }

    fun clearAll(category: Int? = null) {
        synchronized(lock) {
            if (category == null) {
                blockList.clear()
            } else {
                blockList.removeAll { it.category == category }
            }
            BlockRuleMatcher.clearCache()
            rulesVersion++
        }
        if (mainThreadChecker()) {
            blockIoScope.launch {
                runCatching {
                    val dao = TiebaDatabase.getOrNull()?.blockDao() ?: return@launch
                    if (category == null) dao.deleteAll() else dao.deleteByCategory(category)
                }
            }
        } else {
            runCatching {
                val dao = TiebaDatabase.getOrNull()?.blockDao() ?: return
                if (category == null) dao.deleteAll() else dao.deleteByCategory(category)
            }
        }
    }

    fun init() {
        blockIoScope.launch {
            val blocks = runCatching { TiebaDatabase.getOrNull()?.blockDao()?.getAll() }.getOrNull()
                ?: return@launch
            synchronized(lock) {
                blockList.clear()
                blockList.addAll(blocks)
                BlockRuleMatcher.clearCache()
                rulesVersion++
            }
        }
    }

    fun isWhitelistedUser(userId: Long = 0L, userName: String? = null, forumName: String? = null): Boolean =
        BlockRuleMatcher.isWhitelistedUser(blockList, userId, userName, forumName)

    fun checkBlockContent(content: CharSequence?, forumName: String? = null): FilterResult =
        BlockRuleMatcher.checkBlockContent(blockList, content, forumName)

    fun checkBlockUser(userId: Long = 0L, userName: String? = null, forumName: String? = null): FilterResult =
        BlockRuleMatcher.checkBlockUser(blockList, userId, userName, forumName)

    fun checkBlockIp(rawIp: String?, forumName: String? = null): FilterResult =
        BlockRuleMatcher.checkBlockIp(blockList, rawIp, forumName)

    fun checkBlockLevel(level: Int, forumName: String? = null): FilterResult =
        BlockRuleMatcher.checkBlockLevel(blockList, level, forumName)

    fun shouldBlockContent(content: CharSequence?, forumName: String? = null): Boolean =
        checkBlockContent(content, forumName) is FilterResult.Blocked

    fun shouldBlockUser(userId: Long = 0L, userName: String? = null, forumName: String? = null): Boolean =
        checkBlockUser(userId, userName, forumName) is FilterResult.Blocked

    fun shouldBlockIp(rawIp: String?, forumName: String? = null): Boolean =
        checkBlockIp(rawIp, forumName) is FilterResult.Blocked

    fun shouldBlockLevel(level: Int, forumName: String? = null): Boolean =
        checkBlockLevel(level, forumName) is FilterResult.Blocked

    fun shouldBlock(content: String): Boolean = shouldBlockContent(content)

    fun shouldBlock(userId: Long = 0L, userName: String? = null): Boolean = shouldBlockUser(userId, userName)

    fun simulateCheck(
        content: String = "",
        userId: Long = 0L,
        userName: String = "",
        userLevel: Int = 0,
        userIp: String = "",
        forumName: String = "",
    ): SimulationResult = BlockRuleMatcher.simulateCheck(
        blockList = blockList,
        content = content,
        userId = userId,
        userName = userName,
        userLevel = userLevel,
        userIp = userIp,
        forumName = forumName,
    )

    fun exportRulesJson(): String =
        BlockRuleJsonHelper.exportRulesJson(blockList)

    fun isDuplicateRule(newBlock: Block): Boolean = synchronized(lock) {
        BlockRuleJsonHelper.isDuplicateRule(blockList, BlockFilterUtil.normalizeBlock(newBlock))
    }

    fun importRulesFromJson(json: String): Int {
        val blocksToSave = synchronized(lock) {
            BlockRuleJsonHelper.parseRulesFromJson(json, blockList)
                .map { BlockFilterUtil.normalizeBlock(it) }
                .filter { BlockFilterUtil.validateBlockRule(it) is BlockFilterUtil.RuleValidationResult.Valid }
        }
        if (blocksToSave.isEmpty()) return 0

        if (mainThreadChecker()) {
            blockIoScope.launch {
                val deduped = synchronized(lock) {
                    val pending = mutableListOf<Block>()
                    for (candidate in blocksToSave) {
                        if (!BlockRuleJsonHelper.isDuplicateRule(blockList, candidate) &&
                            !BlockRuleJsonHelper.isDuplicateRule(pending, candidate)
                        ) {
                            pending.add(candidate)
                        }
                    }
                    pending
                }
                if (deduped.isEmpty()) return@launch
                val persistedBlocks = persistBlocksTransactionally(deduped) ?: return@launch
                synchronized(lock) {
                    blockList.addAll(persistedBlocks)
                    BlockRuleMatcher.clearCache()
                    rulesVersion++
                }
            }
            return blocksToSave.size
        }

        return synchronized(lock) {
            val persistedBlocks = persistBlocksTransactionally(blocksToSave) ?: return@synchronized 0
            blockList.addAll(persistedBlocks)
            BlockRuleMatcher.clearCache()
            rulesVersion++
            persistedBlocks.size
        }
    }

    private fun persistBlocksTransactionally(blocksToSave: List<Block>): List<Block>? {
        val db = TiebaDatabase.getOrNull() ?: return null
        return runCatching {
            val ids = db.blockDao().insertAll(blocksToSave)
            blocksToSave.zip(ids) { block, id -> block.copy(id = id) }
        }.getOrNull()
    }

    fun ThreadInfo.checkBlock(forumName: String? = null): FilterResult =
        BlockExtensions.checkBlockThread(this, forumName)

    fun ThreadInfo.shouldBlock(forumName: String? = null): Boolean =
        checkBlock(forumName) is FilterResult.Blocked

    fun Post.checkBlock(forumName: String? = null): FilterResult =
        BlockExtensions.checkBlockPost(this, forumName)

    fun Post.shouldBlock(forumName: String? = null): Boolean =
        checkBlock(forumName) is FilterResult.Blocked

    fun SubPostList.checkBlock(forumName: String? = null): FilterResult =
        BlockExtensions.checkBlockSubPost(this, forumName)

    fun SubPostList.shouldBlock(forumName: String? = null): Boolean =
        checkBlock(forumName) is FilterResult.Blocked

    fun MessageListBean.MessageInfoBean.shouldBlock(): Boolean =
        BlockExtensions.shouldBlockMessage(this)
}
