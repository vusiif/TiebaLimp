package com.huanchengfly.tieba.post

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import com.github.panpf.sketch.Sketch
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
import java.util.concurrent.TimeUnit

/**
 * Factory helper for initializing the global Sketch 4 image loading pipeline.
 */
object AppSketchFactory {
    fun createSketch(context: Context): Sketch {
        val isLowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true ||
            Runtime.getRuntime().maxMemory() <= 128L * 1024 * 1024
        val sketchHttpClient = RetrofitTiebaApi.baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", getUserAgent())
                    .build()
                chain.proceed(request)
            }
            .build()
        return Sketch.Builder(context).apply {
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
