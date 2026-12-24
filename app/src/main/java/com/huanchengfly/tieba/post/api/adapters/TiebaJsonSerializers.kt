package com.huanchengfly.tieba.post.api.adapters

import com.huanchengfly.tieba.post.api.models.ForumPageBean
import com.huanchengfly.tieba.post.api.models.MessageListBean
import com.huanchengfly.tieba.post.api.models.SearchForumBean
import com.huanchengfly.tieba.post.api.models.SearchUserBean
import com.huanchengfly.tieba.post.api.models.ThreadContentBean
import com.huanchengfly.tieba.post.api.models.UserPostBean
import com.huanchengfly.tieba.post.utils.StringUtil
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private fun JsonElement?.asNullableString(): String? =
    (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

private fun JsonElement?.asNullableLong(): Long? =
    (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.longOrNull
        ?: asNullableString()?.toLongOrNull()

private fun JsonElement?.asNullableInt(): Int? =
    (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull
        ?: asNullableString()?.toIntOrNull()

object LenientIntSerializer : KSerializer<Int> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LenientInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeInt()
        return jsonDecoder.decodeJsonElement().asNullableInt() ?: 0
    }

    override fun serialize(encoder: Encoder, value: Int) {
        encoder.encodeInt(value)
    }
}

object ErrorMsgSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ErrorMsg", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonNull -> ""
            is JsonPrimitive -> element.contentOrNull.orEmpty()
            is JsonObject -> element["errmsg"].asNullableString().orEmpty()
            else -> ""
        }
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

@OptIn(ExperimentalSerializationApi::class)
object PortraitSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Portrait", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder
            ?: return StringUtil.getAvatarUrl(decoder.decodeString())
        val raw = jsonDecoder.decodeJsonElement().asNullableString().orEmpty()
        return StringUtil.getAvatarUrl(raw)
    }

    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value)
    }
}

object StringToBooleanSerializer : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("StringToBoolean", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Boolean {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString() == "1"
        val raw = jsonDecoder.decodeJsonElement().asNullableString()
        return raw == "1" || raw.equals("true", ignoreCase = true)
    }

    override fun serialize(encoder: Encoder, value: Boolean) {
        encoder.encodeString(if (value) "1" else "0")
    }
}

object MediaListSerializer : KSerializer<List<ForumPageBean.MediaInfoBean>> {
    private val delegate = ListSerializer(ForumPageBean.MediaInfoBean.serializer())
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<ForumPageBean.MediaInfoBean> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonArray) return emptyList()
        val result = ArrayList<ForumPageBean.MediaInfoBean>(element.size)
        for (item in element) {
            if (item !is JsonObject) continue
            val type = item["type"].asNullableString()
            if (type == "3") {
                result.add(
                    ForumPageBean.MediaInfoBean(
                        type = type,
                        bigPic = item["big_pic"].asNullableString(),
                        originPic = item["origin_pic"].asNullableString(),
                        srcPic = item["src_pic"].asNullableString(),
                        postId = item["post_id"].asNullableString(),
                        isLongPic = item["is_long_pic"].asNullableString(),
                        showOriginalBtn = item["show_original_btn"].asNullableString(),
                    )
                )
            }
        }
        return result
    }

    override fun serialize(encoder: Encoder, value: List<ForumPageBean.MediaInfoBean>) {
        delegate.serialize(encoder, value)
    }
}

object MessageListSerializer : KSerializer<List<MessageListBean.MessageInfoBean>> {
    private val delegate = ListSerializer(MessageListBean.MessageInfoBean.serializer())
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<MessageListBean.MessageInfoBean> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonArray) return emptyList()
        return jsonDecoder.json.decodeFromJsonElement(delegate, element)
    }

    override fun serialize(encoder: Encoder, value: List<MessageListBean.MessageInfoBean>) {
        delegate.serialize(encoder, value)
    }
}

@OptIn(ExperimentalSerializationApi::class)
object ForumExactMatchSerializer : KSerializer<SearchForumBean.ForumInfoBean?> {
    private val delegate = SearchForumBean.ForumInfoBean.serializer()
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): SearchForumBean.ForumInfoBean? {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonObject) return null
        return jsonDecoder.json.decodeFromJsonElement(delegate, element)
    }

    override fun serialize(encoder: Encoder, value: SearchForumBean.ForumInfoBean?) {
        if (value == null) encoder.encodeNull() else delegate.serialize(encoder, value)
    }
}

