package com.huanchengfly.tieba.post.database

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideTiebaDatabase(@ApplicationContext context: Context): TiebaDatabase =
        TiebaDatabase.getInstance(context)

    @Provides
    fun provideAccountDao(db: TiebaDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideBlockDao(db: TiebaDatabase): BlockDao = db.blockDao()

    @Provides
    fun provideDraftDao(db: TiebaDatabase): DraftDao = db.draftDao()

    @Provides
    fun provideFloorBookmarkDao(db: TiebaDatabase): FloorBookmarkDao = db.floorBookmarkDao()

    @Provides
    fun provideHistoryDao(db: TiebaDatabase): HistoryDao = db.historyDao()

    @Provides
    fun provideSearchHistoryDao(db: TiebaDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    fun provideSearchPostHistoryDao(db: TiebaDatabase): SearchPostHistoryDao = db.searchPostHistoryDao()

    @Provides
    fun provideThreadSnapshotDao(db: TiebaDatabase): ThreadSnapshotDao = db.threadSnapshotDao()

    @Provides
    fun provideTopForumDao(db: TiebaDatabase): TopForumDao = db.topForumDao()
}
