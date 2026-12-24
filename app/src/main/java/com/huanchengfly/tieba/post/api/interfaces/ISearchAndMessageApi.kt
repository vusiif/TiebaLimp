package com.huanchengfly.tieba.post.api.interfaces

import com.huanchengfly.tieba.post.api.models.*
import com.huanchengfly.tieba.post.api.models.protos.searchSug.SearchSugResponse
import kotlinx.coroutines.flow.Flow
import retrofit2.Call

interface ISearchAndMessageApi {
    /**
     * 搜索用户
     *
     * @param keyword 搜索关键词
     */
    fun searchUserFlow(
        keyword: String,
    ): Flow<SearchUserBean>
    /**
     * 消息提醒数
     *
     * **需登录**
     */
    fun msg(): Call<MsgBean>
    /**
     * 回复我的消息列表
     *
     * **需登录**
     *
     * @param page 分页页码（从 1 开始）
     * @return Flow
     */
    fun replyMeFlow(
        page: Int = 1
    ): Flow<MessageListBean>
    /**
     * 提到我的消息列表
     *
     * **需登录**
     *
     * @param page 分页页码（从 1 开始）
     * @return Flow
     */
    fun atMeFlow(
        page: Int = 1
    ): Flow<MessageListBean>
    /**
     * 赞我的消息列表
     *
     * **需登录**
     *
     * @param page 分页页码（从 1 开始）
     */
    fun agreeMe(
        page: Int = 1
    ): Call<MessageListBean>
    /**
     * 搜索吧
     *
     * @param keyword 关键词
     */
    fun searchForumFlow(
        keyword: String,
    ): Flow<SearchForumBean>
    /**
     * 搜索主题贴
     *
     * @param keyword 关键词
     * @param page 分页页码
     * @param sort 结果排序（0 = 旧贴在前，2 = 相关程度，5 = 新贴在前）
     */
    fun searchThreadFlow(
        keyword: String,
        page: Int,
        sort: Int,
    ): Flow<SearchThreadBean>
    /**
     * 吧内搜索
     *
     * @param keyword 搜索关键词
     * @param forumName 搜索吧名
     * @param forumId 搜索吧 ID
     * @param sortType 排序模式（1 = 时间倒序，2 = 相关性排序）
     * @param filterType 过滤（1 = 全部，2 = 仅看主题贴）
     * @param page 分页页码（从 1 开始）
     * @param pageSize 每页贴数（默认 20）
     */
    fun searchPostFlow(
        keyword: String,
        forumName: String,
        forumId: Long,
        sortType: Int = 1,
        filterType: Int = 1,
        page: Int = 1,
        pageSize: Int = 20,
    ): Flow<SearchThreadBean>
    /**
     * 搜索联想
     *
     * @param keyword 关键词
     * @param isForum 是否为吧
     */
    fun searchSuggestionsFlow(
        keyword: String,
        isForum: Boolean = false,
    ): Flow<SearchSugResponse>
}
