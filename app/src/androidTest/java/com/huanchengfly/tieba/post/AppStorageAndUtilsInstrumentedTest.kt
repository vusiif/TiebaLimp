package com.huanchengfly.tieba.post

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.huanchengfly.tieba.post.utils.AppDatabaseManager
import com.huanchengfly.tieba.post.utils.PreferenceSnapshotCoordinator
import com.huanchengfly.tieba.post.utils.SwrCacheManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AppStorageAndUtilsInstrumentedTest {

    private lateinit var context: Context
    private lateinit var testDir: File

    private class InMemoryDataStore(
        initial: Preferences = mutablePreferencesOf()
    ) : DataStore<Preferences> {
        private val flow = MutableStateFlow(initial)
        override val data: Flow<Preferences> = flow
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(flow.value)
            flow.value = updated
            return updated
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testDir = File(context.cacheDir, "instrumented_storage_test_${System.nanoTime()}")
        testDir.mkdirs()
    }

    @After
    fun tearDown() {
        SwrCacheManager.clearAll()
        SwrCacheManager.setCustomBaseDirForTesting(null)
        PreferenceSnapshotCoordinator.clear()
        testDir.deleteRecursively()
    }

    @Test
    fun testDatabaseWalAndIndexVerificationOnRealSqlite() {
        val dbFile = File(testDir, "test_litepal_schema.db")
        val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            // Create all tables referenced by AppDatabaseManager.indexStatements
            db.execSQL("CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, data TEXT, type INTEGER, timestamp INTEGER, count INTEGER);")
            db.execSQL("CREATE TABLE draft (id INTEGER PRIMARY KEY AUTOINCREMENT, hash TEXT, content TEXT);")
            db.execSQL("CREATE TABLE floorbookmark (id INTEGER PRIMARY KEY AUTOINCREMENT, threadId INTEGER, floor INTEGER, postId INTEGER);")
            db.execSQL("CREATE TABLE threadsnapshot (id INTEGER PRIMARY KEY AUTOINCREMENT, threadId TEXT, updateTime INTEGER);")
            db.execSQL("CREATE TABLE searchhistory (id INTEGER PRIMARY KEY AUTOINCREMENT, timestamp INTEGER);")
            db.execSQL("CREATE TABLE searchposthistory (id INTEGER PRIMARY KEY AUTOINCREMENT, content TEXT, timestamp INTEGER);")
            db.execSQL("CREATE TABLE block (id INTEGER PRIMARY KEY AUTOINCREMENT, category INTEGER);")
            db.execSQL("CREATE TABLE account (id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT, name TEXT);")
            db.execSQL("CREATE TABLE topforum (id INTEGER PRIMARY KEY AUTOINCREMENT, forumId TEXT);")

            // Seed duplicate history rows and a legacy duplicate non-unique index
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_data_type ON history(data, type);")
            db.execSQL("INSERT INTO history(id, data, type, timestamp, count) VALUES (1, '12345', 1, 100, 1);")
            db.execSQL("INSERT INTO history(id, data, type, timestamp, count) VALUES (2, '12345', 1, 200, 2);")

            assertTrue(AppDatabaseManager.configurePragmas(db, context))
            assertTrue("WAL mode should be active", AppDatabaseManager.isWalEnabled(db))

            val sp = context.getSharedPreferences(AppDatabaseManager.SP_NAME, Context.MODE_PRIVATE)
            sp.edit().remove(AppDatabaseManager.KEY_LAST_OPTIMIZED_VERSION).commit()

            assertTrue(AppDatabaseManager.ensureIndexes(context, db, force = true))
            assertEquals(
                AppDatabaseManager.CURRENT_DB_VERSION,
                sp.getInt(AppDatabaseManager.KEY_LAST_OPTIMIZED_VERSION, -1)
            )

            // Verify duplicate row was deduplicated retaining id = 2
            db.rawQuery("SELECT id FROM history WHERE data = '12345' AND type = 1", null).use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
            }

            // Verify unique index exists and legacy duplicate non-unique index was dropped
            val historyIndexes = mutableSetOf<String>()
            db.rawQuery("PRAGMA index_list(history);", null).use { cursor ->
                val nameCol = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameCol >= 0) {
                        historyIndexes.add(cursor.getString(nameCol))
                    }
                }
            }
            assertTrue(historyIndexes.contains("idx_history_data_type_unique"))
            assertFalse(historyIndexes.contains("idx_history_data_type"))
        } finally {
            db.close()
        }
    }

    @Test
    fun testEnsureIndexesDoesNotPersistVersionWhenAnyStatementFails() {
        val dbFile = File(testDir, "test_partial_schema.db")
        val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            // Only create one table so remaining index statements fail
            db.execSQL("CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, data TEXT, type INTEGER, timestamp INTEGER, count INTEGER);")

            val sp = context.getSharedPreferences(AppDatabaseManager.SP_NAME, Context.MODE_PRIVATE)
            sp.edit().remove(AppDatabaseManager.KEY_LAST_OPTIMIZED_VERSION).commit()

            assertFalse(AppDatabaseManager.ensureIndexes(context, db, force = true))
            assertEquals(
                -1,
                sp.getInt(AppDatabaseManager.KEY_LAST_OPTIMIZED_VERSION, -1)
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun testSwrCacheDiskRoundTripLeavesNoTempFiles() {
        val swrDir = File(testDir, "swr")
        swrDir.mkdirs()
        SwrCacheManager.setCustomBaseDirForTesting(swrDir)

        val key = "instrumented_swr_key"
        SwrCacheManager.put(
            key = key,
            data = "on_device_payload",
            serializer = { it.toByteArray(Charsets.UTF_8) },
            ttlMillis = 60_000L
        )
        SwrCacheManager.clearMemoryCache()

        val entry = SwrCacheManager.get(
            key = key,
            deserializer = { String(it, Charsets.UTF_8) }
        )
        assertNotNull(entry)
        assertEquals("on_device_payload", entry!!.data)

        val tmpFiles = swrDir.listFiles { file -> file.name.endsWith(".tmp") } ?: emptyArray()
        assertEquals(0, tmpFiles.size)
    }

    @Test
    fun testPreferenceSnapshotAtomicUpdateOnAndroid() {
        val dataStore = InMemoryDataStore()
        PreferenceSnapshotCoordinator.setSnapshotForTesting(dataStore, mutablePreferencesOf())

        val keyA = intPreferencesKey("android_a")
        val keyB = intPreferencesKey("android_b")
        PreferenceSnapshotCoordinator.updateSnapshot(dataStore) { it[keyA] = 10 }
        PreferenceSnapshotCoordinator.updateSnapshot(dataStore) { it[keyB] = 20 }

        val snapshot = PreferenceSnapshotCoordinator.getSnapshot(dataStore)
        assertNotNull(snapshot)
        assertEquals(10, snapshot!![keyA])
        assertEquals(20, snapshot[keyB])
    }
}
