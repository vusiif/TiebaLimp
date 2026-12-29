package com.huanchengfly.tieba.post.utils

import androidx.core.content.edit

import android.app.ActivityManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.annotation.WorkerThread
import androidx.sqlite.db.SupportSQLiteDatabase
import com.huanchengfly.tieba.post.database.TiebaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class DatabaseStats(
    val historyCount: Int = 0,
    val draftCount: Int = 0,
    val searchCount: Int = 0,
    val dbFileSizeBytes: Long = 0L,
    val walEnabled: Boolean = false,
)

object AppDatabaseManager {
    private const val TAG = "AppDatabaseManager"
    const val SP_NAME = "database_optimizer"
    const val KEY_LAST_OPTIMIZED_VERSION = "last_optimized_db_version"
    const val CURRENT_DB_VERSION = 41 // Matches litepal.xml version 41

    enum class CheckpointMode {
        PASSIVE,
        FULL,
        RESTART,
        TRUNCATE
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var isInitialized = false

    @Volatile
    private var isWalPrepared = false

    private val pragmaLock = Any()

    @Volatile
    private var pendingCheckpointJob: Job? = null

    private inline fun logDebug(message: () -> String) {
        runCatching { Log.d(TAG, message()) }
    }

    private inline fun logWarn(throwable: Throwable? = null, message: () -> String) {
        runCatching {
            if (throwable != null) Log.w(TAG, message(), throwable)
            else Log.w(TAG, message())
        }
    }

    private inline fun logError(throwable: Throwable? = null, message: () -> String) {
        runCatching {
            if (throwable != null) Log.e(TAG, message(), throwable)
            else Log.e(TAG, message())
        }
    }

    /**
     * All index statements required to optimize SQLite queries across LitePal models.
     */
    val indexStatements: List<String> = listOf(
        // History: order by timestamp desc, count desc / where type = ?
        // Note: history(data, type) is covered by the unique index idx_history_data_type_unique in ensureUniqueHistoryIndex.
        "CREATE INDEX IF NOT EXISTS idx_history_type_time ON history(type, timestamp DESC, count DESC);",

        // Draft: where hash = ?
        "CREATE INDEX IF NOT EXISTS idx_draft_hash ON draft(hash);",

        // FloorBookmark: where threadId = ? order by floor asc
        // Note: floorbookmark(threadId, postId) is covered by idx_floor_bookmark_thread_post_unique.
        "CREATE INDEX IF NOT EXISTS idx_floor_bookmark_thread ON floorbookmark(threadId, floor ASC);",

        // ThreadSnapshot: where threadId = ? / order by updateTime desc
        "CREATE INDEX IF NOT EXISTS idx_thread_snapshot_thread ON threadsnapshot(threadId);",
        "CREATE INDEX IF NOT EXISTS idx_thread_snapshot_time ON threadsnapshot(updateTime DESC);",

        // SearchHistory & SearchPostHistory
        "CREATE INDEX IF NOT EXISTS idx_search_history_time ON searchhistory(timestamp DESC);",
        "CREATE INDEX IF NOT EXISTS idx_search_post_history_content ON searchposthistory(content);",
        "CREATE INDEX IF NOT EXISTS idx_search_post_history_time ON searchposthistory(timestamp DESC);",

        // Block: where category = ?
        "CREATE INDEX IF NOT EXISTS idx_block_category ON block(category);",

        // Account: where uid = ? / where name = ?
        "CREATE INDEX IF NOT EXISTS idx_account_uid ON account(uid);",
        "CREATE INDEX IF NOT EXISTS idx_account_name ON account(name);",

        // TopForum: where forumId = ?
        "CREATE INDEX IF NOT EXISTS idx_top_forum_forumId ON topforum(forumId);"
    )

    /**
     * Synchronously enables WAL mode and connection pragmas before early queries run.
     * Calling this before [AccountUtil.init] prevents [SQLiteDatabase.enableWriteAheadLogging]
     * from racing with main-thread queries on cold start.
     */
    @JvmStatic
    fun prepareWal(context: Context) {
        if (isWalPrepared) return
        synchronized(pragmaLock) {
            if (isWalPrepared) return
            runCatching {
                val roomDb = TiebaDatabase.getInstance(context)
                // Open writable database so Room's WAL mode and onOpen pragmas apply eagerly
                roomDb.openHelper.writableDatabase
                isWalPrepared = true
            }.onFailure { e ->
                logError(e) { "Failed to prepare WAL mode" }
            }
        }
    }

    /**
     * Asynchronously warm up database, enable WAL (if not already prepared), and run periodic maintenance.
     */
    @JvmStatic
    fun initAsync(context: Context) {
        scope.launch {
            init(context)
        }
        DatabaseMaintenanceCoordinator.runMaintenanceIfDueAsync(context)
    }

