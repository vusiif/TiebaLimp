package com.huanchengfly.tieba.post.api

import com.huanchengfly.tieba.post.api.interfaces.IExploreApi
import com.huanchengfly.tieba.post.api.interfaces.IForumApi
import com.huanchengfly.tieba.post.api.interfaces.ISearchAndMessageApi
import com.huanchengfly.tieba.post.api.interfaces.ITiebaApi
import com.huanchengfly.tieba.post.api.interfaces.IThreadApi
import com.huanchengfly.tieba.post.api.interfaces.IUserApi
import com.huanchengfly.tieba.post.api.interfaces.impls.MixedTiebaApiImpl

object TiebaApi {

    @JvmStatic
    fun getInstance(): ITiebaApi = MixedTiebaApiImpl

    @JvmStatic
    fun provideForumApi(): IForumApi = getInstance()

    @JvmStatic
    fun provideThreadApi(): IThreadApi = getInstance()

    @JvmStatic
    fun provideUserApi(): IUserApi = getInstance()

    @JvmStatic
    fun provideExploreApi(): IExploreApi = getInstance()

    @JvmStatic
    fun provideSearchAndMessageApi(): ISearchAndMessageApi = getInstance()
}
