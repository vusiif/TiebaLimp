package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.utils.AccountSecurityUtil
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.HistoryUtil
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import javax.crypto.KeyGenerator

class DbAsyncMigrationTest {
    private lateinit var originalBlockMainThreadChecker: () -> Boolean
    private lateinit var originalHistoryMainThreadChecker: () -> Boolean

    @Before
    fun setUp() {
        val keyGenerator = KeyGenerator.getInstance("AES").apply { init(256) }
        AccountSecurityUtil.setTestSecretKeyForTesting(keyGenerator.generateKey())
        originalBlockMainThreadChecker = BlockManager.mainThreadChecker
        originalHistoryMainThreadChecker = HistoryUtil.mainThreadChecker
        AccountUtil.updateCurrentAccount(null)
        AccountUtil.updateAllAccounts(emptyList())
    }

    @After
    fun tearDown() {
        BlockManager.mainThreadChecker = originalBlockMainThreadChecker
        HistoryUtil.mainThreadChecker = originalHistoryMainThreadChecker
        BlockManager.clearAll()
        AccountUtil.updateCurrentAccount(null)
        AccountUtil.updateAllAccounts(emptyList())
        AccountSecurityUtil.setTestSecretKeyForTesting(null)
    }

    private fun resolveSourceFile(relativePathFromApp: String): File {
        val candidates = listOf(
            File(relativePathFromApp),
            File("app/$relativePathFromApp"),
            File("../core/database/$relativePathFromApp"),
            File("core/database/$relativePathFromApp"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate source file: $relativePathFromApp")
    }

    @Test
    fun accountUtil_inMemoryLookupsWorkWithoutDatabaseInstance() {
        assertNull("Unit tests must not initialize a real Room database", TiebaDatabase.getOrNull())

        val acc1 = Account(id = 1, uid = "1001", name = "Alice", bduss = "bduss_1", sToken = "stoken_1")
        val acc2 = Account(id = 2, uid = "1002", name = "Bob", bduss = "bduss_2", sToken = "stoken_2")
        AccountUtil.updateAllAccounts(listOf(acc1, acc2))
        AccountUtil.updateCurrentAccount(acc1)

        assertEquals("1001", AccountUtil.getLoginInfo()?.uid)
        assertEquals("Alice", AccountUtil.getAccountInfo { name })
        assertEquals(acc1, AccountUtil.getAccountInfoByUid("1001"))
        assertEquals(acc2, AccountUtil.getAccountInfoByUid("1002"))
        assertNull(AccountUtil.getAccountInfoByUid("9999"))
        assertEquals("1002", AccountUtil.getAccountInfoByBduss("bduss_2").uid)
        assertEquals("", AccountUtil.getAccountInfoByBduss("missing_bduss").uid)
    }

    @Test
    fun accountUtil_updateLoginInfoUpdatesInMemoryStateImmediatelyAndRejectsInvalidCookies() {
        val acc1 = Account(
            id = 10,
            uid = "2001",
            name = "Carol",
            bduss = "bduss_carol",
            sToken = "old_stoken",
            cookie = "BDUSS=bduss_carol; STOKEN=old_stoken",
        )
        AccountUtil.updateAllAccounts(listOf(acc1))
        AccountUtil.updateCurrentAccount(acc1)

        assertFalse(AccountUtil.updateLoginInfo("BDUSS=bduss_carol"))
        assertFalse(AccountUtil.updateLoginInfo("BDUSS=unknown; STOKEN=new_stoken"))
        assertEquals("old_stoken", AccountUtil.currentAccount?.sToken)

        val freshCookie = "BDUSS=bduss_carol; STOKEN=new_stoken_xyz"
        assertTrue(AccountUtil.updateLoginInfo(freshCookie))
        // In-memory state must reflect the updated token synchronously before background DB persistence runs.
        assertEquals("new_stoken_xyz", AccountUtil.currentAccount?.sToken)
        assertEquals(freshCookie, AccountUtil.currentAccount?.cookie)
        assertEquals("new_stoken_xyz", AccountUtil.getAccountInfoByBduss("bduss_carol").sToken)
    }

    @Test
    fun accountUtil_updateLoginInfoUpdatesInactiveAccountWithoutChangingCurrentAccount() {
        val active = Account(id = 1, uid = "3001", name = "Active", bduss = "bduss_active", sToken = "st_a")
        val secondary = Account(id = 2, uid = "3002", name = "Secondary", bduss = "bduss_secondary", sToken = "st_b")
        AccountUtil.updateAllAccounts(listOf(active, secondary))
        AccountUtil.updateCurrentAccount(active)

        assertTrue(AccountUtil.updateLoginInfo("BDUSS=bduss_secondary; STOKEN=st_b_refreshed"))
        assertEquals("3001", AccountUtil.currentAccount?.uid)
        assertEquals("st_a", AccountUtil.currentAccount?.sToken)
        assertEquals("st_b_refreshed", AccountUtil.getAccountInfoByBduss("bduss_secondary").sToken)
    }

    @Test
    fun accountUtil_awaitInitReturnsImmediatelyWhenIdle() = runTest {
        AccountUtil.awaitInit()
    }

    @Test
    fun blockManager_mainThreadGuardPreventsSynchronousDatabaseCalls() {
        BlockManager.mainThreadChecker = { true }

        val validBlock = Block(
            category = Block.CATEGORY_BLACK_LIST,
            type = Block.TYPE_KEYWORD,
            keywords = """["spam"]""",
        )
        val result = BlockManager.addBlockValidated(validBlock)
        assertTrue(result.isFailure)
        assertNotNull(result.exceptionOrNull()?.message)
        assertTrue(
            result.exceptionOrNull()?.message.orEmpty().contains("main thread", ignoreCase = true)
        )

        // Fire-and-forget entry points must stay crash-free when invoked on Main.
        BlockManager.addBlock(validBlock)
        BlockManager.removeBlock(42L)
        BlockManager.clearAll(Block.CATEGORY_BLACK_LIST)
        val queuedCount = BlockManager.importRulesFromJson(
            """[{"category":${Block.CATEGORY_BLACK_LIST},"type":${Block.TYPE_KEYWORD},"keywords":["promo"]}]"""
        )
        assertEquals(1, queuedCount)
    }

    @Test
    fun historyUtil_mainThreadGuardReturnsEmptyAndDefersWrites() {
        HistoryUtil.mainThreadChecker = { true }

        assertTrue(HistoryUtil.all.isEmpty())
        assertTrue(HistoryUtil.getAll(HistoryUtil.TYPE_THREAD).isEmpty())
        assertNull(HistoryUtil.getHistory("12345", HistoryUtil.TYPE_THREAD))
        assertNull(HistoryUtil.getThreadProgress(12345L))

        val sample = History(
            title = "Sample Thread",
            data = "12345",
            type = HistoryUtil.TYPE_THREAD,
        )
        HistoryUtil.saveHistory(sample, async = false)
        HistoryUtil.deleteAll()
        assertTrue(HistoryUtil.updateThreadProgress(12345L, "{}"))
    }

    @Test
    fun historyUtil_getFlowCompletesOffMainWithoutDatabase() = runTest {
        val result = HistoryUtil.getFlow(HistoryUtil.TYPE_THREAD, 0).first()
        assertTrue(result.isEmpty())
    }

    @Test
    fun tiebaDatabaseAndAppStartupDoNotEnableMainThreadQueries() {
        val tiebaDbSource = resolveSourceFile("src/main/java/com/huanchengfly/tieba/post/database/TiebaDatabase.kt")
            .readText()
        assertFalse(
            "Production TiebaDatabase must not call allowMainThreadQueries()",
            tiebaDbSource.contains("allowMainThreadQueries(")
        )

        val appSource = resolveSourceFile("src/main/java/com/huanchengfly/tieba/post/App.kt")
            .readText()
        assertFalse(
            "App.onCreate() must not call AppDatabaseManager.prepareWal() synchronously on Main",
            appSource.contains("AppDatabaseManager.prepareWal(")
        )

        val accountUtilSource = resolveSourceFile("src/main/java/com/huanchengfly/tieba/post/utils/AccountUtil.kt")
            .readText()
            .replace("\r\n", "\n")
        val lookupBody = accountUtilSource.substringAfter("private fun getAccountInfo(accountId: Int)")
            .substringBefore("fun isLoggedIn()")
        assertTrue(
            "Expected to extract AccountUtil lookup section",
            lookupBody.contains("getAccountInfoByUid") && lookupBody.contains("getAccountInfoByBduss")
        )
        assertFalse(
            "AccountUtil synchronous lookup helpers must read from memory cache, not accountDao()",
            lookupBody.contains("accountDao()")
        )

        val viewModels = listOf(
            "src/main/java/com/huanchengfly/tieba/post/ui/page/main/home/HomeViewModel.kt",
            "src/main/java/com/huanchengfly/tieba/post/ui/page/search/SearchViewModel.kt",
            "src/main/java/com/huanchengfly/tieba/post/ui/page/history/list/HistoryListViewModel.kt",
            "src/main/java/com/huanchengfly/tieba/post/ui/page/forum/searchpost/ForumSearchPostViewModel.kt",
        )
        viewModels.forEach { vmPath ->
            val vmSource = resolveSourceFile(vmPath).readText()
            assertTrue(
                "$vmPath must route Room queries onto Dispatchers.IO",
                vmSource.contains("Dispatchers.IO")
            )
        }
    }
}