    /**
     * Synchronously optimize SQLite database configuration on worker thread.
     */
    @WorkerThread
    @JvmStatic
    fun init(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            runCatching {
                val roomDb = TiebaDatabase.getInstance(context)
                val supportDb = roomDb.openHelper.writableDatabase
                isWalPrepared = true
                optimize(supportDb)
                isInitialized = true
                logDebug { "Room database initialization and PRAGMA optimize completed." }
            }.onFailure { e ->
                logError(e) { "Failed to optimize database" }
            }
        }
    }

    /**
     * Enable WAL (Write-Ahead Logging), high-performance in-memory temp store,
     * busy timeout, and memory-mapped I/O.
     */
    @JvmStatic
    @JvmOverloads
    fun configurePragmas(db: SQLiteDatabase, context: Context? = null): Boolean {
        return synchronized(pragmaLock) {
            runCatching {
                // Enable WAL mode: readers never block writers, writers never block readers
                if (!db.isWriteAheadLoggingEnabled && !db.inTransaction()) {
                    val walEnabled = db.enableWriteAheadLogging()
                    logDebug { "enableWriteAheadLogging result: $walEnabled" }
                }

                // In WAL mode, synchronous = NORMAL is crash-safe and avoids flushing to disk on every single transaction
                db.execSQL("PRAGMA synchronous = NORMAL;")

                // Store temporary tables and sorting B-trees in memory instead of disk
                db.execSQL("PRAGMA temp_store = MEMORY;")

                // 2MB page cache (negative number means KiB in SQLite)
                db.execSQL("PRAGMA cache_size = -2000;")

                // Avoid transient SQLiteDatabaseLockedException on concurrent background writes
                db.execSQL("PRAGMA busy_timeout = 3000;")

                // Standardize auto-checkpoint page count
                db.execSQL("PRAGMA wal_autocheckpoint = 1000;")

                // Memory-mapped I/O (up to 64MB on normal devices; disabled on low-RAM devices)
                val isLowRam = context?.let { ctx ->
                    runCatching {
                        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice
                    }.getOrNull()
                } == true
                val mmapSize = if (isLowRam) 0L else 64L * 1024L * 1024L
                db.execSQL("PRAGMA mmap_size = $mmapSize;")
                true
            }.onFailure { e ->
                logError(e) { "Failed to configure database pragmas" }
            }.getOrDefault(false)
        }
    }

    /**
     * Ensure composite and secondary indexes exist for frequent query patterns.
     * Persists [KEY_LAST_OPTIMIZED_VERSION] only if every index statement succeeds.
     */
    @JvmStatic
    fun ensureIndexes(context: Context, db: SQLiteDatabase, force: Boolean = false): Boolean {
        return runCatching {
            val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
            val lastVersion = sp.getInt(KEY_LAST_OPTIMIZED_VERSION, -1)
            if (!force && lastVersion == CURRENT_DB_VERSION) {
                // Indexes are already verified for this DB version
                return true
            }

            var allSucceeded = true
            for (sql in indexStatements) {
                runCatching {
                    db.execSQL(sql)
                }.onFailure { e ->
                    allSucceeded = false
                    logWarn(e) { "Failed to execute index statement: $sql" }
                }
            }

            if (!ensureUniqueHistoryIndex(db)) {
                allSucceeded = false
            }
            if (!ensureUniqueFloorBookmarkIndex(db)) {
                allSucceeded = false
            }

            if (allSucceeded) {
                sp.edit { putInt(KEY_LAST_OPTIMIZED_VERSION, CURRENT_DB_VERSION) }
                logDebug { "All secondary indexes created/verified for DB version $CURRENT_DB_VERSION." }
            } else {
                logWarn { "One or more index statements failed; skipping $KEY_LAST_OPTIMIZED_VERSION persistence." }
            }
            allSucceeded
        }.onFailure { e ->
            logError(e) { "Failed to ensure indexes" }
        }.getOrDefault(false)
    }

    /**
     * Deduplicates legacy `(data, type)` rows in `history` (retaining the latest entry),
     * creates a unique index so future concurrent writes cannot produce duplicate rows,
     * and drops any legacy duplicate non-unique `idx_history_data_type` index.
     */
    internal fun ensureUniqueHistoryIndex(db: SQLiteDatabase): Boolean {
        return runCatching {
            db.execSQL(
                """
                DELETE FROM history
                WHERE id NOT IN (
                    SELECT MAX(id) FROM history GROUP BY data, type
                );
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_history_data_type_unique ON history(data, type);")
            runCatching {
                db.execSQL("DROP INDEX IF EXISTS idx_history_data_type;")
            }
            true
        }.onFailure { e ->
            logWarn(e) { "Failed to enforce unique index on history(data, type)" }
        }.getOrDefault(false)
    }

    /**
     * Deduplicates legacy `(threadId, postId)` rows in `floorbookmark` (retaining the latest entry),
     * creates a unique index so concurrent upserts cannot produce duplicate bookmarks,
     * and drops any legacy non-unique `idx_floor_bookmark_thread_post` index.
     */
    internal fun ensureUniqueFloorBookmarkIndex(db: SQLiteDatabase): Boolean {
        return runCatching {
            db.execSQL(
                """
                DELETE FROM floorbookmark
                WHERE id NOT IN (
                    SELECT MAX(id) FROM floorbookmark GROUP BY threadId, postId
                );
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_floor_bookmark_thread_post_unique ON floorbookmark(threadId, postId);"
            )
            runCatching {
                db.execSQL("DROP INDEX IF EXISTS idx_floor_bookmark_thread_post;")
            }
            true
        }.onFailure { e ->
            logWarn(e) { "Failed to enforce unique index on floorbookmark(threadId, postId)" }
        }.getOrDefault(false)
    }

