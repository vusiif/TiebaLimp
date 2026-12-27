package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.components.ClipBoardLinkDetector
import com.huanchengfly.tieba.post.database.TiebaDatabaseMigrations
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.utils.AccountSecurityUtil
import com.huanchengfly.tieba.post.utils.toEncryptedCopy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import javax.crypto.KeyGenerator

class P0FixesRegressionTest {

    @Before
    fun setUp() {
        val keyGenerator = KeyGenerator.getInstance("AES").apply { init(256) }
        AccountSecurityUtil.setTestSecretKeyForTesting(keyGenerator.generateKey())
    }

    @After
    fun tearDown() {
        AccountSecurityUtil.setTestSecretKeyForTesting(null)
    }

    private fun findExportedV42SchemaFile(): File {
        val candidates = listOf(
            File("../core/database/schemas/com.huanchengfly.tieba.post.database.TiebaDatabase/42.json"),
            File("core/database/schemas/com.huanchengfly.tieba.post.database.TiebaDatabase/42.json"),
            File("schemas/com.huanchengfly.tieba.post.database.TiebaDatabase/42.json"),
            File("app/schemas/com.huanchengfly.tieba.post.database.TiebaDatabase/42.json"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Exported Room schema 42.json must exist under core/database/schemas")
    }

    @Test
    fun tiebaDatabaseUsesVersion42WithExportedSchemaAndExplicitMigrations() {
        val schemaFile = findExportedV42SchemaFile()
        val root = Json.parseToJsonElement(schemaFile.readText()).jsonObject
        val schemaVersion = root["database"]!!.jsonObject["version"]!!.jsonPrimitive.int
        assertEquals(42, schemaVersion)

        val pairs = TiebaDatabaseMigrations.ALL_MIGRATIONS.map { it.startVersion to it.endVersion }.toSet()
        assertTrue("Must support LitePal v41 -> Room v42", (41 to 42) in pairs)
        assertTrue("Must support dev Room v1 -> Room v42", (1 to 42) in pairs)
    }

    @Test
    fun migrationTableAndIndexDdlMatchesExportedRoomV42Schema() {
        val schemaFile = findExportedV42SchemaFile()
        val root = Json.parseToJsonElement(schemaFile.readText()).jsonObject
        val entities = root["database"]!!.jsonObject["entities"]!!.jsonArray
        val specByTable = TiebaDatabaseMigrations.tableSpecs.associateBy { it.tableName }

        assertEquals(
            "Migration must cover every Room entity table",
            entities.size,
            specByTable.size,
        )

        for (entityEl in entities) {
            val entityObj = entityEl.jsonObject
            val tableName = entityObj["tableName"]!!.jsonPrimitive.content
            val expectedCreateTable = entityObj["createSql"]!!.jsonPrimitive.content
                .replace("\${TABLE_NAME}", "${tableName}_new")
            val expectedIndices = entityObj["indices"]!!.jsonArray.map { idxEl ->
                idxEl.jsonObject["createSql"]!!.jsonPrimitive.content
                    .replace("\${TABLE_NAME}", tableName)
            }.toSet()

            val spec = specByTable[tableName]
            assertNotNull("Missing migration spec for table $tableName", spec)
            assertEquals(
                "Migration CREATE TABLE DDL must match Room's exported schema for $tableName",
                expectedCreateTable,
                spec!!.createNewTableSql,
            )
            assertEquals(
                "Migration indices must match Room's exported schema for $tableName",
                expectedIndices,
                spec.finalIndexSqls.toSet(),
            )
        }
    }

    @Test
    fun accountToEncryptedCopyPreservesPrimaryKeyIdAndAllMetadata() {
        val original = Account(
            uid = "998877",
            name = "alice",
            bduss = "plain_bduss",
            tbs = "plain_tbs",
            portrait = "tb.1.portrait",
            sToken = "plain_stoken",
            cookie = "BDUSS=plain_bduss; STOKEN=plain_stoken",
            nameShow = "Alice Display",
            intro = "hello",
            sex = "2",
            fansNum = "10",
            postNum = "20",
            threadNum = "3",
            concernNum = "5",
            tbAge = "4.5",
            age = "22",
            birthdayShowStatus = "1",
            birthdayTime = "1000",
            constellation = "Leo",
            tiebaUid = "tb_998877",
            loadSuccess = true,
            uuid = "uuid-123",
            zid = "plain_zid",
            id = 7,
        )

        val encrypted = original.toEncryptedCopy()
        assertEquals(7, encrypted.id)
        assertEquals(original.uid, encrypted.uid)
        assertEquals(original.name, encrypted.name)
        assertEquals(original.portrait, encrypted.portrait)
        assertEquals(original.nameShow, encrypted.nameShow)
        assertEquals(original.intro, encrypted.intro)
        assertEquals(original.sex, encrypted.sex)
        assertEquals(original.fansNum, encrypted.fansNum)
        assertEquals(original.postNum, encrypted.postNum)
        assertEquals(original.threadNum, encrypted.threadNum)
        assertEquals(original.concernNum, encrypted.concernNum)
        assertEquals(original.tbAge, encrypted.tbAge)
        assertEquals(original.age, encrypted.age)
        assertEquals(original.birthdayShowStatus, encrypted.birthdayShowStatus)
        assertEquals(original.birthdayTime, encrypted.birthdayTime)
        assertEquals(original.constellation, encrypted.constellation)
        assertEquals(original.tiebaUid, encrypted.tiebaUid)
        assertEquals(original.loadSuccess, encrypted.loadSuccess)
        assertEquals(original.uuid, encrypted.uuid)
        assertTrue(encrypted.bduss.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.tbs.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.sToken.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.cookie.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.zid.orEmpty().startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
    }

    @Test
    fun clipBoardLinkDetectorExtractsOnlyValidNumericThreadIds() {
        assertEquals("123456", ClipBoardLinkDetector.extractThreadIdFromPath("/p/123456"))
        assertEquals("123456", ClipBoardLinkDetector.extractThreadIdFromPath("/p/123456/"))
        assertEquals("123456", ClipBoardLinkDetector.extractThreadIdFromPath("/p/123456/index"))
        assertEquals("123456", ClipBoardLinkDetector.extractThreadIdFromPath("/p/123456/extra/seg"))

        assertNull(ClipBoardLinkDetector.extractThreadIdFromPath(null))
        assertNull(ClipBoardLinkDetector.extractThreadIdFromPath(""))
        assertNull(ClipBoardLinkDetector.extractThreadIdFromPath("/f"))
        assertNull(ClipBoardLinkDetector.extractThreadIdFromPath("/p/"))
        assertNull(ClipBoardLinkDetector.extractThreadIdFromPath("/p/abc"))
        assertNull(ClipBoardLinkDetector.extractThreadIdFromPath("/p/123abc"))
        assertNull(ClipBoardLinkDetector.extractThreadIdFromPath("/p/99999999999999999999999999999"))
    }
}
