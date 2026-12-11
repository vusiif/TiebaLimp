package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.models.database.SearchHistory
import com.huanchengfly.tieba.post.models.database.SearchPostHistory
import com.huanchengfly.tieba.post.models.database.ThreadSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.litepal.LitePal
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Pure retention policy and SQL builder for periodic SQLite database maintenance.
 */
object DatabaseMaintenancePolicy {
    const val KEY_LAST_MAINTENANCE_TIME = "last_maintenance_timestamp"
    val MAINTENANCE_INTERVAL_MS = TimeUnit.HOURS.toMillis(24)

    const val DRAFT_RETENTION_DAYS = 30
    const val HISTORY_RETENTION_DAYS = 90
    const val SEARCH_HISTORY_RETENTION_DAYS = 90

    const val MAX_HISTORY_ROWS = 2000
    const val MAX_SEARCH_HISTORY_ROWS = 200

    /** Upper bound of locally saved thread snapshots; the oldest by updateTime are trimmed first. */
    const val MAX_THREAD_SNAPSHOTS = 200

    fun isMaintenanceDue(
        lastRunMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        intervalMs: Long = MAINTENANCE_INTERVAL_MS,
    ): Boolean {
        if (lastRunMs <= 0L) return true
        return (nowMs - lastRunMs) >= intervalMs
    }

    fun computeCutoffTimestamp(nowMs: Long, retentionDays: Int): Long {
        if (retentionDays <= 0) return nowMs
        return nowMs - TimeUnit.DAYS.toMillis(retentionDays.toLong())
    }

    fun buildRowCapDeleteSql(tableName: String, maxRows: Int): String {
        val safeMax = maxRows.coerceAtLeast(1)
        return "DELETE FROM $tableName WHERE id NOT IN (SELECT id FROM $tableName ORDER BY timestamp DESC LIMIT $safeMax);"
    }

    /** Number of oldest rows that must be removed so that at most [maxRows] remain. */
    fun computeTrimCount(totalRows: Int, maxRows: Int): Int {
        return (totalRows - maxRows.coerceAtLeast(1)).coerceAtLeast(0)
    }
}

data class MaintenanceReport(
    val expiredDraftsDeleted: Int = 0,
    val expiredHistoryDeleted: Int = 0,
    val expiredSearchDeleted: Int = 0,
    val cappedExecuted: Boolean = false,
    val ranSuccessfully: Boolean = false,
    val trimmedSnapshotsDeleted: Int = 0,
)

/**
 * Coordinates periodic, non-blocking storage compaction and TTL pruning across LitePal tables.
 * Throttled to run at most once every 24 hours after a cold-start grace delay.
 */
object DatabaseMaintenanceCoordinator {
    private const val TAG = "DatabaseMaintenance"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @JvmStatic
    fun runMaintenanceIfDueAsync(context: Context?, initialDelayMs: Long = 3500L) {
        if (context == null) return
        val appContext = context.applicationContext
        scope.launch {
            if (initialDelayMs > 0L) {
                delay(initialDelayMs)
            }
            runMaintenanceIfDue(appContext)
        }
    }

