package com.huanchengfly.tieba.post.utils

import androidx.core.content.edit

import android.content.Context
import android.util.Log
import com.huanchengfly.tieba.post.database.TiebaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
 * Coordinates periodic, non-blocking storage compaction and TTL pruning across Room tables.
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

        val roomDb = runCatching { TiebaDatabase.getInstance(context) }.getOrNull()

        val expiredDrafts = runCatching {
            DraftHelper.cleanExpiredDrafts(DatabaseMaintenancePolicy.DRAFT_RETENTION_DAYS)
        }.getOrDefault(0)

        val historyCutoff = DatabaseMaintenancePolicy.computeCutoffTimestamp(
            nowMs,
            DatabaseMaintenancePolicy.HISTORY_RETENTION_DAYS
        )
        val expiredHistory = runCatching {
            roomDb?.historyDao()?.deleteExpired(historyCutoff) ?: 0
        }.getOrDefault(0)

        val searchCutoff = DatabaseMaintenancePolicy.computeCutoffTimestamp(
            nowMs,
            DatabaseMaintenancePolicy.SEARCH_HISTORY_RETENTION_DAYS
        )
        val expiredSearch = runCatching {
            val s1 = roomDb?.searchHistoryDao()?.deleteExpired(searchCutoff) ?: 0
            val s2 = roomDb?.searchPostHistoryDao()?.deleteExpired(searchCutoff) ?: 0
            s1 + s2
        }.getOrDefault(0)

        var cappedExecuted = false
        val trimmedSnapshots = runCatching { trimThreadSnapshots(context, roomDb) }.getOrDefault(0)
        if (roomDb != null) {
            runCatching {
                roomDb.historyDao().trimToMaxRows(DatabaseMaintenancePolicy.MAX_HISTORY_ROWS)
                roomDb.searchHistoryDao().trimToMaxRows(DatabaseMaintenancePolicy.MAX_SEARCH_HISTORY_ROWS)
                roomDb.searchPostHistoryDao().trimToMaxRows(DatabaseMaintenancePolicy.MAX_SEARCH_HISTORY_ROWS)
                cappedExecuted = true
            }

            if (expiredDrafts + expiredHistory + expiredSearch + trimmedSnapshots > 0 || cappedExecuted) {
                val supportDb = roomDb.openHelper.writableDatabase
                AppDatabaseManager.optimize(supportDb)
                AppDatabaseManager.checkpoint(supportDb, AppDatabaseManager.CheckpointMode.TRUNCATE)
            }
        }

        sp.edit { putLong(DatabaseMaintenancePolicy.KEY_LAST_MAINTENANCE_TIME, nowMs) }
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
     */
    private fun trimThreadSnapshots(context: Context, roomDb: TiebaDatabase?): Int {
        val dao = roomDb?.threadSnapshotDao() ?: return 0
        val total = dao.count()
        val trimCount = DatabaseMaintenancePolicy.computeTrimCount(
            total,
            DatabaseMaintenancePolicy.MAX_THREAD_SNAPSHOTS
        )
        if (trimCount <= 0) return 0

        val stale = dao.getOldest(trimCount)
        val snapshotDir = File(context.filesDir, "snapshots")
        var deleted = 0
        stale.forEach { snapshot ->
            runCatching { File(snapshotDir, "thread_${snapshot.threadId}.json").delete() }
            deleted += dao.deleteByThreadId(snapshot.threadId)
        }
        return deleted
    }
}
