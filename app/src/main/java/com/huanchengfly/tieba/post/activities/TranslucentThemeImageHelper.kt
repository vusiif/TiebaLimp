package com.huanchengfly.tieba.post.activities

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import androidx.palette.graphics.Palette
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.asDrawable
import com.github.panpf.sketch.request.ImageRequest
import com.github.panpf.sketch.request.ImageResult
import com.github.panpf.sketch.resize.Scale
import com.github.panpf.sketch.transform.BlurTransformation
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object TranslucentThemeImageHelper {
    fun renderBackground(
        activity: Activity,
        scope: CoroutineScope,
        uri: Uri?,
        blur: Int,
        alpha: Int,
        onProgressChange: (Boolean) -> Unit,
        onSuccess: (bitmap: Bitmap, palette: Palette) -> Unit,
    ) {
        if (uri == null) {
            onProgressChange(false)
            return
        }
        onProgressChange(true)
        scope.launch {
            val result = SingletonSketch.get(activity).execute(
                ImageRequest(activity, uri.toString()) {
                    scale(Scale.CENTER_CROP)
                    if (blur > 0) {
                        transformations(BlurTransformation(blur))
                    }
                }
            )
            if (result is ImageResult.Success) {
                val (bitmap, palette) = withContext(Dispatchers.Default) {
                    val drawable = result.image.asDrawable(activity.resources)
                    drawable.alpha = alpha
                    val bmp = ImageUtil.drawableToBitmap(drawable)
                    val pal = Palette.from(bmp).generate()
                    bmp to pal
                }
                onProgressChange(false)
                onSuccess(bitmap, palette)
            } else {
                onProgressChange(false)
            }
        }
    }

    fun saveBackground(
        activity: Activity,
        scope: CoroutineScope,
        uri: Uri?,
        blur: Int,
        alpha: Int,
        onProgressChange: (Boolean) -> Unit,
        onSuccess: (File) -> Unit,
    ) {
        if (uri == null) {
            onProgressChange(false)
            return
        }
        runCatching {
            val oldFilePath = activity.appPreferences.translucentThemeBackgroundPath
            if (oldFilePath != null) {
                val allowedRoot = activity.filesDir.canonicalFile
                val oldFile = File(oldFilePath).canonicalFile
                if (oldFile.parentFile == allowedRoot && oldFile.name.startsWith("background_")) {
                    oldFile.delete()
                }
            }
        }
        onProgressChange(true)
        scope.launch {
            val result = SingletonSketch.get(activity).execute(
                ImageRequest(activity, uri.toString()) {
                    scale(Scale.CENTER_CROP)
                    if (blur > 0) {
                        transformations(BlurTransformation(blur))
                    }
                }
            )
            if (result is ImageResult.Success) {
                val file = withContext(Dispatchers.IO) {
                    val drawable = result.image.asDrawable(activity.resources)
                    drawable.alpha = alpha
                    val bitmap = ImageUtil.drawableToBitmap(drawable)
                    ImageUtil.compressImage(
                        bitmap,
                        File(activity.filesDir, "background_${System.currentTimeMillis()}.jpg"),
                        maxSizeKb = 512,
                        initialQuality = 97,
                    )
                }
                activity.appPreferences.translucentThemeBackgroundPath = file.absolutePath
                onProgressChange(false)
                onSuccess(file)
            } else {
                onProgressChange(false)
            }
        }
    }
}
