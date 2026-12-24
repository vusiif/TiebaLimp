package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.database.AccountDao
import com.huanchengfly.tieba.post.database.BlockDao
import com.huanchengfly.tieba.post.database.DraftDao
import com.huanchengfly.tieba.post.database.FloorBookmarkDao
import com.huanchengfly.tieba.post.database.HistoryDao
import com.huanchengfly.tieba.post.database.SearchHistoryDao
import com.huanchengfly.tieba.post.database.SearchPostHistoryDao
import com.huanchengfly.tieba.post.database.ThreadSnapshotDao
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.database.TopForumDao
import com.huanchengfly.tieba.post.models.database.Account
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomSchemaContractTest {
    @Test
    fun tiebaDatabaseGeneratesRoomImplAndDeclaresAllNineDaos() {
        assertEquals("tblite.db", TiebaDatabase.DB_NAME)

        val implClass = Class.forName("com.huanchengfly.tieba.post.database.TiebaDatabase_Impl")
        assertTrue(
            "Room KSP2 must generate TiebaDatabase_Impl extending TiebaDatabase",
            TiebaDatabase::class.java.isAssignableFrom(implClass)
        )

        val expectedDaos = mapOf(
            "accountDao" to AccountDao::class.java,
            "blockDao" to BlockDao::class.java,
            "draftDao" to DraftDao::class.java,
            "floorBookmarkDao" to FloorBookmarkDao::class.java,
            "historyDao" to HistoryDao::class.java,
            "searchHistoryDao" to SearchHistoryDao::class.java,
            "searchPostHistoryDao" to SearchPostHistoryDao::class.java,
            "threadSnapshotDao" to ThreadSnapshotDao::class.java,
            "topForumDao" to TopForumDao::class.java,
        )
        expectedDaos.forEach { (methodName, daoInterface) ->
            val method = TiebaDatabase::class.java.getMethod(methodName)
            assertEquals(daoInterface, method.returnType)
            val daoImpl = Class.forName("${daoInterface.name}_Impl")
            assertTrue(
                "${daoImpl.simpleName} must implement ${daoInterface.simpleName}",
                daoInterface.isAssignableFrom(daoImpl)
            )
        }
    }

    @Test
    fun accountToStringRedactsSensitiveCredentials() {
        val account = Account(
            uid = "1001",
            name = "tester",
            bduss = "SECRET_BDUSS",
            tbs = "SECRET_TBS",
            sToken = "SECRET_STOKEN",
            cookie = "SECRET_COOKIE",
            zid = "SECRET_ZID",
        )
        val repr = account.toString()
        assertFalse(repr.contains("SECRET_BDUSS"))
        assertFalse(repr.contains("SECRET_TBS"))
        assertFalse(repr.contains("SECRET_STOKEN"))
        assertFalse(repr.contains("SECRET_COOKIE"))
        assertFalse(repr.contains("SECRET_ZID"))
        assertTrue(repr.contains("uid=1001"))
    }
}
