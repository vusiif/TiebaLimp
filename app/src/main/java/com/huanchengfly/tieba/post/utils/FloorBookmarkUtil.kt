package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.models.database.FloorBookmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FloorBookmarkUtil {
    private fun dao() = TiebaDatabase.getOrNull()?.floorBookmarkDao()

    suspend fun getBookmarks(threadId: Long): List<FloorBookmark> = withContext(Dispatchers.IO) {
        runCatching {
            dao()?.findByThreadId(threadId.toString()) ?: emptyList()
        }.getOrElse { emptyList() }
    }

    suspend fun findBookmark(threadId: Long, postId: Long): FloorBookmark? = withContext(Dispatchers.IO) {
        runCatching {
            dao()?.findByThreadAndPost(threadId.toString(), postId.toString())
        }.getOrNull()
    }

    suspend fun addOrUpdateBookmark(
        threadId: Long,
        threadTitle: String,
        postId: Long,
        floor: Int,
        authorName: String,
        contentSnippet: String,
        note: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bookmarkDao = dao() ?: return@runCatching false
            bookmarkDao.insertReplace(
                FloorBookmark(
                    threadId = threadId.toString(),
                    threadTitle = threadTitle,
                    postId = postId.toString(),
                    floor = floor,
                    authorName = authorName,
                    contentSnippet = contentSnippet.take(120),
                    note = note.trim(),
                    timestamp = System.currentTimeMillis()
                )
            ) > 0L
        }.getOrDefault(false)
    }

    suspend fun deleteBookmark(threadId: Long, postId: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            (dao()?.deleteByThreadAndPost(threadId.toString(), postId.toString()) ?: 0) > 0
        }.getOrDefault(false)
    }

    suspend fun deleteBookmarkById(id: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            (dao()?.deleteById(id) ?: 0) > 0
        }.getOrDefault(false)
    }
}