    @JvmStatic
    suspend fun runMaintenanceIfDue(
        context: Context?,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): MaintenanceReport {
        if (context == null) return MaintenanceReport()

        val sp = runCatching {
            context.getSharedPreferences(AppDatabaseManager.SP_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return MaintenanceReport()

        val lastRun = sp.getLong(DatabaseMaintenancePolicy.KEY_LAST_MAINTENANCE_TIME, 0L)
        if (!force && !DatabaseMaintenancePolicy.isMaintenanceDue(lastRun, nowMs)) {
            return MaintenanceReport()
        }

        val expiredDrafts = runCatching {
            DraftHelper.cleanExpiredDrafts(DatabaseMaintenancePolicy.DRAFT_RETENTION_DAYS)
        }.getOrDefault(0)

        val historyCutoff = DatabaseMaintenancePolicy.computeCutoffTimestamp(
            nowMs,
            DatabaseMaintenancePolicy.HISTORY_RETENTION_DAYS
        ).toString()
        val expiredHistory = runCatching {
            LitePal.deleteAll(History::class.java, "timestamp > 0 AND timestamp < ?", historyCutoff)
        }.getOrDefault(0)

        val searchCutoff = DatabaseMaintenancePolicy.computeCutoffTimestamp(
            nowMs,
            DatabaseMaintenancePolicy.SEARCH_HISTORY_RETENTION_DAYS
        ).toString()
        val expiredSearch = runCatching {
            val s1 = LitePal.deleteAll(SearchHistory::class.java, "timestamp > 0 AND timestamp < ?", searchCutoff)
            val s2 = LitePal.deleteAll(SearchPostHistory::class.java, "timestamp > 0 AND timestamp < ?", searchCutoff)
            s1 + s2
        }.getOrDefault(0)

        var cappedExecuted = false
        val trimmedSnapshots = runCatching { trimThreadSnapshots(context) }.getOrDefault(0)
        val db: SQLiteDatabase? = runCatching { LitePal.getDatabase() }.getOrNull()
        if (db != null) {
            runCatching {
                db.execSQL(
                    DatabaseMaintenancePolicy.buildRowCapDeleteSql(
                        "history",
                        DatabaseMaintenancePolicy.MAX_HISTORY_ROWS
                    )
                )
                db.execSQL(
                    DatabaseMaintenancePolicy.buildRowCapDeleteSql(
                        "searchhistory",
                        DatabaseMaintenancePolicy.MAX_SEARCH_HISTORY_ROWS
                    )
                )
                db.execSQL(
                    DatabaseMaintenancePolicy.buildRowCapDeleteSql(
                        "searchposthistory",
                        DatabaseMaintenancePolicy.MAX_SEARCH_HISTORY_ROWS
                    )
                )
                cappedExecuted = true
            }

            if (expiredDrafts + expiredHistory + expiredSearch + trimmedSnapshots > 0 || cappedExecuted) {
                AppDatabaseManager.optimize(db)
                AppDatabaseManager.checkpoint(db, AppDatabaseManager.CheckpointMode.TRUNCATE)
            }
        }

        sp.edit().putLong(DatabaseMaintenancePolicy.KEY_LAST_MAINTENANCE_TIME, nowMs).apply()
        val report = MaintenanceReport(
            expiredDraftsDeleted = expiredDrafts,
            expiredHistoryDeleted = expiredHistory,
            expiredSearchDeleted = expiredSearch,
            cappedExecuted = cappedExecuted,
            ranSuccessfully = true,
            trimmedSnapshotsDeleted = trimmedSnapshots,
        )
        runCatching {
            Log.d(
                TAG,
                "Maintenance finished: drafts=$expiredDrafts, history=$expiredHistory, search=$expiredSearch, snapshots=$trimmedSnapshots, capped=$cappedExecuted"
            )
        }
        return report
    }

    /**
     * Keeps at most [DatabaseMaintenancePolicy.MAX_THREAD_SNAPSHOTS] rows in the `threadsnapshot` table,
     * removing the least recently updated ones together with their on-disk JSON payloads.
     * Snapshots are saved explicitly by the user, so only the count cap is enforced (no age expiry).
     */
    private fun trimThreadSnapshots(context: Context): Int {
        val total = LitePal.count(ThreadSnapshot::class.java)
        val trimCount = DatabaseMaintenancePolicy.computeTrimCount(
            total,
            DatabaseMaintenancePolicy.MAX_THREAD_SNAPSHOTS
        )
        if (trimCount <= 0) return 0

        val stale = LitePal.order("updateTime asc")
            .limit(trimCount)
            .find(ThreadSnapshot::class.java)
        val snapshotDir = File(context.filesDir, "snapshots")
        var deleted = 0
        stale.forEach { snapshot ->
            runCatching { File(snapshotDir, "thread_${snapshot.threadId}.json").delete() }
            deleted += LitePal.deleteAll(
                ThreadSnapshot::class.java,
                "threadId = ?",
                snapshot.threadId
            )
        }
        return deleted
    }
}
