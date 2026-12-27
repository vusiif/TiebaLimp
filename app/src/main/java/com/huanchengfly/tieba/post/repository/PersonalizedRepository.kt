package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.personalized.PersonalizedResponse
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.SwrCacheManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

object PersonalizedRepository {
    private const val KEY_PERSONALIZED_FEED = "personalized_feed_first_page"

    internal fun buildCacheKey(uid: String?): String {
        val resolvedUid = uid?.takeIf { it.isNotBlank() } ?: "guest"
        return "${resolvedUid}_$KEY_PERSONALIZED_FEED"
    }

    internal fun filterLiveThreads(response: PersonalizedResponse): PersonalizedResponse {
        val data = response.data_ ?: return response
        val liveThreadIds = data.thread_list.asSequence()
            .filter { it.ala_info != null }
            .map { it.id }
            .toSet()
        return response.copy(
            data_ = data.copy(
                thread_list = data.thread_list.filter { it.id !in liveThreadIds },
                thread_personalized = data.thread_personalized.filter {
                    it.tid !in liveThreadIds
                }
            )
        )
    }

    /**
     * 个性推荐
     *
     * @param loadType 加载类型（1 - 下拉刷新 2 - 加载更多）
     * @param page 分页页码
     */
    fun personalizedFlow(loadType: Int, page: Int = 1): Flow<PersonalizedResponse> {
        val baseFlow = TiebaApi.getInstance()
            .personalizedProtoFlow(loadType, page)
            .map(::filterLiveThreads)

        return if (loadType == 1 && page == 1) {
            val key = buildCacheKey(AccountUtil.getUid())
            SwrCacheManager.flowWithSwr(
                key = key,
                fetcher = { baseFlow },
                serializer = { it.encode() },
                deserializer = { PersonalizedResponse.ADAPTER.decode(it) },
                ttlMillis = 5 * 60 * 1000L,
                staleTolerateMillis = 7 * 24 * 60 * 60 * 1000L,
                forceRefresh = true
            )
        } else {
            baseFlow
        }
    }
}