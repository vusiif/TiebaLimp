package com.huanchengfly.tieba.post.database

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.models.database.Draft
import com.huanchengfly.tieba.post.models.database.FloorBookmark
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.models.database.SearchHistory
import com.huanchengfly.tieba.post.models.database.SearchPostHistory
import com.huanchengfly.tieba.post.models.database.ThreadSnapshot
import com.huanchengfly.tieba.post.models.database.TopForum

@Database(
    entities = [
        Account::class,
        Block::class,
        Draft::class,
        FloorBookmark::class,
        History::class,
        SearchHistory::class,
        SearchPostHistory::class,
        ThreadSnapshot::class,
        TopForum::class,
    ],
    version = 42,
    exportSchema = true,
)
abstract class TiebaDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun blockDao(): BlockDao
    abstract fun draftDao(): DraftDao
    abstract fun floorBookmarkDao(): FloorBookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun searchPostHistoryDao(): SearchPostHistoryDao
    abstract fun threadSnapshotDao(): ThreadSnapshotDao
    abstract fun topForumDao(): TopForumDao

    companion object {
        const val DB_NAME = "tblite.db"

        @Volatile
        private var instance: TiebaDatabase? = null

        @Volatile
        private var appContext: Context? = null

        fun init(context: Context): TiebaDatabase {
            appContext = context.applicationContext ?: context
            return getInstance(context)
        }

        fun getInstance(context: Context): TiebaDatabase {
            val resolvedContext = context.applicationContext ?: context
            appContext = resolvedContext
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(resolvedContext).also { instance = it }
            }
        }

        fun getInstance(): TiebaDatabase {
            val existing = instance
            if (existing != null) return existing
            val ctx = appContext
                ?: throw IllegalStateException("TiebaDatabase.init(context) must be called before getInstance()")
            return getInstance(ctx)
        }

        fun getOrNull(): TiebaDatabase? {
            return instance ?: appContext?.let { ctx ->
                runCatching { getInstance(ctx) }.getOrNull()
            }
        }

        @VisibleForTesting
        fun setInstanceForTesting(db: TiebaDatabase?) {
            synchronized(this) {
                instance = db
                if (db == null) {
                    appContext = null
                }
            }
        }

        private fun buildDatabase(appContext: Context): TiebaDatabase {
            val isLowRam = runCatching {
                (appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice
            }.getOrNull() == true
            val mmapSize = if (isLowRam) 0L else 64L * 1024L * 1024L

            return Room.databaseBuilder(appContext, TiebaDatabase::class.java, DB_NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(*TiebaDatabaseMigrations.ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        runCatching {
                            db.execSQL("PRAGMA synchronous = NORMAL;")
                            db.execSQL("PRAGMA temp_store = MEMORY;")
                            db.execSQL("PRAGMA cache_size = -2000;")
                            db.execSQL("PRAGMA busy_timeout = 3000;")
                            db.execSQL("PRAGMA wal_autocheckpoint = 1000;")
                            db.execSQL("PRAGMA mmap_size = $mmapSize;")
                        }
                    }
                })
                .build()
        }
    }
}
