package com.huanchengfly.tieba.post.activities

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.asDrawable
import com.github.panpf.sketch.request.ImageRequest
import com.github.panpf.sketch.request.ImageResult
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.ColorUtils
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.yalantis.ucrop.UCrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object TranslucentThemeCropHelper {
    fun launchUCrop(
        activity: Activity,
        scope: CoroutineScope,
        sourceUri: Uri,
        onProgressChange: (Boolean) -> Unit = {},
    ) {
        onProgressChange(true)
        scope.launch {
            val result = SingletonSketch.get(activity).execute(ImageRequest(activity, sourceUri.toString()))
            if (result is ImageResult.Success) {
                val bitmap = ImageUtil.drawableToBitmap(result.image.asDrawable(activity.resources))
                val file = withContext(Dispatchers.IO) {
                    ImageUtil.bitmapToFile(
                        bitmap,
                        File(activity.cacheDir, "origin_background.jpg"),
                    )
                }
                onProgressChange(false)
                val sourceFileUri = Uri.fromFile(file)
                val destUri = Uri.fromFile(File(activity.filesDir, "cropped_background.jpg"))
                val height = App.ScreenInfo.EXACT_SCREEN_HEIGHT.coerceAtLeast(1).toFloat()
                val width = App.ScreenInfo.EXACT_SCREEN_WIDTH.coerceAtLeast(1).toFloat()
                UCrop.of(sourceFileUri, destUri)
                    .withAspectRatio(width / height, 1f)
                    .withOptions(UCrop.Options().apply {
                        setShowCropFrame(true)
                        setShowCropGrid(true)
                        setStatusBarColor(
                            ColorUtils.getDarkerColor(
                                ThemeUtils.getColorByAttr(activity, R.attr.colorPrimary)
                            )
                        )
                        setToolbarColor(ThemeUtils.getColorByAttr(activity, R.attr.colorPrimary))
                        setToolbarWidgetColor(
                            ThemeUtils.getColorByAttr(activity, R.attr.colorTextOnPrimary)
                        )
                        setActiveControlsWidgetColor(
                            ThemeUtils.getColorByAttr(activity, R.attr.colorAccent)
                        )
                        setLogoColor(ThemeUtils.getColorByAttr(activity, R.attr.colorPrimary))
                        setCompressionFormat(Bitmap.CompressFormat.JPEG)
                    })
                    .start(activity)
            } else {
                onProgressChange(false)
                activity.toastShort(R.string.text_load_failed)
            }
        }
    }
}
