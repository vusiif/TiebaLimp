package com.huanchengfly.tieba.post.activities

import android.content.Context
import com.huanchengfly.tieba.post.api.LiteApi
import com.huanchengfly.tieba.post.api.retrofit.doIfSuccess
import com.huanchengfly.tieba.post.utils.CacheUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        val appContext = context.applicationContext ?: context
        scope.launch(IO) {
            LiteApi.instance
                .wallpapersAsync()
                .doIfSuccess { wallpapers ->
                    withContext(IO) {
                        CacheUtil.putCache(appContext, CACHE_KEY, wallpapers)
                    }
                    onLoaded(wallpapers)
                }
        }
    }
}
