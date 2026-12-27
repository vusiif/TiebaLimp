package com.huanchengfly.tieba.post.activities

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.View
import androidx.palette.graphics.Palette
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.asDrawable
import com.github.panpf.sketch.request.ImageRequest
import com.github.panpf.sketch.request.ImageResult
import com.github.panpf.sketch.resize.Scale
import com.github.panpf.sketch.transform.BlurTransformation
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object TranslucentThemeImageHelper {
    fun renderBackground(
        activity: TranslucentThemeActivity,
        scope: CoroutineScope,
        uri: Uri?,
        blur: Int,
        alpha: Int,
        backgroundView: View,
        progressView: View,
        onSuccess: (drawable: Drawable, palette: Palette) -> Unit
    ) {
        progressView.visibility = View.VISIBLE
        if (uri == null) {
            backgroundView.setBackgroundColor(Color.BLACK)
            progressView.visibility = View.GONE
            return
        }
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
                val drawable = result.image.asDrawable(activity.resources)
                drawable.alpha = alpha
                backgroundView.background = drawable
                val palette = Palette.from(ImageUtil.drawableToBitmap(drawable)).generate()
                progressView.visibility = View.GONE
                onSuccess(drawable, palette)
            }
        }
    }

    fun saveBackground(
        activity: TranslucentThemeActivity,
        scope: CoroutineScope,
        uri: Uri?,
        blur: Int,
        alpha: Int,
        progressView: View,
        onSuccess: (File) -> Unit
    ) {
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
        progressView.visibility = View.VISIBLE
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
                val drawable = result.image.asDrawable(activity.resources)
                drawable.alpha = alpha
                val bitmap = ImageUtil.drawableToBitmap(drawable)
                val file = withContext(Dispatchers.IO) {
                    ImageUtil.compressImage(
                        bitmap,
                        File(activity.filesDir, "background_${System.currentTimeMillis()}.jpg"),
                        maxSizeKb = 512,
                        initialQuality = 97
                    )
                }
                activity.appPreferences.translucentThemeBackgroundPath = file.absolutePath
                ThemeUtils.refreshUI(activity, activity)
                onSuccess(file)
            }
        }
    }
}