object ForumFuzzyMatchSerializer : KSerializer<List<SearchForumBean.ForumInfoBean>> {
    private val delegate = ListSerializer(SearchForumBean.ForumInfoBean.serializer())
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<SearchForumBean.ForumInfoBean> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        val objects: List<JsonObject> = when (element) {
            is JsonArray -> element.mapNotNull { it as? JsonObject }
            is JsonObject -> element.values.mapNotNull { it as? JsonObject }
            else -> emptyList()
        }
        return objects.map { obj ->
            SearchForumBean.ForumInfoBean(
                forumId = obj["forum_id"].asNullableLong(),
                forumName = obj["forum_name"].asNullableString(),
                forumNameShow = obj["forum_name_show"].asNullableString(),
                avatar = obj["avatar"].asNullableString(),
                postNum = obj["post_num"].asNullableString() ?: "0",
                concernNum = obj["concern_num"].asNullableString() ?: "0",
                hasConcerned = obj["has_concerned"].asNullableInt() ?: 0,
            )
        }
    }

    override fun serialize(encoder: Encoder, value: List<SearchForumBean.ForumInfoBean>) {
        delegate.serialize(encoder, value)
    }
}

@OptIn(ExperimentalSerializationApi::class)
object UserExactMatchSerializer : KSerializer<SearchUserBean.UserBean?> {
    private val delegate = SearchUserBean.UserBean.serializer()
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): SearchUserBean.UserBean? {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonObject) return null
        return jsonDecoder.json.decodeFromJsonElement(delegate, element)
    }

    override fun serialize(encoder: Encoder, value: SearchUserBean.UserBean?) {
        if (value == null) encoder.encodeNull() else delegate.serialize(encoder, value)
    }
}

object UserFuzzyMatchSerializer : KSerializer<List<SearchUserBean.UserBean>> {
    private val delegate = ListSerializer(SearchUserBean.UserBean.serializer())
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<SearchUserBean.UserBean> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        val objects: List<JsonObject> = when (element) {
            is JsonArray -> element.mapNotNull { it as? JsonObject }
            is JsonObject -> element.values.mapNotNull { it as? JsonObject }
            else -> emptyList()
        }
        return objects.map { obj ->
            SearchUserBean.UserBean(
                id = obj["id"].asNullableString(),
                intro = obj["intro"].asNullableString(),
                userNickname = obj["user_nickname"].asNullableString(),
                showNickname = obj["show_nickname"].asNullableString(),
                name = obj["name"].asNullableString(),
                portrait = obj["portrait"].asNullableString(),
                fansNum = obj["fans_num"].asNullableString(),
                hasConcerned = obj["has_concerned"].asNullableInt() ?: 0,
            )
        }
    }

    override fun serialize(encoder: Encoder, value: List<SearchUserBean.UserBean>) {
        delegate.serialize(encoder, value)
    }
}

object ContentMsgListSerializer : KSerializer<List<ThreadContentBean.ContentBean>> {
    private val itemSerializer = ThreadContentBean.ContentBean.serializer()
    private val delegate = ListSerializer(itemSerializer)
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<ThreadContentBean.ContentBean> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonArray) return emptyList()
        val list = ArrayList<ThreadContentBean.ContentBean>(element.size)
        for (item in element) {
            if (item is JsonObject) {
                list.add(jsonDecoder.json.decodeFromJsonElement(itemSerializer, item))
            }
        }
        return list
    }

    override fun serialize(encoder: Encoder, value: List<ThreadContentBean.ContentBean>) {
        delegate.serialize(encoder, value)
    }
}

@OptIn(ExperimentalSerializationApi::class)
object SubPostListSerializer : KSerializer<ThreadContentBean.SubPostListBean?> {
    private val delegate = ThreadContentBean.SubPostListBean.serializer()
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): ThreadContentBean.SubPostListBean? {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonArray -> ThreadContentBean.SubPostListBean()
            is JsonObject -> jsonDecoder.json.decodeFromJsonElement(delegate, element)
            else -> null
        }
    }

    override fun serialize(encoder: Encoder, value: ThreadContentBean.SubPostListBean?) {
        if (value == null) encoder.encodeNull() else delegate.serialize(encoder, value)
    }
}

object UserPostContentListSerializer : KSerializer<List<UserPostBean.ContentBean>> {
    private val delegate = ListSerializer(UserPostBean.ContentBean.serializer())
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun deserialize(decoder: Decoder): List<UserPostBean.ContentBean> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonArray) return emptyList()
        val list = ArrayList<UserPostBean.ContentBean>(element.size)
        for (item in element) {
            if (item !is JsonObject) continue
            val postContents = ArrayList<UserPostBean.PostContentBean>()
            val contentEl = item["post_content"]
            if (contentEl is JsonArray) {
                for (subItem in contentEl) {
                    if (subItem !is JsonObject) continue
                    postContents.add(
                        UserPostBean.PostContentBean(
                            type = subItem["type"].asNullableString() ?: "0",
                            text = subItem["text"].asNullableString() ?: "",
                        )
                    )
                }
            }
            list.add(
                UserPostBean.ContentBean(
                    postContent = postContents,
                    createTime = item["create_time"].asNullableString(),
                    postId = item["post_id"].asNullableString(),
                )
            )
        }
        return list
    }

    override fun serialize(encoder: Encoder, value: List<UserPostBean.ContentBean>) {
        delegate.serialize(encoder, value)
    }
}
