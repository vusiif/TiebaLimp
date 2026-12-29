package com.huanchengfly.tieba.post.utils

import androidx.compose.runtime.Immutable

import android.content.Context
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.fromJson
import com.huanchengfly.tieba.post.models.database.ThreadSnapshot
import com.huanchengfly.tieba.post.toJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File

object ThreadSnapshotUtil {
    @Immutable
    @Serializable
    data class SnapshotData(
        val threadId: Long,
        val title: String,
        val forumName: String,
        val authorName: String,
        val authorAvatar: String?,
        val postTime: Long,
        val snapshotTime: Long,
        val posts: List<SnapshotPost>,
    )

    @Immutable
    @Serializable
    data class SnapshotPost(
        val floor: Long,
        val postId: Long,
        val authorName: String,
        val authorAvatar: String?,
        val time: Long,
        val contentText: String,
        val images: List<SnapshotImage> = emptyList(),
        val subPosts: List<SnapshotSubPost> = emptyList(),
    )

    @Serializable
    data class SnapshotImage(
        val picUrl: String,
        val originUrl: String,
        val width: Int,
        val height: Int,
    )

    @Serializable
    data class SnapshotSubPost(
        val authorName: String,
        val contentText: String,
        val time: Long,
    )

    private fun dao(context: Context? = null) =
        if (context != null) TiebaDatabase.getInstance(context).threadSnapshotDao()
        else TiebaDatabase.getOrNull()?.threadSnapshotDao()

    private fun getSnapshotDir(context: Context): File {
        val dir = File(context.filesDir, "snapshots")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun getSnapshotFile(context: Context, threadId: Long): File {
        return File(getSnapshotDir(context), "thread_$threadId.json")
    }

    suspend fun saveSnapshot(
        context: Context,
        data: SnapshotData,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val file = getSnapshotFile(context, data.threadId)
            val json = data.toJson()
            file.writeText(json, Charsets.UTF_8)

            val now = System.currentTimeMillis()
            dao(context)?.upsertByThreadId(
                ThreadSnapshot(
                    threadId = data.threadId.toString(),
                    title = data.title,
                    forumName = data.forumName,
                    authorName = data.authorName,
                    authorAvatar = data.authorAvatar.orEmpty(),
                    floorCount = data.posts.size,
                    createTime = now,
                    updateTime = now,
                )
            )
            true
        }.getOrDefault(false)
    }

    suspend fun loadSnapshot(
        context: Context,
        threadId: Long,
    ): SnapshotData? = withContext(Dispatchers.IO) {
        runCatching {
            val file = getSnapshotFile(context, threadId)
            if (!file.exists()) return@withContext null
            val json = file.readText(Charsets.UTF_8)
            json.fromJson<SnapshotData>()
        }.getOrNull()
    }

    suspend fun getAllSnapshots(): List<ThreadSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            dao()?.getAllDesc() ?: emptyList()
        }.getOrElse { emptyList() }
    }

    suspend fun deleteSnapshot(context: Context, threadId: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val file = getSnapshotFile(context, threadId)
            if (file.exists()) {
                file.delete()
            }
            (dao(context)?.deleteByThreadId(threadId.toString()) ?: 0) > 0
        }.getOrDefault(false)
    }

    suspend fun isSnapshotSaved(threadId: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            (dao()?.countByThreadId(threadId.toString()) ?: 0) > 0
        }.getOrDefault(false)
    }
}
