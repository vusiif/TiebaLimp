package com.huanchengfly.tieba.post.api.retrofit.interfaces

import com.huanchengfly.tieba.post.api.Header
import com.huanchengfly.tieba.post.api.models.*
import com.huanchengfly.tieba.post.api.models.web.*
import com.huanchengfly.tieba.post.api.retrofit.ApiResult
import com.huanchengfly.tieba.post.models.MyInfoBean
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow
import retrofit2.Call
import retrofit2.http.*


interface WebTiebaApi {
    @Headers(
        "${Header.FORCE_LOGIN}: ${Header.FORCE_LOGIN_TRUE}"
    )
    @GET
    fun follow(
        @Url url: String
    ): Call<CommonResponse>

    @Headers(
        "${Header.FORCE_LOGIN}: ${Header.FORCE_LOGIN_TRUE}"
    )
    @GET
    fun unfollow(
        @Url url: String
    ): Call<CommonResponse>

    @Headers(
        "${Header.FORCE_LOGIN}: ${Header.FORCE_LOGIN_TRUE}",
        "${Header.REFERER}: https://tieba.baidu.com/index/tbwise/forum?source=index",
        "sec-ch-ua: \".Not/A)Brand\";v=\"99\", \"Microsoft Edge\";v=\"103\", \"Chromium\";v=\"103\"",
        "sec-ch-ua-mobile: ?1",
        "sec-ch-ua-platform: Android"
    )
    @GET("/mg/o/getForumHome")
    fun getForumHomeAsync(
        @Query("st") sortType: Int,
        @Query("pn") page: Int,
        @Query("rn") pageSize: Int,
        @Query("eqid") eqid: String,
        @Query("refer") refer: String
    ): Deferred<ApiResult<ForumHome>>

    @Headers(
        "${Header.FORCE_LOGIN}: ${Header.FORCE_LOGIN_TRUE}",
        "${Header.REFERER}: https://tieba.baidu.com/index/tbwise/mine?source=index",
        "sec-ch-ua: \".Not/A)Brand\";v=\"99\", \"Microsoft Edge\";v=\"103\", \"Chromium\";v=\"103\"",
        "sec-ch-ua-mobile: ?1",
        "sec-ch-ua-platform: Android"
    )
    @GET("/mg/o/profile")
    fun myProfileAsync(
        @Query("format") format: String,
        @Query("eqid") eqid: String,
        @Query("refer") refer: String
    ): Deferred<ApiResult<com.huanchengfly.tieba.post.api.models.web.Profile>>

    @Headers(
        "${Header.ADD_WEB_COOKIE}: ${Header.ADD_WEB_COOKIE_FALSE}"
    )
    @GET("/mo/q/newmoindex?need_user=1")
    fun myInfo(
        @retrofit2.http.Header("cookie") cookie: String
    ): Call<MyInfoBean>

    @Headers(
        "${Header.ADD_WEB_COOKIE}: ${Header.ADD_WEB_COOKIE_FALSE}"
    )
    @GET("/mo/q/newmoindex?need_user=1")
    fun myInfoAsync(
        @retrofit2.http.Header("cookie") cookie: String
    ): Deferred<ApiResult<MyInfoBean>>

    @Headers(
        "${Header.ADD_WEB_COOKIE}: ${Header.ADD_WEB_COOKIE_FALSE}"
    )
    @GET("/mo/q/newmoindex?need_user=1")
    fun myInfoFlow(
        @retrofit2.http.Header("cookie") cookie: String
    ): Flow<MyInfoBean>

    @GET("/mo/q/search/forum")
    fun searchForum(
        @Query("word") keyword: String
    ): Call<SearchForumBean>

    @GET("/mo/q/search/thread")
    fun searchThread(
        @Query("word") keyword: String,
        @Query("pn") page: Int,
        @Query("st") order: String,
        @Query("tt") filter: String,
        @Query("ct") ct: String = "2"
    ): Call<SearchThreadBean>
}