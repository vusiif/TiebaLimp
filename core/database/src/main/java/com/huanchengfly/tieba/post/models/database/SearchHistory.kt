package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "searchhistory",
    indices = [
        Index(value = ["timestamp"], name = "idx_search_history_time"),
        Index(value = ["content"], name = "idx_search_history_content_unique", unique = true),
    ]
)
data class SearchHistory(
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
)
