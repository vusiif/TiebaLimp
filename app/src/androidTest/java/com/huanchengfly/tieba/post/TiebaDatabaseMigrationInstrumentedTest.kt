package com.huanchengfly.tieba.post

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.database.TiebaDatabaseMigrations
import com.huanchengfly.tieba.post.utils.AccountSecurityUtil
import com.huanchengfly.tieba.post.utils.toEncryptedCopy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.KeyGenerator

@RunWith(AndroidJUnit4::class)
class TiebaDatabaseMigrationInstrumentedTest {

    private companion object {
        const val TEST_DB_LITEPAL = "migration_litepal_v41_test.db"
        const val TEST_DB_DEV_V1 = "migration_dev_v1_test.db"
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TiebaDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(TEST_DB_LITEPAL)
        context.deleteDatabase(TEST_DB_DEV_V1)
    }

    @After
    fun tearDown() {
        AccountSecurityUtil.setTestSecretKeyForTesting(null)
        context.deleteDatabase(TEST_DB_LITEPAL)
        context.deleteDatabase(TEST_DB_DEV_V1)
    }

    @Test
    fun migrateLitePalV41ToRoomV42PreservesAndDeduplicatesAllTables() {
        val dbFile = context.getDatabasePath(TEST_DB_LITEPAL)
        dbFile.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { legacyDb ->
            legacyDb.version = 41
            legacyDb.execSQL("CREATE TABLE table_schema (id integer primary key autoincrement, name text, type integer)")
            legacyDb.execSQL(
                "CREATE TABLE account (id integer primary key autoincrement, uid text, name text, " +
                    "bduss text, tbs text, portrait text, stoken text, cookie text, nameshow text, " +
                    "intro text, sex text, fansnum text, postnum text, threadnum text, concernnum text, " +
                    "tbage text, age text, birthdayshowstatus text, birthdaytime text, constellation text, " +
                    "tiebauid text, loadsuccess integer, uuid text, zid text)"
            )
            legacyDb.execSQL(
                "CREATE TABLE block (id integer primary key autoincrement, category integer, type integer, " +
                    "keywords text, username text, uid text, pattern text, minlevel integer, ipregion text, forum text)"
            )
            legacyDb.execSQL("CREATE TABLE draft (id integer primary key autoincrement, hash text, content text)")
            legacyDb.execSQL(
                "CREATE TABLE floorbookmark (id integer primary key autoincrement, threadid integer, " +
                    "threadtitle text, postid text, floor integer, authorname text, contentsnippet text, " +
                    "note text, timestamp integer)"
            )
            legacyDb.execSQL(
                "CREATE TABLE history (id integer primary key autoincrement, title text, data text, " +
                    "type integer, timestamp integer, count integer, extras text, avatar text, username text)"
            )
            legacyDb.execSQL("CREATE TABLE searchhistory (id integer primary key autoincrement, content text, timestamp integer)")
            legacyDb.execSQL(
                "CREATE TABLE searchposthistory (id integer primary key autoincrement, content text, " +
                    "forumname text, timestamp integer)"
            )
            legacyDb.execSQL(
                "CREATE TABLE threadsnapshot (id integer primary key autoincrement, threadid text, " +
                    "title text, forumname text, authorname text, authoravatar text, floorcount integer, " +
                    "createtime integer, updatetime integer)"
            )
            legacyDb.execSQL("CREATE TABLE topforum (id integer primary key autoincrement, forumid text)")

            // Seed legacy rows including NULLs in NOT NULL columns and duplicates on unique keys.
            legacyDb.execSQL(
                "INSERT INTO account (id, uid, name, bduss, tbs, portrait, stoken, cookie, loadsuccess) " +
                    "VALUES (3, 'u100', 'old_name', 'b_old', NULL, NULL, 's_old', 'c_old', 0)"
            )
            legacyDb.execSQL(
                "INSERT INTO account (id, uid, name, bduss, tbs, portrait, stoken, cookie, loadsuccess, zid) " +
                    "VALUES (7, 'u100', 'latest_name', 'b_new', 'tbs_1', 'p_1', 's_new', 'c_new', 1, 'z_1')"
            )
            legacyDb.execSQL(
                "INSERT INTO block (id, category, type, keywords, minlevel) VALUES (1, 10, 0, '[\"spam\"]', NULL)"
            )
            legacyDb.execSQL("INSERT INTO draft (id, hash, content) VALUES (1, 'h1', 'v1')")
            legacyDb.execSQL("INSERT INTO draft (id, hash, content) VALUES (2, 'h1', 'v2')")
            legacyDb.execSQL(
                "INSERT INTO floorbookmark (id, threadid, threadtitle, postid, floor, authorname, contentsnippet, note, timestamp) " +
                    "VALUES (1, 12345, 'T', 'p1', 2, 'alice', NULL, 'old', 100)"
            )
            legacyDb.execSQL(
                "INSERT INTO floorbookmark (id, threadid, threadtitle, postid, floor, authorname, contentsnippet, note, timestamp) " +
                    "VALUES (2, 12345, 'T', 'p1', 2, 'alice', 'snip', 'new', 200)"
            )
            legacyDb.execSQL(
                "INSERT INTO history (id, title, data, type, timestamp, count) VALUES (1, 'old', '999', 2, 10, 1)"
            )
            legacyDb.execSQL(
                "INSERT INTO history (id, title, data, type, timestamp, count) VALUES (2, 'new', '999', 2, 20, 3)"
            )
            legacyDb.execSQL("INSERT INTO searchhistory (id, content, timestamp) VALUES (1, 'kotlin', 10)")
            legacyDb.execSQL("INSERT INTO searchhistory (id, content, timestamp) VALUES (2, 'kotlin', 50)")
            legacyDb.execSQL("INSERT INTO searchposthistory (id, content, forumname, timestamp) VALUES (1, 'room', NULL, 10)")
            legacyDb.execSQL("INSERT INTO searchposthistory (id, content, forumname, timestamp) VALUES (2, 'room', 'android', 60)")
            legacyDb.execSQL(
                "INSERT INTO threadsnapshot (id, threadid, title, forumname, authorname, authoravatar, floorcount, createtime, updatetime) " +
                    "VALUES (1, 't1', 'old', 'f1', NULL, NULL, 2, 10, 20)"
            )
            legacyDb.execSQL(
                "INSERT INTO threadsnapshot (id, threadid, title, forumname, authorname, authoravatar, floorcount, createtime, updatetime) " +
                    "VALUES (2, 't1', 'latest', 'f1', 'bob', 'ava', 5, 10, 40)"
            )
            legacyDb.execSQL("INSERT INTO topforum (id, forumid) VALUES (1, 'f42')")
            legacyDb.execSQL("INSERT INTO topforum (id, forumid) VALUES (2, 'f42')")
        }

        // Validate schema integrity via Room MigrationTestHelper.
        helper.runMigrationsAndValidate(
            TEST_DB_LITEPAL,
            42,
            true,
            TiebaDatabaseMigrations.MIGRATION_41_42,
        ).close()

        val roomDb = Room.databaseBuilder(context, TiebaDatabase::class.java, TEST_DB_LITEPAL)
            .allowMainThreadQueries()
            .addMigrations(*TiebaDatabaseMigrations.ALL_MIGRATIONS)
            .build()

        try {
            val migratedAccount = roomDb.accountDao().findByUid("u100")
            assertNotNull(migratedAccount)
            assertEquals(7, migratedAccount!!.id)
            assertEquals("latest_name", migratedAccount.name)
            assertEquals("s_new", migratedAccount.sToken)
            assertEquals(true, migratedAccount.loadSuccess)

            // Verify Critical-02: toEncryptedCopy() preserves id so Room @Update affects 1 row.
            val keyGenerator = KeyGenerator.getInstance("AES").apply { init(256) }
            AccountSecurityUtil.setTestSecretKeyForTesting(keyGenerator.generateKey())
            val updatedRows = roomDb.accountDao().update(migratedAccount.toEncryptedCopy())
            assertEquals(1, updatedRows)

            assertEquals(1, roomDb.blockDao().getAll().size)
            assertEquals("v2", roomDb.draftDao().findByHash("h1")?.content)
            val bookmark = roomDb.floorBookmarkDao().findByThreadAndPost("12345", "p1")
            assertEquals("new", bookmark?.note)
            assertEquals("new", roomDb.historyDao().findByDataAndType("999", 2)?.title)
            assertEquals(50L, roomDb.searchHistoryDao().findByContent("kotlin")?.timestamp)
            assertEquals("android", roomDb.searchPostHistoryDao().findByContent("room")?.forumName)
            assertEquals("latest", roomDb.threadSnapshotDao().findByThreadId("t1")?.title)
            assertEquals(1, roomDb.topForumDao().getAll().size)
        } finally {
            roomDb.close()
        }
    }
}