    /**
     * Run PRAGMA optimize to update query planner statistics.
     */
    @JvmStatic
    fun optimize(db: SQLiteDatabase) {
        runCatching {
            db.execSQL("PRAGMA optimize;")
        }.onFailure { e ->
            logWarn(e) { "Failed to run PRAGMA optimize" }
        }
    }

    fun optimize(db: SupportSQLiteDatabase) {
        runCatching {
            db.execSQL("PRAGMA optimize;")
        }.onFailure { e ->
            logWarn(e) { "Failed to run PRAGMA optimize" }
        }
    }

    /**
     * Explicit WAL checkpoint to flush log pages back to the database file.
     * When [mode] is [CheckpointMode.TRUNCATE], the WAL file is shrunk to 0 bytes.
     */
    @WorkerThread
    @JvmStatic
    @JvmOverloads
    fun checkpoint(db: SQLiteDatabase? = null, mode: CheckpointMode = CheckpointMode.PASSIVE) {
        runCatching {
            if (db != null) {
                if (db.isWriteAheadLoggingEnabled) {
                    db.rawQuery("PRAGMA wal_checkpoint(${mode.name});", null).use { cursor ->
                        cursor.moveToFirst()
                    }
                    logDebug { "WAL checkpoint(${mode.name}) completed." }
                }
                return
            }
            val supportDb = TiebaDatabase.getOrNull()?.openHelper?.writableDatabase ?: return
            checkpoint(supportDb, mode)
        }.onFailure { e ->
            logError(e) { "Failed to perform WAL checkpoint(${mode.name})" }
        }
    }

    @WorkerThread
    fun checkpoint(db: SupportSQLiteDatabase, mode: CheckpointMode = CheckpointMode.PASSIVE) {
        runCatching {
            if (db.isWriteAheadLoggingEnabled) {
                db.query("PRAGMA wal_checkpoint(${mode.name});").use { cursor ->
                    cursor.moveToFirst()
                }
                logDebug { "WAL checkpoint(${mode.name}) completed." }
            }
        }.onFailure { e ->
            logError(e) { "Failed to perform WAL checkpoint(${mode.name})" }
        }
    }

    /**
     * Asynchronously schedules a debounced WAL checkpoint on Dispatchers.IO.
     * Consolidates burst write checkpoints into a single low-overhead background operation.
     */
    @JvmStatic
    @JvmOverloads
    fun scheduleCheckpoint(delayMillis: Long = 5000L, mode: CheckpointMode = CheckpointMode.PASSIVE) {
        synchronized(this) {
            pendingCheckpointJob?.cancel()
            pendingCheckpointJob = scope.launch {
                delay(delayMillis)
                checkpoint(mode = mode)
            }
        }
    }

    /**
     * Check whether WAL mode is active on the database.
     */
    @JvmStatic
    fun isWalEnabled(db: SQLiteDatabase? = null): Boolean {
        return runCatching {
            if (db != null) {
                return db.isWriteAheadLoggingEnabled
            }
            TiebaDatabase.getOrNull()?.openHelper?.readableDatabase?.isWriteAheadLoggingEnabled == true
        }.getOrDefault(false)
    }

    @JvmStatic
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes < kb -> "$bytes B"
            bytes < mb -> String.format(Locale.US, "%.1f KB", bytes / kb)
            else -> String.format(Locale.US, "%.2f MB", bytes / mb)
        }
    }

    @JvmStatic
    suspend fun getDatabaseStats(context: Context?): DatabaseStats = withContext(Dispatchers.IO) {
        if (context == null) return@withContext DatabaseStats()
        runCatching {
            val roomDb = TiebaDatabase.getInstance(context)
            val supportDb = roomDb.openHelper.readableDatabase
            val dbPath = supportDb.path
            val mainFileSize = if (!dbPath.isNullOrBlank()) File(dbPath).length() else 0L
            val walFileSize = if (!dbPath.isNullOrBlank()) File("$dbPath-wal").length() else 0L
            DatabaseStats(
                historyCount = runCatching { roomDb.historyDao().count() }.getOrDefault(0),
                draftCount = runCatching { roomDb.draftDao().count() }.getOrDefault(0),
                searchCount = runCatching { roomDb.searchHistoryDao().count() }.getOrDefault(0),
                dbFileSizeBytes = mainFileSize + walFileSize,
                walEnabled = supportDb.isWriteAheadLoggingEnabled,
            )
        }.getOrDefault(DatabaseStats())
    }
}
