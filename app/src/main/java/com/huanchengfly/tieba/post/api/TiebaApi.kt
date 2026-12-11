package com.huanchengfly.tieba.post.api

import com.huanchengfly.tieba.post.api.interfaces.IExploreApi
import com.huanchengfly.tieba.post.api.interfaces.IForumApi
import com.huanchengfly.tieba.post.api.interfaces.ISearchAndMessageApi
import com.huanchengfly.tieba.post.api.interfaces.ITiebaApi
import com.huanchengfly.tieba.post.api.interfaces.IThreadApi
import com.huanchengfly.tieba.post.api.interfaces.IUserApi
import com.huanchengfly.tieba.post.api.interfaces.impls.MixedTiebaApiImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TiebaApi {

    @Provides
    @Singleton
    @JvmStatic
    fun getInstance(): ITiebaApi = MixedTiebaApiImpl

    @Provides
    @Singleton
    @JvmStatic
    fun provideForumApi(): IForumApi = getInstance()

    @Provides
    @Singleton
    @JvmStatic
    fun provideThreadApi(): IThreadApi = getInstance()

    @Provides
    @Singleton
    @JvmStatic
    fun provideUserApi(): IUserApi = getInstance()

    @Provides
    @Singleton
    @JvmStatic
    fun provideExploreApi(): IExploreApi = getInstance()

    @Provides
    @Singleton
    @JvmStatic
    fun provideSearchAndMessageApi(): ISearchAndMessageApi = getInstance()
}
