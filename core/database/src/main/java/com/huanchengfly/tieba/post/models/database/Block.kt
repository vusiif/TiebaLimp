package com.huanchengfly.tieba.post.models.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.json.Json

@Entity(
    tableName = "block",
    indices = [
        Index(value = ["category"], name = "idx_block_category"),
    ]
)
data class Block @JvmOverloads constructor(
    val category: Int = 0,
    val type: Int = 0,
    val keywords: String? = null,
    val username: String? = null,
    val uid: String? = null,
    val pattern: String? = null,
    val minLevel: Int = 0,
    val ipRegion: String? = null,
    val forum: String? = null,
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
) {
    companion object {
        const val CATEGORY_BLACK_LIST = 10
        const val CATEGORY_WHITE_LIST = 11

        const val TYPE_KEYWORD = 0
        const val TYPE_USER = 1
        const val TYPE_REGEX = 2
        const val TYPE_USER_LEVEL = 3
        const val TYPE_IP_REGION = 4

        private val blockKeywordsJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun Block.getKeywords(): List<String> {
            val raw = keywords?.takeIf { it.isNotBlank() } ?: return emptyList()
            return runCatching {
                blockKeywordsJson.decodeFromString<List<String>>(raw)
            }.getOrDefault(emptyList())
        }
    }
}
