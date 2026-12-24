package com.huanchengfly.tieba.post.models.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "draft",
    indices = [
        Index(value = ["hash"], name = "idx_draft_hash", unique = true),
    ]
)
data class Draft @JvmOverloads constructor(
    var hash: String = "",
    var content: String = "",
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
)
