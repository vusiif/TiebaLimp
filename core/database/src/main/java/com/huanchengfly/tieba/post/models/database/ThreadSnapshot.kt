package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "threadsnapshot",
    indices = [
        Index(value = ["threadId"], name = "idx_thread_snapshot_thread", unique = true),
        Index(value = ["updateTime"], name = "idx_thread_snapshot_time"),
    ]
)
data class ThreadSnapshot(
    var threadId: String = "",
    var title: String = "",
    var forumName: String = "",
    var authorName: String = "",
    var authorAvatar: String = "",
    var floorCount: Int = 0,
    var createTime: Long = System.currentTimeMillis(),
    var updateTime: Long = System.currentTimeMillis(),
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
)
