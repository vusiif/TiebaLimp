package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.utils.AppDatabaseManager
import com.huanchengfly.tieba.post.utils.BlockFilterUtil
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.BlockRuleJsonHelper
import com.huanchengfly.tieba.post.utils.BlockRuleMatcher
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.FileUtil
import com.huanchengfly.tieba.post.utils.MD5Util
import com.huanchengfly.tieba.post.utils.SwrCacheManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Calendar

class StorageAndFilterFixesTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "storage_fixes_test_${System.nanoTime()}")
        tempDir.mkdirs()
        SwrCacheManager.setCustomBaseDirForTesting(tempDir)
        SwrCacheManager.clearAll()
        BlockRuleMatcher.clearCache()
    }

    @After
    fun tearDown() {
        SwrCacheManager.clearAll()
        SwrCacheManager.setCustomBaseDirForTesting(null)
        BlockRuleMatcher.clearCache()
        tempDir.deleteRecursively()
    }

    @Test
    fun parseRulesFromJson_rejectsBlankAndNullKeywords() {
        val json = """
            [
              {"category":10,"type":0,"keywords":[""]},
              {"category":10,"type":0,"keywords":["   "]},
              {"category":10,"type":0,"keywords":[null]},
              {"category":10,"type":0,"keywords":["  ", null, "广告"]}
            ]
        """.trimIndent()
        val parsed = BlockRuleJsonHelper.parseRulesFromJson(json, emptyList())
        assertEquals(1, parsed.size)
        assertEquals("[\"广告\"]", parsed.single().keywords)
    }

    @Test
    fun validateBlockRule_rejectsBlankAndNullKeywords() {
        val emptyElem = Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[\"\"]")
        val whitespaceElem = Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[\"   \"]")
        val nullElem = Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[null]")
        val validRule = Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[\"兼职\"]")

        assertTrue(BlockFilterUtil.validateBlockRule(emptyElem) is BlockFilterUtil.RuleValidationResult.Invalid)
        assertTrue(BlockFilterUtil.validateBlockRule(whitespaceElem) is BlockFilterUtil.RuleValidationResult.Invalid)
        assertTrue(BlockFilterUtil.validateBlockRule(nullElem) is BlockFilterUtil.RuleValidationResult.Invalid)
        assertTrue(BlockFilterUtil.validateBlockRule(validRule) is BlockFilterUtil.RuleValidationResult.Valid)
    }

    @Test
    fun blockRuleMatcher_ignoresCorruptOrBlankKeywordRule() {
        val badRule = Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[\"\", \"   \", null]")
        val res = BlockRuleMatcher.checkBlockContent(listOf(badRule), "正常帖子内容")
        assertTrue(res is BlockManager.FilterResult.Allowed)
    }

    @Test
    fun parseRulesFromJson_normalizesBeforeDedup() {
        val existing = Block(
            category = Block.CATEGORY_BLACK_LIST,
            type = Block.TYPE_USER,
            username = "spammer",
            uid = null,
            forum = null,
        )
        val json = """
            [
              {"category":10,"type":1,"username":" spammer ","uid":"","forum":"   "}
            ]
        """.trimIndent()
        val parsed = BlockRuleJsonHelper.parseRulesFromJson(json, listOf(existing))
        assertTrue(parsed.isEmpty())
    }

    @Test
    fun blockRuleMatcher_ipMatchIsUnidirectional() {
        val hkRule = Block(
            category = Block.CATEGORY_BLACK_LIST,
            type = Block.TYPE_IP_REGION,
            ipRegion = "中国香港",
        )
        assertTrue(BlockRuleMatcher.checkBlockIp(listOf(hkRule), "中国香港") is BlockManager.FilterResult.Blocked)
        assertTrue(BlockRuleMatcher.checkBlockIp(listOf(hkRule), "IP属地：中国香港") is BlockManager.FilterResult.Blocked)
        assertTrue(BlockRuleMatcher.checkBlockIp(listOf(hkRule), "中国") is BlockManager.FilterResult.Allowed)

        val wlRule = Block(
            category = Block.CATEGORY_WHITE_LIST,
            type = Block.TYPE_IP_REGION,
            ipRegion = "湖南",
        )
        val sim = BlockRuleMatcher.simulateCheck(
            blockList = listOf(wlRule),
            userIp = "湖",
        )
        assertFalse(sim.isWhitelisted)
    }

    @Test
    fun boundedCharSequence_subSequenceSharesStepBudget() {
        val seq = BlockFilterUtil.BoundedCharSequence(
            delegate = "abcdefghij",
            maxCharAccess = 5,
            deadlineNanos = System.nanoTime() + 5_000_000_000L,
        )
        assertEquals('a', seq[0])
        assertEquals('b', seq[1])
        assertEquals('c', seq[2])
        val child = seq.subSequence(0, 5)
        assertEquals('a', child[0])
        assertEquals('b', child[1])
        var threw = false
        try {
            child[2]
        } catch (_: RuntimeException) {
            threw = true
        }
        assertTrue("Child subSequence must share parent access counter and reject budget overflow", threw)
    }

    @Test
    fun swrCacheManager_deletesCorruptFilesOnBadMagicShortFileAndDeserializeFailure() {
        // 1. Short/invalid magic file
        val shortKey = "corrupt_short"
        val shortFile = File(tempDir, "${MD5Util.toMd5(shortKey)}.swr")
        shortFile.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(shortFile.exists())
        assertNull(SwrCacheManager.get(shortKey, { String(it) }))
        assertFalse("Short corrupt SWR file must be deleted", shortFile.exists())

        val badMagicKey = "corrupt_magic"
        val badMagicFile = File(tempDir, "${MD5Util.toMd5(badMagicKey)}.swr")
        badMagicFile.writeBytes(ByteArray(32) { 0x7F })
        assertTrue(badMagicFile.exists())
        assertNull(SwrCacheManager.get(badMagicKey, { String(it) }))
        assertFalse("Bad-magic SWR file must be deleted", badMagicFile.exists())

        // 2. Valid header but deserializer throws
        val deserKey = "corrupt_deser"
        SwrCacheManager.put(deserKey, "payload", { it.toByteArray(Charsets.UTF_8) })
        SwrCacheManager.clearMemoryCache()
        val deserFile = File(tempDir, "${MD5Util.toMd5(deserKey)}.swr")
        assertTrue(deserFile.exists())
        assertNull(SwrCacheManager.get<String>(deserKey, { throw IllegalStateException("corrupt proto") }))
        assertFalse("SWR file failing deserialization must be deleted", deserFile.exists())
    }

    @Test
    fun dateTimeUtils_relativeTimeCacheKeyDistinguishesDays() {
        val fixed = 1_700_000_000_000L
        val day1 = Calendar.getInstance().apply {
            set(2025, Calendar.DECEMBER, 31, 23, 30, 0)
        }
        val day2 = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 1, 0, 30, 0)
        }
        val key1 = DateTimeUtils.buildRelativeTimeCacheKey(fixed, day1)
        val key2 = DateTimeUtils.buildRelativeTimeCacheKey(fixed, day2)
        assertTrue(key1 != key2)
    }

    @Test
    fun fileUtil_writeFileRespectsAppendAndDeleteAllFilesHandlesRegularFiles() {
        val file = File(tempDir, "append_test.txt")
        assertTrue(file.createNewFile())
        assertTrue(FileUtil.writeFile(file, "hello", append = false))
        assertTrue(FileUtil.writeFile(file, " world", append = true))
        assertEquals("hello world", FileUtil.readFile(file))
        assertTrue(FileUtil.writeFile(file, "reset", append = false))
        assertEquals("reset", FileUtil.readFile(file))

        FileUtil.deleteAllFiles(tempDir)
        assertFalse(file.exists())
    }

    @Test
    fun appDatabaseManager_omitsNonUniqueFloorBookmarkThreadPostIndex() {
        assertFalse(
            AppDatabaseManager.indexStatements.any {
                it.contains("idx_floor_bookmark_thread_post ", ignoreCase = true)
            }
        )
    }
}
