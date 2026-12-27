package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "floorbookmark",
    indices = [
        Index(value = ["threadId", "floor"], name = "idx_floor_bookmark_thread"),
        Index(value = ["threadId", "postId"], name = "idx_floor_bookmark_thread_post_unique", unique = true),
    ]
)
data class FloorBookmark(
    val threadId: String = "",
    val threadTitle: String = "",
    val postId: String = "",
    val floor: Int = 0,
    val authorName: String = "",
    val contentSnippet: String = "",
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
)
