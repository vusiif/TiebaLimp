package com.huanchengfly.tieba.post.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.models.database.Draft
import com.huanchengfly.tieba.post.models.database.FloorBookmark
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.models.database.SearchHistory
import com.huanchengfly.tieba.post.models.database.SearchPostHistory
import com.huanchengfly.tieba.post.models.database.ThreadSnapshot
import com.huanchengfly.tieba.post.models.database.TopForum

@Dao
interface AccountDao {
    @Query("SELECT * FROM account")
    fun getAll(): List<Account>

    @Query("SELECT * FROM account WHERE id = :id LIMIT 1")
    fun findById(id: Int): Account?

    @Query("SELECT * FROM account WHERE uid = :uid LIMIT 1")
    fun findByUid(uid: String): Account?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(account: Account): Long

    @Update
    fun update(account: Account): Int

    @Query("DELETE FROM account WHERE id = :id")
    fun deleteById(id: Int): Int

    @Transaction
    fun upsertByUid(account: Account, uid: String = account.uid): Long {
        val existing = findByUid(uid)
        return if (existing != null) {
            update(account.copy(id = existing.id))
            existing.id.toLong()
        } else {
            insert(account.copy(id = 0))
        }
    }
}

@Dao
interface BlockDao {
    @Query("SELECT * FROM block")
    fun getAll(): List<Block>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(block: Block): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(blocks: List<Block>): List<Long>

    @Query("DELETE FROM block WHERE id = :id")
    fun deleteById(id: Long): Int

    @Query("DELETE FROM block")
    fun deleteAll(): Int

    @Query("DELETE FROM block WHERE category = :category")
    fun deleteByCategory(category: Int): Int
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM draft WHERE hash = :hash LIMIT 1")
    fun findByHash(hash: String): Draft?

    @Query("SELECT COUNT(*) FROM draft WHERE hash = :hash")
    fun countByHash(hash: String): Int

    @Query("SELECT COUNT(*) FROM draft")
    fun count(): Int

    @Query("SELECT * FROM draft WHERE hash NOT LIKE :prefixPattern")
    fun findExcludingPrefix(prefixPattern: String): List<Draft>

    @Query("SELECT * FROM draft WHERE hash LIKE :prefixPattern")
    fun findByPrefix(prefixPattern: String): List<Draft>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(draft: Draft): Long

    @Update
    fun update(draft: Draft): Int

    @Transaction
    fun upsertByHash(hash: String, content: String): Long {
        val existing = findByHash(hash)
        return if (existing != null) {
            update(existing.copy(content = content))
            existing.id
        } else {
            insert(Draft(hash = hash, content = content))
        }
    }

    @Query("DELETE FROM draft WHERE hash = :hash")
    fun deleteByHash(hash: String): Int

    @Query("DELETE FROM draft WHERE hash = :hash1 OR hash = :hash2")
    fun deleteByHashes(hash1: String, hash2: String): Int

    @Query("DELETE FROM draft WHERE hash NOT LIKE :prefixPattern")
    fun deleteExcludingPrefix(prefixPattern: String): Int
}

@Dao
interface FloorBookmarkDao {
    @Query("SELECT * FROM floorbookmark WHERE threadId = :threadId ORDER BY floor ASC")
    fun findByThreadId(threadId: String): List<FloorBookmark>

    @Query("SELECT * FROM floorbookmark WHERE threadId = :threadId AND postId = :postId LIMIT 1")
    fun findByThreadAndPost(threadId: String, postId: String): FloorBookmark?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertReplace(bookmark: FloorBookmark): Long

    @Query("DELETE FROM floorbookmark WHERE threadId = :threadId AND postId = :postId")
    fun deleteByThreadAndPost(threadId: String, postId: String): Int

    @Query("DELETE FROM floorbookmark WHERE id = :id")
    fun deleteById(id: Long): Int
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY timestamp DESC, count DESC LIMIT :limit")
    fun getTopAll(limit: Int): List<History>

    @Query("SELECT * FROM history WHERE type = :type ORDER BY timestamp DESC, count DESC LIMIT :limit OFFSET :offset")
    fun getByType(type: Int, limit: Int, offset: Int): List<History>

    @Query("SELECT * FROM history WHERE data = :data AND type = :type LIMIT 1")
    fun findByDataAndType(data: String, type: Int): History?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(history: History): Long

    @Update
    fun update(history: History): Int

    @Query("DELETE FROM history WHERE id = :id")
    fun deleteById(id: Long): Int

    @Query("DELETE FROM history")
    fun deleteAll(): Int

    @Query("DELETE FROM history WHERE timestamp > 0 AND timestamp < :cutoff")
    fun deleteExpired(cutoff: Long): Int

    @Query("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY timestamp DESC LIMIT :maxRows)")
    fun trimToMaxRows(maxRows: Int): Int

