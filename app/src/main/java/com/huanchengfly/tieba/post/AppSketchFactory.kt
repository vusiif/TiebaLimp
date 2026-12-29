package com.huanchengfly.tieba.post

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import com.github.panpf.sketch.Sketch
import com.github.panpf.sketch.cache.DiskCache
import com.github.panpf.sketch.cache.MemoryCache
import com.github.panpf.sketch.decode.BitmapColorType
import com.github.panpf.sketch.fetch.supportOkHttpHttpUri
import com.github.panpf.sketch.http.OkHttpStack
import com.github.panpf.sketch.request.ImageOptions
import com.github.panpf.sketch.request.pauseLoadWhenScrolling
import com.github.panpf.sketch.request.supportPauseLoadWhenScrolling
import com.github.panpf.sketch.resize.LongImageScaleDecider
import com.github.panpf.sketch.resize.Precision
import com.huanchengfly.tieba.post.api.getUserAgent
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import okhttp3.HttpUrl
import java.util.concurrent.TimeUnit

/**
 * Factory helper for initializing the global Sketch 4 image loading pipeline.
 */
object AppSketchFactory {
    internal const val LOW_RAM_MEMORY_CACHE_BYTES: Long = 16L * 1024L * 1024L
    internal const val MAX_MEMORY_CACHE_BYTES: Long = 48L * 1024L * 1024L
    internal const val DOWNLOAD_DISK_CACHE_BYTES: Long = 100L * 1024L * 1024L
    internal const val RESULT_DISK_CACHE_BYTES: Long = 50L * 1024L * 1024L

    private val httpsUpgradeImageHosts = setOf(
        "tiebapic.baidu.com",
        "imgsrc.baidu.com",
    )

    internal fun upgradeImageUrlIfNeeded(url: HttpUrl): HttpUrl {
        if (url.scheme != "http") return url
        val host = url.host.lowercase()
        val shouldUpgrade = host in httpsUpgradeImageHosts ||
            host.endsWith(".tiebapic.baidu.com") ||
            host.endsWith(".imgsrc.baidu.com")
        return if (shouldUpgrade) url.newBuilder().scheme("https").build() else url
    }

    internal fun calculateMemoryCacheBytes(maxHeapBytes: Long, isLowRam: Boolean): Long {
        if (isLowRam) return LOW_RAM_MEMORY_CACHE_BYTES
        val fifteenPercent = (maxHeapBytes * 15L) / 100L
        return fifteenPercent.coerceIn(LOW_RAM_MEMORY_CACHE_BYTES, MAX_MEMORY_CACHE_BYTES)
    }

    fun createSketch(context: Context): Sketch {
        val maxHeapBytes = Runtime.getRuntime().maxMemory()
        val isLowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true ||
            maxHeapBytes <= 128L * 1024 * 1024
        val memoryCacheBytes = calculateMemoryCacheBytes(maxHeapBytes, isLowRam)
        val sketchHttpClient = RetrofitTiebaApi.baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val request = original.newBuilder()
                    .url(upgradeImageUrlIfNeeded(original.url))
                    .header("User-Agent", getUserAgent())
                    .build()
                chain.proceed(request)
            }
            .build()
        return Sketch.Builder(context).apply {
            memoryCache {
                MemoryCache.Builder(context)
                    .maxSizeBytes(memoryCacheBytes)
                    .build()
            }
            downloadCacheOptions {
                DiskCache.Options(maxSize = DOWNLOAD_DISK_CACHE_BYTES)
            }
            resultCacheOptions {
                DiskCache.Options(maxSize = RESULT_DISK_CACHE_BYTES)
            }
            globalImageOptions(ImageOptions {
                crossfade(durationMillis = 200)
                resizeOnDraw(true)
                precision(Precision.LESS_PIXELS)
                scale(LongImageScaleDecider())
                pauseLoadWhenScrolling(true)
                if (isLowRam) {
                    colorType(BitmapColorType(Bitmap.Config.RGB_565))
                }
            })
            addComponents {
                supportOkHttpHttpUri(OkHttpStack(sketchHttpClient))
                supportPauseLoadWhenScrolling()
            }
        }.build()
    }
}
