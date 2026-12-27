package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.frsPage.FrsPageResponse
import com.huanchengfly.tieba.post.api.models.protos.threadList.ThreadListResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaUnknownException
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.SwrCacheManager
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

object FrsPageRepository {
    @Volatile
    var lastHash: String = ""

    @Volatile
    var lastResponse: FrsPageResponse? = null

    fun clearLastResponse() {
        lastHash = ""
        lastResponse = null
    }

    internal fun buildFrsCacheKey(
        uid: String?,
        forumName: String,
        sortType: Int,
        goodClassifyId: Int? = null,
    ): String {
        val resolvedUid = uid?.takeIf { it.isNotBlank() } ?: "guest"
        return "${resolvedUid}_frs_${forumName}_${sortType}_${goodClassifyId ?: 0}"
    }

    internal fun normalizeFrsPageResponse(response: FrsPageResponse): FrsPageResponse {
        val data = response.data_ ?: throw TiebaUnknownException
        val userMap = data.user_list.associateBy { it.id }
        val threadList = data.thread_list
            .map { threadInfo ->
                threadInfo.copy(author = userMap[threadInfo.authorId])
            }
            .filter { it.ala_info == null } // 去他妈的直播
        return response.copy(data_ = data.copy(thread_list = threadList))
    }

    internal fun applyVideoFilter(
        response: FrsPageResponse,
        blockVideo: Boolean,
    ): FrsPageResponse {
        val data = response.data_ ?: return response
        if (!blockVideo) return response
        return response.copy(
            data_ = data.copy(
                thread_list = data.thread_list.filter { it.videoInfo == null }
            )
        )
    }

    internal fun normalizeThreadListResponse(
        response: ThreadListResponse,
        blockVideo: Boolean,
    ): ThreadListResponse {
        val data = response.data_ ?: throw TiebaUnknownException
        val userMap = data.user_list.associateBy { it.id }
        val threadList = data.thread_list
            .map { threadInfo ->
                threadInfo.copy(author = userMap[threadInfo.authorId])
            }
            .filter { !blockVideo || it.videoInfo == null }
            .filter { it.ala_info == null } // 去他妈的直播
        return response.copy(data_ = data.copy(thread_list = threadList))
    }

    fun frsPage(
        forumName: String,
        page: Int,
        loadType: Int,
        sortType: Int,
        goodClassifyId: Int? = null,
        forceNew: Boolean = false,
    ): Flow<FrsPageResponse> {
        val hash = "${forumName}_${page}_${loadType}_${sortType}_${goodClassifyId}"
        val baseFlow = TiebaApi.getInstance().frsPage(forumName, page, loadType, sortType, goodClassifyId)
            .map(::normalizeFrsPageResponse)

        val responseFlow = if (page == 1) {
            val key = buildFrsCacheKey(AccountUtil.getUid(), forumName, sortType, goodClassifyId)
            SwrCacheManager.flowWithSwr(
                key = key,
                fetcher = { baseFlow },
                serializer = { it.encode() },
                deserializer = { FrsPageResponse.ADAPTER.decode(it) },
                ttlMillis = 5 * 60 * 1000L,
                staleTolerateMillis = 3 * 24 * 60 * 60 * 1000L,
                forceRefresh = forceNew
            )
        } else {
            baseFlow
        }

        return responseFlow
            .map { response -> applyVideoFilter(response, App.INSTANCE.appPreferences.blockVideo) }
            .onEach {
                lastHash = hash
                lastResponse = it
            }
    }

    fun threadList(
        forumId: Long,
        forumName: String,
        page: Int,
        sortType: Int,
        threadIds: String = "",
    ): Flow<ThreadListResponse> =
        TiebaApi.getInstance()
            .threadList(forumId, forumName, page, sortType, threadIds)
            .map { response ->
                normalizeThreadListResponse(response, App.INSTANCE.appPreferences.blockVideo)
            }
}