package com.huanchengfly.tieba.post.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.huanchengfly.tieba.post.api.models.MessageListBean
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.models.database.Block
import kotlinx.coroutines.launch
import org.litepal.LitePal
import org.litepal.extension.delete
import org.litepal.extension.findAllAsync
import java.util.concurrent.CopyOnWriteArrayList

object BlockManager {
    data class BlockRuleDto(
        val category: Int,
        val type: Int,
        val keywords: List<String>? = null,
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
    private var localMutationGeneration: Long = 0L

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
        val saved = runCatching { normalized.save() }.getOrDefault(false)
        if (!saved) {
            return@synchronized Result.failure(IllegalStateException("保存屏蔽规则失败"))
        }
        blockList.add(normalized)
        if (normalized.type == Block.TYPE_REGEX && !normalized.pattern.isNullOrBlank()) {
            BlockRuleMatcher.evictPattern(normalized.pattern)
        }
        localMutationGeneration++
        rulesVersion++
        Result.success(normalized)
    }

    fun addBlock(block: Block) {
        addBlockValidated(block).getOrThrow()
    }

    fun addBlockAsync(
        block: Block,
        callback: ((Boolean) -> Unit)? = null,
    ) {
        AppCoroutines.ioScope.launch {
            val result = addBlockValidated(block)
            callback?.invoke(result.isSuccess)
        }
    }

    fun removeBlock(id: Long) = synchronized(lock) {
        LitePal.delete<Block>(id)
        val removed = blockList.firstOrNull { it.id == id }
        blockList.removeAll { it.id == id }
        if (removed?.type == Block.TYPE_REGEX && !removed.pattern.isNullOrBlank()) {
            BlockRuleMatcher.evictPattern(removed.pattern)
        }
        localMutationGeneration++
        rulesVersion++
    }

    fun clearAll(category: Int? = null) = synchronized(lock) {
        if (category == null) {
            LitePal.deleteAll(Block::class.java)
            blockList.clear()
        } else {
            LitePal.deleteAll(Block::class.java, "category = ?", category.toString())
            blockList.removeAll { it.category == category }
        }
        BlockRuleMatcher.clearCache()
        localMutationGeneration++
        rulesVersion++
    }

    fun init() {
        AppCoroutines.ioScope.launch {
            synchronized(lock) {
                val blocks = runCatching { LitePal.findAll(Block::class.java) }.getOrNull()
                    ?: return@synchronized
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

    fun importRulesFromJson(json: String): Int = synchronized(lock) {
        val blocksToSave = BlockRuleJsonHelper.parseRulesFromJson(json, blockList)
            .map { BlockFilterUtil.normalizeBlock(it) }
            .filter { BlockFilterUtil.validateBlockRule(it) is BlockFilterUtil.RuleValidationResult.Valid }
        if (blocksToSave.isEmpty()) return@synchronized 0

        if (!persistBlocksTransactionally(blocksToSave)) {
            return@synchronized 0
        }

        blockList.addAll(blocksToSave)
        BlockRuleMatcher.clearCache()
        localMutationGeneration++
        rulesVersion++
        blocksToSave.size
    }

    private fun persistBlocksTransactionally(blocksToSave: List<Block>): Boolean {
        val db = runCatching { LitePal.getDatabase() }.getOrNull()
        return if (db != null) {
            db.beginTransaction()
            try {
                val saved = blocksToSave.all { it.save() }
                if (saved) {
                    db.setTransactionSuccessful()
                }
                saved
            } catch (_: Throwable) {
                false
            } finally {
                runCatching { db.endTransaction() }
            }
        } else {
            runCatching { blocksToSave.all { it.save() } }.getOrDefault(false)
        }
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
