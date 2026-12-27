package com.huanchengfly.tieba.post.database

import androidx.annotation.VisibleForTesting
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit lossless migrations into Room v42.
 *
 * - [MIGRATION_41_42] upgrades legacy LitePal `tblite.db` (`user_version = 41`,
 *   lowercase nullable columns, unindexed duplicates) to Room's exact v42 schema.
 * - [MIGRATION_1_42] upgrades Phase 5a dev builds that created Room `tblite.db`
 *   at `user_version = 1` without data loss.
 */
object TiebaDatabaseMigrations {

    val MIGRATION_41_42: Migration = object : Migration(41, 42) {
        override fun migrate(db: SupportSQLiteDatabase) {
            migrateToV42(db)
        }
    }

    val MIGRATION_1_42: Migration = object : Migration(1, 42) {
        override fun migrate(db: SupportSQLiteDatabase) {
            migrateToV42(db)
        }
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(
        MIGRATION_41_42,
        MIGRATION_1_42,
    )

    @VisibleForTesting
    data class ColumnSpec(
        val name: String,
        val sqlType: String,
        val nonNullDefault: String? = null,
        val castToText: Boolean = false,
        val isPrimaryKey: Boolean = false,
    )

    @VisibleForTesting
    data class TableMigrationSpec(
        val tableName: String,
        val createNewTableSql: String,
        val columns: List<ColumnSpec>,
        val dedupUniqueColumns: List<String> = emptyList(),
        val preferredOrderColumns: List<String> = emptyList(),
        val finalIndexSqls: List<String> = emptyList(),
    )

    @VisibleForTesting
    val tableSpecs: List<TableMigrationSpec> = listOf(
        TableMigrationSpec(
            tableName = "account",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `account_new` (" +
                    "`uid` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`bduss` TEXT NOT NULL, " +
                    "`tbs` TEXT NOT NULL, " +
                    "`portrait` TEXT NOT NULL, " +
                    "`sToken` TEXT NOT NULL, " +
                    "`cookie` TEXT NOT NULL, " +
                    "`nameShow` TEXT, " +
                    "`intro` TEXT, " +
                    "`sex` TEXT, " +
                    "`fansNum` TEXT, " +
                    "`postNum` TEXT, " +
                    "`threadNum` TEXT, " +
                    "`concernNum` TEXT, " +
                    "`tbAge` TEXT, " +
                    "`age` TEXT, " +
                    "`birthdayShowStatus` TEXT, " +
                    "`birthdayTime` TEXT, " +
                    "`constellation` TEXT, " +
                    "`tiebaUid` TEXT, " +
                    "`loadSuccess` INTEGER NOT NULL, " +
                    "`uuid` TEXT, " +
                    "`zid` TEXT, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("uid", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("name", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("bduss", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("tbs", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("portrait", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("sToken", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("cookie", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("nameShow", "TEXT"),
                ColumnSpec("intro", "TEXT"),
                ColumnSpec("sex", "TEXT"),
                ColumnSpec("fansNum", "TEXT"),
                ColumnSpec("postNum", "TEXT"),
                ColumnSpec("threadNum", "TEXT"),
                ColumnSpec("concernNum", "TEXT"),
                ColumnSpec("tbAge", "TEXT"),
                ColumnSpec("age", "TEXT"),
                ColumnSpec("birthdayShowStatus", "TEXT"),
                ColumnSpec("birthdayTime", "TEXT"),
                ColumnSpec("constellation", "TEXT"),
                ColumnSpec("tiebaUid", "TEXT"),
                ColumnSpec("loadSuccess", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("uuid", "TEXT"),
                ColumnSpec("zid", "TEXT"),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("uid"),
            preferredOrderColumns = listOf("id"),
            finalIndexSqls = listOf(
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_account_uid` ON `account` (`uid`)",
                "CREATE INDEX IF NOT EXISTS `idx_account_name` ON `account` (`name`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "block",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `block_new` (" +
                    "`category` INTEGER NOT NULL, " +
                    "`type` INTEGER NOT NULL, " +
                    "`keywords` TEXT, " +
                    "`username` TEXT, " +
                    "`uid` TEXT, " +
                    "`pattern` TEXT, " +
                    "`minLevel` INTEGER NOT NULL, " +
                    "`ipRegion` TEXT, " +
                    "`forum` TEXT, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("category", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("type", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("keywords", "TEXT"),
                ColumnSpec("username", "TEXT"),
                ColumnSpec("uid", "TEXT"),
                ColumnSpec("pattern", "TEXT"),
                ColumnSpec("minLevel", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("ipRegion", "TEXT"),
                ColumnSpec("forum", "TEXT"),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            preferredOrderColumns = listOf("id"),
            finalIndexSqls = listOf(
                "CREATE INDEX IF NOT EXISTS `idx_block_category` ON `block` (`category`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "draft",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `draft_new` (" +
                    "`hash` TEXT NOT NULL, " +
                    "`content` TEXT NOT NULL, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("hash", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("content", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("hash"),
            preferredOrderColumns = listOf("id"),
            finalIndexSqls = listOf(
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_draft_hash` ON `draft` (`hash`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "floorbookmark",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `floorbookmark_new` (" +
                    "`threadId` TEXT NOT NULL, " +
                    "`threadTitle` TEXT NOT NULL, " +
                    "`postId` TEXT NOT NULL, " +
                    "`floor` INTEGER NOT NULL, " +
                    "`authorName` TEXT NOT NULL, " +
                    "`contentSnippet` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL, " +
                    "`timestamp` INTEGER NOT NULL, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("threadId", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("threadTitle", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("postId", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("floor", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("authorName", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("contentSnippet", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("note", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("timestamp", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("threadId", "postId"),
            preferredOrderColumns = listOf("timestamp", "id"),
            finalIndexSqls = listOf(
                "CREATE INDEX IF NOT EXISTS `idx_floor_bookmark_thread` ON `floorbookmark` (`threadId`, `floor`)",
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_floor_bookmark_thread_post_unique` ON `floorbookmark` (`threadId`, `postId`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "history",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `history_new` (" +
                    "`title` TEXT NOT NULL, " +
                    "`data` TEXT NOT NULL, " +
                    "`type` INTEGER NOT NULL, " +
                    "`timestamp` INTEGER NOT NULL, " +
                    "`count` INTEGER NOT NULL, " +
                    "`extras` TEXT, " +
                    "`avatar` TEXT, " +
                    "`username` TEXT, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("title", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("data", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("type", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("timestamp", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("count", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("extras", "TEXT"),
                ColumnSpec("avatar", "TEXT"),
                ColumnSpec("username", "TEXT"),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("data", "type"),
            preferredOrderColumns = listOf("timestamp", "id"),
            finalIndexSqls = listOf(
                "CREATE INDEX IF NOT EXISTS `idx_history_type_time` ON `history` (`type`, `timestamp`, `count`)",
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_history_data_type_unique` ON `history` (`data`, `type`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "searchhistory",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `searchhistory_new` (" +
                    "`content` TEXT NOT NULL, " +
                    "`timestamp` INTEGER NOT NULL, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("content", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("timestamp", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("content"),
            preferredOrderColumns = listOf("timestamp", "id"),
            finalIndexSqls = listOf(
                "CREATE INDEX IF NOT EXISTS `idx_search_history_time` ON `searchhistory` (`timestamp`)",
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_search_history_content_unique` ON `searchhistory` (`content`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "searchposthistory",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `searchposthistory_new` (" +
                    "`content` TEXT NOT NULL, " +
                    "`forumName` TEXT NOT NULL, " +
                    "`timestamp` INTEGER NOT NULL, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("content", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("forumName", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("timestamp", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("content"),
            preferredOrderColumns = listOf("timestamp", "id"),
            finalIndexSqls = listOf(
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_search_post_history_content` ON `searchposthistory` (`content`)",
                "CREATE INDEX IF NOT EXISTS `idx_search_post_history_time` ON `searchposthistory` (`timestamp`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "threadsnapshot",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `threadsnapshot_new` (" +
                    "`threadId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`forumName` TEXT NOT NULL, " +
                    "`authorName` TEXT NOT NULL, " +
                    "`authorAvatar` TEXT NOT NULL, " +
                    "`floorCount` INTEGER NOT NULL, " +
                    "`createTime` INTEGER NOT NULL, " +
                    "`updateTime` INTEGER NOT NULL, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("threadId", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("title", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("forumName", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("authorName", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("authorAvatar", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("floorCount", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("createTime", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("updateTime", "INTEGER", nonNullDefault = "0"),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("threadId"),
            preferredOrderColumns = listOf("updateTime", "id"),
            finalIndexSqls = listOf(
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_thread_snapshot_thread` ON `threadsnapshot` (`threadId`)",
                "CREATE INDEX IF NOT EXISTS `idx_thread_snapshot_time` ON `threadsnapshot` (`updateTime`)",
            ),
        ),
        TableMigrationSpec(
            tableName = "topforum",
            createNewTableSql =
                "CREATE TABLE IF NOT EXISTS `topforum_new` (" +
                    "`forumId` TEXT NOT NULL, " +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)",
            columns = listOf(
                ColumnSpec("forumId", "TEXT", nonNullDefault = "''", castToText = true),
                ColumnSpec("id", "INTEGER", isPrimaryKey = true),
            ),
            dedupUniqueColumns = listOf("forumId"),
            preferredOrderColumns = listOf("id"),
            finalIndexSqls = listOf(
                "CREATE UNIQUE INDEX IF NOT EXISTS `idx_top_forum_forumId` ON `topforum` (`forumId`)",
            ),
        ),
    )

    @VisibleForTesting
    fun migrateToV42(db: SupportSQLiteDatabase) {
        for (spec in tableSpecs) {
            migrateTable(db, spec)
        }
        // Remove LitePal's internal metadata table if present.
        db.execSQL("DROP TABLE IF EXISTS `table_schema`")
    }

    private fun migrateTable(db: SupportSQLiteDatabase, spec: TableMigrationSpec) {
        val tempTable = "${spec.tableName}_new"
        db.execSQL("DROP TABLE IF EXISTS `$tempTable`")
        db.execSQL(spec.createNewTableSql)

        if (tableExists(db, spec.tableName)) {
            val existingColumns = readExistingColumns(db, spec.tableName)
            val tempDedupIndex = "idx_mig_tmp_${spec.tableName}"
            if (spec.dedupUniqueColumns.isNotEmpty()) {
                val uniqueColsSql = spec.dedupUniqueColumns.joinToString(", ") { "`$it`" }
                db.execSQL("CREATE UNIQUE INDEX `$tempDedupIndex` ON `$tempTable` ($uniqueColsSql)")
            }

            val insertCols = mutableListOf<String>()
            val selectExprs = mutableListOf<String>()
            for (col in spec.columns) {
                val existingCol = existingColumns[col.name.lowercase()]
                if (col.isPrimaryKey) {
                    if (existingCol != null) {
                        insertCols.add("`${col.name}`")
                        selectExprs.add("`$existingCol`")
                    }
                    continue
                }
                insertCols.add("`${col.name}`")
                selectExprs.add(buildSelectExpression(col, existingCol))
            }

            val orderClauses = spec.preferredOrderColumns.mapNotNull { orderCol ->
                val actualCol = existingColumns[orderCol.lowercase()] ?: return@mapNotNull null
                if (orderCol.equals("id", ignoreCase = true)) {
                    "`$actualCol` ASC"
                } else {
                    "COALESCE(`$actualCol`, 0) ASC"
                }
            }
            val orderBySql = if (orderClauses.isNotEmpty()) {
                " ORDER BY ${orderClauses.joinToString(", ")}"
            } else {
                ""
            }

            val insertVerb = if (spec.dedupUniqueColumns.isNotEmpty()) {
                "INSERT OR REPLACE INTO"
            } else {
                "INSERT OR IGNORE INTO"
            }
            db.execSQL(
                "$insertVerb `$tempTable` (${insertCols.joinToString(", ")}) " +
                    "SELECT ${selectExprs.joinToString(", ")} FROM `${spec.tableName}`$orderBySql"
            )

            if (spec.dedupUniqueColumns.isNotEmpty()) {
                db.execSQL("DROP INDEX IF EXISTS `$tempDedupIndex`")
            }
            db.execSQL("DROP TABLE `${spec.tableName}`")
        }

        db.execSQL("ALTER TABLE `$tempTable` RENAME TO `${spec.tableName}`")
        for (indexSql in spec.finalIndexSqls) {
            db.execSQL(indexSql)
        }
    }

    private fun buildSelectExpression(col: ColumnSpec, existingCol: String?): String {
        if (existingCol == null) {
            return col.nonNullDefault ?: "NULL"
        }
        val quoted = "`$existingCol`"
        return when {
            col.nonNullDefault != null && col.castToText ->
                "COALESCE(CAST($quoted AS TEXT), ${col.nonNullDefault})"
            col.nonNullDefault != null ->
                "COALESCE($quoted, ${col.nonNullDefault})"
            else -> quoted
        }
    }

    private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
        db.query(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND LOWER(name) = LOWER(?) LIMIT 1",
            arrayOf(tableName)
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    private fun readExistingColumns(db: SupportSQLiteDatabase, tableName: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) {
                    val colName = cursor.getString(nameIdx)
                    if (!colName.isNullOrEmpty()) {
                        result[colName.lowercase()] = colName
                    }
                }
            }
        }
        return result
    }
}
