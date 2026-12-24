package com.huanchengfly.tieba.post.models

import com.huanchengfly.tieba.post.utils.AppJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Structured rich draft holding both text, attached images, origin image setting and update timestamp.
 */
@Serializable
data class DraftModel(
    @SerialName("text")
    val text: String = "",
    @SerialName("images")
    val imageUris: List<String> = emptyList(),
    @SerialName("is_origin")
    val isOriginImage: Boolean = false,
    @SerialName("timestamp")
    val updateTimestamp: Long = System.currentTimeMillis(),
    @SerialName("forum_id")
    val forumId: Long = 0L,
    @SerialName("forum_name")
    val forumName: String = "",
    @SerialName("thread_id")
    val threadId: Long = 0L,
    @SerialName("post_id")
    val postId: Long? = null,
    @SerialName("sub_post_id")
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
        return AppJson.encodeToString(this)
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
                    val element = AppJson.parseToJsonElement(trimmed)
                    val obj = element as? JsonObject ?: return@runCatching null
                    val keys = obj.keys
                    if (keys.isEmpty() || !keys.contains("text") || !keys.all { it in KNOWN_JSON_KEYS }) {
                        return@runCatching null
                    }
                    val textEl = obj["text"] as? JsonPrimitive ?: return@runCatching null
                    if (!textEl.isString) {
                        return@runCatching null
                    }
                    AppJson.decodeFromJsonElement<DraftModel>(obj)
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return DraftModel(text = raw)
        }
    }
}
