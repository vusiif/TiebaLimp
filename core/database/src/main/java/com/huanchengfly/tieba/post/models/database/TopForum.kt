package com.huanchengfly.tieba.post.models.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "topforum",
    indices = [
        Index(value = ["forumId"], name = "idx_top_forum_forumId", unique = true),
    ]
)
data class TopForum @JvmOverloads constructor(
    var forumId: String = "",
    @PrimaryKey(autoGenerate = true)
    var id: Int = 0,
)
