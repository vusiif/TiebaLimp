package com.huanchengfly.tieba.post.models

import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import com.huanchengfly.tieba.post.utils.GsonUtil

/**
 * Structured rich draft holding both text, attached images, origin image setting and update timestamp.
 */
data class DraftModel(
    @SerializedName("text")
    val text: String = "",
    @SerializedName("images")
    val imageUris: List<String> = emptyList(),
    @SerializedName("is_origin")
    val isOriginImage: Boolean = false,
    @SerializedName("timestamp")
    val updateTimestamp: Long = System.currentTimeMillis(),
    @SerializedName("forum_id")
    val forumId: Long = 0L,
    @SerializedName("forum_name")
    val forumName: String = "",
    @SerializedName("thread_id")
    val threadId: Long = 0L,
    @SerializedName("post_id")
    val postId: Long? = null,
    @SerializedName("sub_post_id")
    val subPostId: Long? = null,
) {
    /**
     * True if there is neither text nor any attached images.
     */
    fun isBlank(): Boolean = text.isBlank() && imageUris.isEmpty()

    /**
     * True if user-editable content matches [other], ignoring [updateTimestamp].
     */
    fun hasSameContent(other: DraftModel): Boolean {
        return text == other.text &&
            imageUris == other.imageUris &&
            isOriginImage == other.isOriginImage
    }

    /**
     * Serialize to JSON string for persistent database storage.
     */
    fun serialize(): String {
        return GsonUtil.getGson().toJson(this)
    }

    companion object {
        private val KNOWN_JSON_KEYS = setOf(
            "text",
            "images",
            "is_origin",
            "timestamp",
            "forum_id",
            "forum_name",
            "thread_id",
            "post_id",
            "sub_post_id",
        )

        /**
         * Deserializes either a rich JSON draft or a legacy plain-text draft.
         * Validates that JSON payloads strictly match [DraftModel]'s schema keys so
         * plain-text posts containing JSON snippets are not misclassified.
         */
        fun deserialize(raw: String?): DraftModel {
            if (raw.isNullOrBlank()) return DraftModel()
            val trimmed = raw.trim()
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                val parsed = runCatching {
                    val element = JsonParser.parseString(trimmed)
                    if (!element.isJsonObject) return@runCatching null
                    val obj = element.asJsonObject
                    val keys = obj.keySet()
                    if (keys.isEmpty() || !keys.contains("text") || !keys.all { it in KNOWN_JSON_KEYS }) {
                        return@runCatching null
                    }
                    val textEl = obj.get("text")
                    if (textEl == null || !textEl.isJsonPrimitive || !textEl.asJsonPrimitive.isString) {
                        return@runCatching null
                    }
                    GsonUtil.getGson().fromJson(obj, DraftModel::class.java)
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return DraftModel(text = raw)
        }
    }
}
