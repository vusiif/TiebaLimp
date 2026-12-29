package com.huanchengfly.tieba.post.utils

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.webkit.URLUtil
import androidx.annotation.IntDef
import androidx.core.content.ContextCompat
import com.huanchengfly.tieba.post.App.Companion.INSTANCE
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.dpToPxFloat
import com.huanchengfly.tieba.post.utils.ThemeUtil.isNightMode
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

object ImageUtil {
    /**
     * 智能省流
     */
    const val SETTINGS_SMART_ORIGIN = 0

    /**
     * 智能无图
     */
    const val SETTINGS_SMART_LOAD = 1

    /**
     * 始终高质量
     */
    const val SETTINGS_ALL_ORIGIN = 2

    /**
     * 始终无图
     */
    const val SETTINGS_ALL_NO = 3

    const val LOAD_TYPE_SMALL_PIC = 0
    const val LOAD_TYPE_AVATAR = 1
    const val LOAD_TYPE_NO_RADIUS = 2
    const val LOAD_TYPE_ALWAYS_ROUND = 3
    const val TAG = "ImageUtil"

    interface ShareTaskCallback {
        fun onGetUri(uri: Uri)
    }

    @IntDef(LOAD_TYPE_SMALL_PIC, LOAD_TYPE_AVATAR, LOAD_TYPE_NO_RADIUS, LOAD_TYPE_ALWAYS_ROUND)
    @Retention(AnnotationRetention.SOURCE)
    annotation class LoadType

    @IntDef(SETTINGS_SMART_ORIGIN, SETTINGS_SMART_LOAD, SETTINGS_ALL_ORIGIN, SETTINGS_ALL_NO)
    annotation class ImageLoadSettings

    // File helpers delegation
    fun isGifFile(file: File?): Boolean = ImageFileUtil.isGifFile(file)
    fun isGifFile(inputStream: InputStream?): Boolean = ImageFileUtil.isGifFile(inputStream)
    fun copyFile(src: FileInputStream?, dest: FileOutputStream?): Boolean = ImageFileUtil.copyFile(src, dest)
    fun copyFile(src: File?, dest: File?): Boolean = ImageFileUtil.copyFile(src, dest)
    fun checkGifFile(file: File) = ImageFileUtil.checkGifFile(file)

    // Compress & bitmap helpers delegation
    fun compressImage(bitmap: Bitmap, quality: Int = 100): ByteArray =
        ImageCompressUtil.compressImage(bitmap, quality)

    @JvmOverloads
    fun compressImage(bitmap: Bitmap, output: File, maxSizeKb: Int = 100, initialQuality: Int = 100): File =
        ImageCompressUtil.compressImage(bitmap, output, maxSizeKb, initialQuality)

    @JvmOverloads
    fun bitmapToFile(bitmap: Bitmap, output: File, format: CompressFormat = CompressFormat.JPEG): File =
        ImageCompressUtil.bitmapToFile(bitmap, output, format)

    fun drawableToBitmap(drawable: Drawable): Bitmap =
        ImageCompressUtil.drawableToBitmap(drawable)

    fun imageToBase64(inputStream: InputStream?): String? =
        ImageCompressUtil.imageToBase64(inputStream)

    fun imageToBase64(file: File?): String? =
        ImageCompressUtil.imageToBase64(file)

    // Download helpers delegation
    @SuppressLint("StaticFieldLeak")
    fun download(context: Context, url: String?) =
        ImageDownloader.download(context, url)

    @SuppressLint("StaticFieldLeak")
    fun download(
        context: Context,
        url: String?,
        forShare: Boolean,
        taskCallback: ShareTaskCallback?
    ) = ImageDownloader.download(context, url, forShare, taskCallback)

    fun getPicId(picUrl: String?): String {
        val fileName = URLUtil.guessFileName(picUrl, null, "image/jpeg")
        return fileName.replace(".jpg", "")
    }

    @JvmStatic
    fun getNonNullString(vararg strings: String?): String? {
        for (url in strings) {
            if (!url.isNullOrEmpty()) {
                return url
            }
        }
        return null
    }

    @JvmStatic
    fun getRadiusPx(context: Context): Int {
        return DisplayUtil.dp2px(context, getRadiusDp(context).toFloat())
    }

    private fun getRadiusDp(context: Context): Int {
        return context.appPreferences.radius
    }

    @Volatile
    private var cachedNightPlaceholderColor: Int? = null
    @Volatile
    private var cachedLightPlaceholderColor: Int? = null

    fun getPlaceholderColor(context: Context): Int {
        val night = isNightMode()
        return if (night) {
            cachedNightPlaceholderColor ?: ContextCompat.getColor(context, R.color.color_place_holder_night).also {
                cachedNightPlaceholderColor = it
            }
        } else {
            cachedLightPlaceholderColor ?: ContextCompat.getColor(context, R.color.color_place_holder).also {
                cachedLightPlaceholderColor = it
            }
        }
    }

    fun getPlaceHolder(context: Context, radius: Int): Drawable {
        val drawable = GradientDrawable()
        drawable.setColor(getPlaceholderColor(context))
        drawable.cornerRadius =
            DisplayUtil.dp2px(context, radius.toFloat()).toFloat()
        return drawable
    }

    fun getPlaceHolder(context: Context, radius: Float): Drawable {
        val drawable = GradientDrawable()
        drawable.setColor(getPlaceholderColor(context))
        drawable.cornerRadius = radius.dpToPxFloat()
        return drawable
    }

    @JvmStatic
    fun getUrl(
        context: Context,
        isSmallPic: Boolean,
        originUrl: String,
        vararg smallPicUrls: String?
    ): String {
        val urls = mutableListOf(*smallPicUrls)
        if (isSmallPic) {
            if (needReverse(context)) {
                urls.reverse()
            }
            return urls.firstOrNull { !it.isNullOrEmpty() } ?: originUrl
        }
        return originUrl
    }

    fun needReverse(context: Context): Boolean {
        return if (imageLoadSettings == SETTINGS_SMART_ORIGIN &&
            NetworkUtil.isUnmeteredWifi(context)
        ) false
        else imageLoadSettings != SETTINGS_ALL_ORIGIN
    }

    @get:ImageLoadSettings
    val imageLoadSettings: Int
        get() = INSTANCE.appPreferences.imageLoadType?.toIntOrNull() ?: SETTINGS_SMART_ORIGIN
}

fun ImageUtil.download(
    context: Context,
    url: String?,
    forShare: Boolean,
    taskCallback: (Uri) -> Unit
) {
    download(context, url, forShare, object : ImageUtil.ShareTaskCallback {
        override fun onGetUri(uri: Uri) {
            taskCallback(uri)
        }
    })
}