    @Query("SELECT COUNT(*) FROM history")
    fun count(): Int
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM searchhistory ORDER BY timestamp DESC")
    fun getAllDesc(): List<SearchHistory>

    @Query("SELECT * FROM searchhistory WHERE content = :content LIMIT 1")
    fun findByContent(content: String): SearchHistory?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(item: SearchHistory): Long

    @Update
    fun update(item: SearchHistory): Int

    @Transaction
    fun upsertByContent(content: String, timestamp: Long = System.currentTimeMillis()): Long {
        val existing = findByContent(content)
        return if (existing != null) {
            update(existing.copy(timestamp = timestamp))
            existing.id
        } else {
            insert(SearchHistory(content = content, timestamp = timestamp))
        }
    }

    @Query("DELETE FROM searchhistory WHERE id = :id")
    fun deleteById(id: Long): Int

    @Query("DELETE FROM searchhistory")
    fun deleteAll(): Int

    @Query("DELETE FROM searchhistory WHERE timestamp > 0 AND timestamp < :cutoff")
    fun deleteExpired(cutoff: Long): Int

    @Query("DELETE FROM searchhistory WHERE id NOT IN (SELECT id FROM searchhistory ORDER BY timestamp DESC LIMIT :maxRows)")
    fun trimToMaxRows(maxRows: Int): Int

    @Query("SELECT COUNT(*) FROM searchhistory")
    fun count(): Int
}

@Dao
interface SearchPostHistoryDao {
    @Query("SELECT * FROM searchposthistory ORDER BY timestamp DESC")
    fun getAllDesc(): List<SearchPostHistory>

    @Query("SELECT * FROM searchposthistory WHERE content = :content LIMIT 1")
    fun findByContent(content: String): SearchPostHistory?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(item: SearchPostHistory): Long

    @Update
    fun update(item: SearchPostHistory): Int

    @Transaction
    fun upsertByContent(
        content: String,
        forumName: String,
        timestamp: Long = System.currentTimeMillis(),
    ): Long {
        val existing = findByContent(content)
        return if (existing != null) {
            update(existing.copy(forumName = forumName, timestamp = timestamp))
            existing.id
        } else {
            insert(SearchPostHistory(content = content, forumName = forumName, timestamp = timestamp))
        }
    }

    @Query("DELETE FROM searchposthistory WHERE id = :id")
    fun deleteById(id: Long): Int

    @Query("DELETE FROM searchposthistory")
    fun deleteAll(): Int

    @Query("DELETE FROM searchposthistory WHERE timestamp > 0 AND timestamp < :cutoff")
    fun deleteExpired(cutoff: Long): Int

    @Query("DELETE FROM searchposthistory WHERE id NOT IN (SELECT id FROM searchposthistory ORDER BY timestamp DESC LIMIT :maxRows)")
    fun trimToMaxRows(maxRows: Int): Int
}

@Dao
interface ThreadSnapshotDao {
    @Query("SELECT * FROM threadsnapshot WHERE threadId = :threadId LIMIT 1")
    fun findByThreadId(threadId: String): ThreadSnapshot?

    @Query("SELECT * FROM threadsnapshot ORDER BY updateTime DESC")
    fun getAllDesc(): List<ThreadSnapshot>

    @Query("SELECT * FROM threadsnapshot ORDER BY updateTime ASC LIMIT :limit")
    fun getOldest(limit: Int): List<ThreadSnapshot>

    @Query("SELECT COUNT(*) FROM threadsnapshot")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM threadsnapshot WHERE threadId = :threadId")
    fun countByThreadId(threadId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(snapshot: ThreadSnapshot): Long

    @Update
    fun update(snapshot: ThreadSnapshot): Int

    @Transaction
    fun upsertByThreadId(snapshot: ThreadSnapshot): Long {
        val existing = findByThreadId(snapshot.threadId)
        return if (existing != null) {
            update(snapshot.copy(id = existing.id, createTime = existing.createTime))
            existing.id
        } else {
            insert(snapshot.copy(id = 0L))
        }
    }

    @Query("DELETE FROM threadsnapshot WHERE threadId = :threadId")
    fun deleteByThreadId(threadId: String): Int
}

@Dao
interface TopForumDao {
    @Query("SELECT * FROM topforum")
    fun getAll(): List<TopForum>

    @Query("SELECT * FROM topforum WHERE forumId = :forumId LIMIT 1")
    fun findByForumId(forumId: String): TopForum?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(topForum: TopForum): Long

    @Transaction
    fun upsertByForumId(forumId: String): Long {
        val existing = findByForumId(forumId)
        return existing?.id?.toLong() ?: insert(TopForum(forumId = forumId))
    }

    @Query("DELETE FROM topforum WHERE forumId = :forumId")
    fun deleteByForumId(forumId: String): Int
}
