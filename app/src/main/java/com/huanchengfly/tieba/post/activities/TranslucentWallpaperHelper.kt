package com.huanchengfly.tieba.post.activities

import android.content.Context
import com.huanchengfly.tieba.post.api.LiteApi
import com.huanchengfly.tieba.post.api.retrofit.doIfSuccess
import com.huanchengfly.tieba.post.utils.CacheUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch

object TranslucentWallpaperHelper {
    private const val CACHE_KEY = "recommend_wallpapers"

    fun getCachedWallpapers(context: Context): List<String>? {
        return CacheUtil.getCache<List<String>>(context, CACHE_KEY)
    }

    fun fetchWallpapers(
        context: Context,
        scope: CoroutineScope,
        onLoaded: (List<String>) -> Unit
    ) {
        scope.launch(IO) {
            LiteApi.instance
                .wallpapersAsync()
                .doIfSuccess {
                    CacheUtil.putCache(context, CACHE_KEY, it)
                    onLoaded(it)
                }
        }
    }
}
