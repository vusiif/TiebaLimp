package com.huanchengfly.tieba.post.models.database

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "history",
    indices = [
        Index(value = ["type", "timestamp", "count"], name = "idx_history_type_time"),
        Index(value = ["data", "type"], name = "idx_history_data_type_unique", unique = true),
    ]
)
data class History(
    val title: String = "",
    val data: String = "",
    val type: Int = 0,
    val timestamp: Long = 0,
    val count: Int = 0,
    val extras: String? = null,
    val avatar: String? = null,
    val username: String? = null,
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
)
