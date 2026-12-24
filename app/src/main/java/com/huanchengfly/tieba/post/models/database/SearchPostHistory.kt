package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "searchposthistory",
    indices = [
        Index(value = ["content"], name = "idx_search_post_history_content", unique = true),
        Index(value = ["timestamp"], name = "idx_search_post_history_time"),
    ]
)
data class SearchPostHistory(
    val content: String,
    val forumName: String,
    val timestamp: Long = System.currentTimeMillis(),
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
)
